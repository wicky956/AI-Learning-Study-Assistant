import type { LambdaFunctionURLEvent, LambdaFunctionURLResult } from 'aws-lambda';
import type { Ai } from './ai.ts';
import { UserError } from './errors.ts';
import type { CheckIntegrity } from './integrity.ts';
import type { Kind, Limits, User } from './limits.ts';
import { privacyPage } from './privacy.ts';
import type { FindUser } from './pro.ts';
import type { SaveReport } from './reports.ts';
import { parseExam, parseReport, parseSender, parseStudySet, parseTutor, type Sender } from './requests.ts';
import { keepSupported } from './studySet.ts';

const MAX_BODY_BYTES = 500_000;
const FEWEST_EXAM_QUESTIONS = 10;

interface Services {
  ai: Ai;
  limits: Limits;
  checkIntegrity: CheckIntegrity;
  findUser: FindUser;
  saveReport: SaveReport;
  contactEmail: string;
}

export type App = (event: LambdaFunctionURLEvent) => Promise<LambdaFunctionURLResult>;

export function createApp({ ai, limits, checkIntegrity, findUser, saveReport, contactEmail }: Services): App {
  /** Runs work that counts towards a limit. A failure gives the use back. */
  async function counted<T>(kind: Kind, user: User, work: () => Promise<T>): Promise<T> {
    const giveBack = await limits.reserve(kind, user);
    try {
      return await work();
    } catch (error) {
      await giveBack().catch((failure) => console.error('Could not give back a use', failure));
      throw error;
    }
  }

  function route<R extends Sender>(parse: (body: string) => R, answer: (request: R, user: User) => Promise<object>) {
    return async (event: LambdaFunctionURLEvent) => {
      const body = Buffer.from(event.body ?? '', event.isBase64Encoded ? 'base64' : 'utf8');
      if (body.length > MAX_BODY_BYTES) throw new UserError(413, 'This holds too much text. Choose fewer pages.');
      const request = parse(body.toString('utf8'));
      await checkIntegrity(event.headers['x-integrity-token'], body);
      return answer(request, await findUser(request));
    };
  }

  const routes: Record<string, (event: LambdaFunctionURLEvent) => Promise<object>> = {
    'GET /api/health': async () => ({ ok: true }),

    'POST /api/study-sets/generate': route(parseStudySet, (request, user) =>
      counted('sets', user, async () => {
        const material = keepSupported(await ai.makeSet(request), request.pages);
        if (material.flashcards.length === 0 && material.quizQuestions.length === 0) {
          throw new UserError(422, "We couldn't find enough to study in these pages. Try different pages.");
        }
        return { title: request.title, ...material };
      }),
    ),

    'POST /api/practice-exams/generate': route(parseExam, (request, user) =>
      counted('exams', user, async () => {
        const made = { notes: [], flashcards: [], quizQuestions: await ai.makeExam(request) };
        const { quizQuestions } = keepSupported(made, request.pages);
        if (quizQuestions.length < FEWEST_EXAM_QUESTIONS) {
          throw new UserError(422, 'There is too little material for a practice exam. Add more to this subject.');
        }
        return { title: request.title, quizQuestions };
      }),
    ),

    'POST /api/tutor/reply': route(parseTutor, (request, user) =>
      counted('replies', user, () => ai.tutor({ ...request, deep: request.deep && user.pro })),
    ),

    'POST /api/tutor/bonus': route(parseSender, async (_request, user) => {
      await limits.addBonusReplies(user);
      return { ok: true };
    }),

    'POST /api/reports': route(parseReport, (request, user) =>
      counted('reports', user, async () => {
        await saveReport(request);
        return { ok: true };
      }),
    ),
  };

  const answer = (statusCode: number, body: object) => ({
    statusCode,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });

  return async (event) => {
    const { method, path } = event.requestContext.http;
    if (method === 'GET' && path === '/privacy') {
      return { statusCode: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' }, body: privacyPage(contactEmail) };
    }
    try {
      const found = routes[`${method} ${path}`];
      if (!found) throw new UserError(404, 'Not found.');
      return answer(200, await found(event));
    } catch (error) {
      if (error instanceof UserError) return answer(error.status, { error: error.message });
      console.error(error);
      return answer(500, { error: 'Something went wrong. Please try again.' });
    }
  };
}
