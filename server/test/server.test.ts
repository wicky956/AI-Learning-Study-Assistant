import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { createServer, type Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { after, test } from 'node:test';
import { CreateTableCommand, DynamoDBClient } from '@aws-sdk/client-dynamodb';
import type { LambdaFunctionURLEvent } from 'aws-lambda';
import { openAi } from '../src/ai.ts';
import { createApp } from '../src/app.ts';
import { playIntegrity } from '../src/integrity.ts';
import { dynamoLimits, type Limits } from '../src/limits.ts';

const servers: Server[] = [];
after(() => servers.forEach((server) => server.close()));

async function listen(server: Server): Promise<string> {
  servers.push(server);
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
  return `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
}

const DEVICE = 'a'.repeat(64);
const PAGE = 'Mitochondria release energy from glucose during aerobic respiration. This process needs oxygen and makes carbon dioxide and water.';
const QUOTE = 'release energy from glucose during aerobic respiration';
const question = {
  question: 'What do mitochondria release?',
  choices: ['Energy', 'Starch', 'Light', 'Salt'],
  correctIndex: 0,
  explanation: 'They release energy.',
  sourcePage: 4,
  supportingQuote: QUOTE,
};
const card = { front: 'What releases energy?', back: 'Mitochondria', sourcePage: 4, supportingQuote: QUOTE };
const material = {
  notes: [{ heading: 'Respiration', bullets: ['Needs oxygen'], sourcePage: 4 }],
  flashcards: [card, { ...card, supportingQuote: 'plants make their own food' }, { ...card, sourcePage: 9 }],
  quizQuestions: [question, { ...question, choices: ['Energy', 'energy', 'Light', 'Salt'] }],
};

const message = (text: string) => ({ type: 'message', content: [{ type: 'output_text', text }] });
const completed = (...output: object[]) => ({ status: 'completed', output });

interface Scenario {
  answer?: object;
  failures?: number;
  flag?: { category: string; onCheck: number };
}

/** Stands in for OpenAI and for the limits, and records what reached them. */
async function start({ answer = completed(message(JSON.stringify(material))), failures = 0, flag }: Scenario = {}) {
  const calls: { path: string; body: any }[] = [];
  const openAiUrl = await listen(
    createServer(async (request, response) => {
      let body = '';
      for await (const chunk of request) body += chunk;
      calls.push({ path: request.url!, body: JSON.parse(body) });
      if (request.url === '/moderations') {
        const checks = calls.filter((call) => call.path === '/moderations').length;
        const categories = flag?.onCheck === checks ? { [flag.category]: true } : {};
        response.end(JSON.stringify({ results: [{ categories }] }));
      } else if (failures-- > 0) {
        response.writeHead(500).end('{}');
      } else {
        response.end(JSON.stringify(answer));
      }
    }),
  );
  const counts = { reserved: 0, givenBack: 0 };
  const limits: Limits = {
    async reserve() {
      counts.reserved++;
      return async () => void counts.givenBack++;
    },
  };
  const app = createApp({ makeMaterial: openAi('key', 'model', openAiUrl), limits, checkIntegrity: async () => {} });
  const request = async (method: string, path: string, body?: string) => {
    const event = { requestContext: { http: { method, path } }, headers: {}, body, isBase64Encoded: false };
    const result = (await app(event as unknown as LambdaFunctionURLEvent)) as { statusCode: number; body: string };
    return { status: result.statusCode, body: JSON.parse(result.body) };
  };
  const send = (change: object = {}) =>
    request(
      'POST',
      '/api/study-sets/generate',
      JSON.stringify({ deviceId: DEVICE, title: 'Cells', pages: [{ pageNumber: 4, text: PAGE }], ...change }),
    );
  return { request, send, calls, counts };
}

test('returns only items that quote their page', async () => {
  const { send, calls, counts } = await start();
  const { status, body } = await send();
  assert.equal(status, 200);
  assert.deepEqual(body, { title: 'Cells', notes: material.notes, flashcards: [card], quizQuestions: [question] });
  const request = calls.find((call) => call.path === '/responses')!.body;
  assert.equal(request.store, false);
  assert.match(request.input, /--- PAGE 4 ---/);
  assert.deepEqual(counts, { reserved: 1, givenBack: 0 });
});

test('finds the set when the model adds a second message', async () => {
  const { send } = await start({ answer: completed(message('Working notes'), message(JSON.stringify(material)), message('')) });
  assert.equal((await send()).status, 200);
});

test('refuses bad requests before counting them or calling the AI', async () => {
  const { send, request, calls, counts } = await start();
  const page = (pageNumber: number, text = PAGE) => ({ pageNumber, text });
  const cases: [object, number][] = [
    [{ deviceId: 'x' }, 400],
    [{ pages: [] }, 400],
    [{ pages: Array.from({ length: 21 }, (_, i) => page(i + 1)) }, 400],
    [{ pages: [page(1), page(1)] }, 400],
    [{ pages: [{ pageNumber: 'one', text: PAGE }] }, 400],
    [{ pages: [page(1, 'Too short')] }, 422],
    [{ pages: [page(1, 'x'.repeat(90_001))] }, 422],
    [{ pages: [page(1, 'x'.repeat(600_000))] }, 413],
  ];
  for (const [change, expected] of cases) assert.equal((await send(change)).status, expected);
  assert.equal((await request('POST', '/api/study-sets/generate', '{')).status, 400);
  assert.equal((await request('GET', '/other')).status, 404);
  assert.deepEqual([calls.length, counts.reserved], [0, 0]);
});

test('retries once, then gives the set back without showing details', async () => {
  const recovered = await start({ failures: 1 });
  assert.equal((await recovered.send()).status, 200);
  const down = await start({ failures: 2 });
  const { status, body } = await down.send();
  assert.equal(status, 503);
  assert.doesNotMatch(body.error, /OpenAI|500/);
  assert.deepEqual(down.counts, { reserved: 1, givenBack: 1 });
});

test('gives the set back when the answer is cut off, refused or empty', async () => {
  const answers: [object, number][] = [
    [{ status: 'incomplete', incomplete_details: { reason: 'max_output_tokens' }, output: [] }, 503],
    [completed({ type: 'message', content: [{ type: 'refusal', refusal: 'No' }] }), 422],
    [completed(message(JSON.stringify({ notes: [], flashcards: [], quizQuestions: [] }))), 422],
  ];
  for (const [answer, expected] of answers) {
    const { send, counts } = await start({ answer });
    assert.equal((await send()).status, expected);
    assert.equal(counts.givenBack, 1);
  }
});

test('blocks harmful text but allows normal textbook subjects', async () => {
  const before = await start({ flag: { category: 'self-harm/instructions', onCheck: 1 } });
  assert.equal((await before.send()).status, 422);
  assert.equal(before.calls.some((call) => call.path === '/responses'), false);
  const afterwards = await start({ flag: { category: 'illicit/violent', onCheck: 2 } });
  assert.equal((await afterwards.send()).status, 422);
  const history = await start({ flag: { category: 'violence', onCheck: 1 } });
  assert.equal((await history.send()).status, 200);
});

test('accepts only the Google Play app on a genuine phone, for this request', async () => {
  const body = Buffer.from('{"a":1}');
  const now = 1_800_000_000_000;
  const good = {
    requestDetails: {
      requestPackageName: 'app.exampace',
      requestHash: createHash('sha256').update(body).digest('base64url'),
      timestampMillis: String(now - 1000),
    },
    appIntegrity: { appRecognitionVerdict: 'PLAY_RECOGNIZED' },
    deviceIntegrity: { deviceRecognitionVerdict: ['MEETS_DEVICE_INTEGRITY'] },
  };
  const check = (verdict: any, token: string | undefined = 'token') =>
    playIntegrity('app.exampace', async () => verdict, () => now)(token, body);
  await check(good);
  const bad = [
    {},
    { ...good, requestDetails: { ...good.requestDetails, requestPackageName: 'copy' } },
    { ...good, requestDetails: { ...good.requestDetails, requestHash: 'other' } },
    { ...good, requestDetails: { ...good.requestDetails, timestampMillis: String(now - 3_600_000) } },
    { ...good, requestDetails: { ...good.requestDetails, timestampMillis: undefined } },
    { ...good, appIntegrity: { appRecognitionVerdict: 'UNRECOGNIZED_VERSION' } },
    { ...good, deviceIntegrity: {} },
  ];
  for (const verdict of bad) await assert.rejects(check(verdict), { status: 403 });
  await assert.rejects(check(good, ''), { status: 403 });
  const failing = playIntegrity('app.exampace', async () => { throw new Error('down'); });
  await assert.rejects(failing('token', body), { status: 503 });
});

// Needs DynamoDB local: see "Tests" in README.md.
test('counts sets for each phone and in total', { skip: !process.env.AWS_ENDPOINT_URL_DYNAMODB }, async () => {
  const db = new DynamoDBClient({ region: 'local', credentials: { accessKeyId: 'local', secretAccessKey: 'local' } });
  const TableName = `usage-${Date.now()}`;
  await db.send(
    new CreateTableCommand({
      TableName,
      BillingMode: 'PAY_PER_REQUEST',
      AttributeDefinitions: [{ AttributeName: 'id', AttributeType: 'S' }],
      KeySchema: [{ AttributeName: 'id', KeyType: 'HASH' }],
    }),
  );
  let today = new Date('2026-12-28T10:00:00Z');
  const limits = dynamoLimits(db, TableName, 3, 6, () => today);
  const results = await Promise.allSettled(Array.from({ length: 5 }, () => limits.reserve('one')));
  const made = results.filter((result) => result.status === 'fulfilled');
  assert.equal(made.length, 3);
  await assert.rejects(limits.reserve('one'), { status: 429, message: /January 1/ });

  await made[0].value();
  await limits.reserve('one');
  await limits.reserve('two');
  await limits.reserve('three');
  await assert.rejects(limits.reserve('four'), { status: 429, message: /tomorrow/ });

  today = new Date('2026-12-29T00:00:00Z');
  for (let i = 0; i < 3; i++) await limits.reserve('four');
  await assert.rejects(limits.reserve('one'), { status: 429, message: /January 1/ });
  today = new Date('2027-01-01T00:00:00Z');
  await limits.reserve('one');
});
