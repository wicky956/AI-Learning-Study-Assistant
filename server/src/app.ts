import { createServer, type IncomingMessage, type Server } from 'node:http';
import type { MakeMaterial } from './ai.ts';
import { UserError } from './errors.ts';
import type { CheckIntegrity } from './integrity.ts';
import type { Limits } from './limits.ts';
import { keepSupported, parseRequest } from './studySet.ts';

const MAX_BODY_BYTES = 500_000;

interface Services {
  makeMaterial: MakeMaterial;
  limits: Limits;
  checkIntegrity: CheckIntegrity;
}

async function readBody(request: IncomingMessage): Promise<Buffer> {
  const chunks: Buffer[] = [];
  let size = 0;
  for await (const chunk of request) {
    size += chunk.length;
    if (size > MAX_BODY_BYTES) throw new UserError(413, 'These pages hold too much text for one set. Choose fewer pages.');
    chunks.push(chunk);
  }
  return Buffer.concat(chunks);
}

export function createApp({ makeMaterial, limits, checkIntegrity }: Services): Server {
  async function createStudySet(request: IncomingMessage) {
    const body = await readBody(request);
    const studySet = parseRequest(body.toString('utf8'));
    await checkIntegrity(request.headers['x-integrity-token'] as string | undefined, body);
    const giveBack = await limits.reserve(studySet.deviceId);
    try {
      const material = keepSupported(await makeMaterial(studySet), studySet.pages);
      if (material.flashcards.length === 0 && material.quizQuestions.length === 0) {
        throw new UserError(422, "We couldn't find enough to study in these pages. Try different pages.");
      }
      return { title: studySet.title, ...material };
    } catch (error) {
      await giveBack().catch((failure) => console.error('Could not give back a set', failure));
      throw error;
    }
  }

  async function route(request: IncomingMessage) {
    if (request.method === 'GET' && request.url === '/api/health') return { ok: true };
    if (request.method === 'POST' && request.url === '/api/study-sets/generate') return createStudySet(request);
    throw new UserError(404, 'Not found.');
  }

  return createServer(async (request, response) => {
    let status = 200;
    let answer: object;
    try {
      answer = await route(request);
    } catch (error) {
      if (!(error instanceof UserError)) console.error(error);
      status = error instanceof UserError ? error.status : 500;
      answer = { error: error instanceof UserError ? error.message : 'Something went wrong. Please try again.' };
    }
    if (status === 413) response.setHeader('Connection', 'close');
    response.writeHead(status, { 'Content-Type': 'application/json' }).end(JSON.stringify(answer));
  });
}
