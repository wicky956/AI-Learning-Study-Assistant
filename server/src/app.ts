import type { LambdaFunctionURLEvent, LambdaFunctionURLResult } from 'aws-lambda';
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

export type App = (event: LambdaFunctionURLEvent) => Promise<LambdaFunctionURLResult>;

export function createApp({ makeMaterial, limits, checkIntegrity }: Services): App {
  async function createStudySet(event: LambdaFunctionURLEvent) {
    const body = Buffer.from(event.body ?? '', event.isBase64Encoded ? 'base64' : 'utf8');
    if (body.length > MAX_BODY_BYTES) {
      throw new UserError(413, 'These pages hold too much text for one set. Choose fewer pages.');
    }
    const studySet = parseRequest(body.toString('utf8'));
    await checkIntegrity(event.headers['x-integrity-token'], body);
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

  async function route(event: LambdaFunctionURLEvent) {
    const { method, path } = event.requestContext.http;
    if (method === 'GET' && path === '/api/health') return { ok: true };
    if (method === 'POST' && path === '/api/study-sets/generate') return createStudySet(event);
    throw new UserError(404, 'Not found.');
  }

  const answer = (statusCode: number, body: object) => ({
    statusCode,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });

  return async (event) => {
    try {
      return answer(200, await route(event));
    } catch (error) {
      if (error instanceof UserError) return answer(error.status, { error: error.message });
      console.error(error);
      return answer(500, { error: 'Something went wrong. Please try again.' });
    }
  };
}
