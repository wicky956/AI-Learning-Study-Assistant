import type { LambdaFunctionURLEvent, LambdaFunctionURLResult } from 'aws-lambda';
import type { Accounts, CheckSignIn } from './accounts.ts';
import type { Ai } from './ai.ts';
import { UserError } from './errors.ts';
import type { CheckIntegrity } from './integrity.ts';
import type { Kind, Limits, User } from './limits.ts';
import { privacyPage } from './privacy.ts';
import type { FindUser } from './pro.ts';
import type { SaveReport } from './reports.ts';
import {
  parseExam, parseGrade, parseLesson, parsePaper, parsePath, parsePodcast, parseReport, parseSave, parseSender, parseSession, parseSignIn, parseSolve,
  parseStartTest, parseStudySet, parseTutor, parseWrittenTest,
  type Sender, type Session,
} from './requests.ts';
import { keepBoards, keepSupported, quoteCheck } from './studySet.ts';

const MAX_BODY_BYTES = 500_000;
/** For photos. The app makes them smaller first. */
const MAX_PHOTO_BYTES = 4_000_000;
const FEWEST_WRITTEN_QUESTIONS = 2;
/** Lambda itself stops at 6 MB. */
const MAX_SAVE_BYTES = 5_000_000;
const FEWEST_EXAM_QUESTIONS = 10;

interface Services {
  ai: Ai;
  limits: Limits;
  accounts: Accounts;
  checkSignIn: CheckSignIn;
  checkIntegrity: CheckIntegrity;
  findUser: FindUser;
  saveReport: SaveReport;
  contactEmail: string;
}

export type App = (event: LambdaFunctionURLEvent) => Promise<LambdaFunctionURLResult>;

export function createApp({ ai, limits, accounts, checkSignIn, checkIntegrity, findUser, saveReport, contactEmail }: Services): App {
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

  function readBody(event: LambdaFunctionURLEvent, mostBytes: number, tooLong: string): Buffer {
    const body = Buffer.from(event.body ?? '', event.isBase64Encoded ? 'base64' : 'utf8');
    if (body.length > mostBytes) throw new UserError(413, tooLong);
    return body;
  }

  function route<R extends Sender>(parse: (body: string) => R, answer: (request: R, user: User) => Promise<object>, withPhotos = false) {
    return async (event: LambdaFunctionURLEvent) => {
      const body = withPhotos
        ? readBody(event, MAX_PHOTO_BYTES, 'These photos are too large. Choose fewer.')
        : readBody(event, MAX_BODY_BYTES, 'This holds too much text. Choose fewer pages.');
      const request = parse(body.toString('utf8'));
      await checkIntegrity(event.headers['x-integrity-token'], body);
      const user = await findUser(request);
      // Free use counts for the phone and for the account, so a new phone does not start again from zero.
      if (!user.pro && request.session) user.account = await accounts.find(request.session);
      return answer(request, user);
    };
  }

  /** For a signed-in phone. Signing in was only possible with the real app, so these need no new proof from Google Play. */
  function accountRoute<R extends Session>(parse: (body: string) => R, answer: (request: R, account: string) => Promise<object>) {
    return async (event: LambdaFunctionURLEvent) => {
      const request = parse(readBody(event, MAX_SAVE_BYTES, 'Your progress is too large to save. Delete study sets that you no longer need.').toString('utf8'));
      const account = await accounts.find(request.session);
      if (!account) throw new UserError(401, 'You are signed out. Sign in again to save your progress.');
      return answer(request, account);
    };
  }

  const routes: Record<string, (event: LambdaFunctionURLEvent) => Promise<object>> = {
    'GET /api/health': async () => ({ ok: true }),

    'POST /api/study-sets/generate': route(parseStudySet, (request, user) =>
      counted('sets', user, async () => {
        const { boards, ...made } = await ai.makeSet(request);
        const material = { ...keepSupported(made, request.pages), boards: keepBoards(boards ?? [], request.pages) };
        if (material.flashcards.length === 0 && material.quizQuestions.length === 0) {
          throw new UserError(422, "We couldn't find enough to study in these pages. Try different pages.");
        }
        return { title: request.title, ...material };
      }),
    ),

    'POST /api/practice-exams/generate': route(parseExam, (request, user) =>
      counted('exams', user, async () => {
        const made = { words: [], notes: [], flashcards: [], quizQuestions: await ai.makeExam(request) };
        const { quizQuestions } = keepSupported(made, request.pages);
        if (quizQuestions.length < FEWEST_EXAM_QUESTIONS) {
          throw new UserError(422, 'There is too little material for a practice exam. Add more to this subject.');
        }
        return { title: request.title, quizQuestions };
      }),
    ),

    'POST /api/study-path/topics': route(parsePath, (request, user) =>
      counted('paths', user, () => ai.makeTopics(request, user.pro)),
    ),

    'POST /api/study-path/start-test': route(parseStartTest, (request, user) =>
      counted('tests', user, async () => ({ questions: await ai.makeStartTest(request) })),
    ),

    'POST /api/study-path/lesson': route(parseLesson, (request, user) => {
      const write = async () => {
        const { pages, boards, material } = await ai.makeLesson(request);
        const kept = keepSupported(material, pages);
        if (kept.quizQuestions.length === 0) throw new UserError(503, "The lesson didn't turn out well. Please try again.");
        return { title: request.topic, pages, boards: keepBoards(boards, pages), ...kept };
      };
      if (request.mistakes.length > 0) return counted('extras', user, write);
      // The free lesson is also one of the free sets, so it adds little to the cost of a free user.
      return counted('topics', user, () => (user.pro ? write() : counted('sets', user, write)));
    }),

    'POST /api/tutor/reply': route(parseTutor, (request, user) =>
      counted('replies', user, () => ai.tutor({ ...request, deep: request.deep && user.pro })),
    ),

    'POST /api/tutor/bonus': route(parseSender, async (_request, user) => {
      await limits.addBonusReplies(user);
      return { ok: true };
    }),

    'POST /api/solve': route(parseSolve, (request, user) => counted('solves', user, () => ai.solve(request)), true),

    'POST /api/written-tests/generate': route(parseWrittenTest, (request, user) =>
      counted('papers', user, async () => {
        const questions = (await ai.makeWrittenTest(request)).filter(quoteCheck(request.pages));
        if (questions.length < FEWEST_WRITTEN_QUESTIONS) throw new UserError(422, 'There is too little material for a written test. Try another set.');
        return { questions };
      }),
    ),

    'POST /api/written-tests/grade': route(parseGrade, (request, user) => counted('gradings', user, () => ai.grade(request))),

    'POST /api/papers/grade': route(parsePaper, (request, user) => counted('papers', user, () => ai.gradePaper(request)), true),

    'POST /api/podcasts/generate': route(parsePodcast, (request, user) => counted('podcasts', user, () => ai.makePodcast(request))),

    'POST /api/account/sign-in': route(parseSignIn, async ({ idToken, deviceId }) => {
      const { account, session, saved } = await accounts.signIn(await checkSignIn(idToken, deviceId));
      await limits.link(deviceId, account);
      return { session, saved };
    }),

    'POST /api/account/save': accountRoute(parseSave, async ({ data, base, replace }, account) => {
      await limits.reserve('saves', { id: account, pro: false });
      const revision = await accounts.save(account, data, base, replace);
      if (!revision) throw new UserError(409, 'Another phone has saved newer progress.');
      return { revision };
    }),

    // `base` is what the phone already has, so that unchanged progress is not sent again.
    'POST /api/account/load': accountRoute(parseSession, async ({ base }, account) => {
      const progress = await accounts.load(account);
      return progress && progress.revision === base ? { revision: base } : { ...progress };
    }),

    'POST /api/account/sign-out': accountRoute(parseSession, async ({ session }) => {
      await accounts.signOut(session);
      return { ok: true };
    }),

    'POST /api/account/delete': accountRoute(parseSession, async (_request, account) => {
      await accounts.remove(account);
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
