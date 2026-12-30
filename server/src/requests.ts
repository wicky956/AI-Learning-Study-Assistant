import { UserError } from './errors.ts';
import type { Page } from './studySet.ts';

const MAX_SET_PAGES = 20;
const MAX_EXAM_PAGES = 60;
const MAX_CHARACTERS = 90_000;
const MAX_MESSAGES = 8;
const MAX_MISTAKES = 4;
const EXAM_QUESTIONS = 40;
const MAX_SYLLABUS = 12_000;
const MAX_TOPICS = 40;
const WRITTEN_QUESTIONS = 5;
const MAX_PAPER_PHOTOS = 4;

/** Sent with every request: which phone it is and, for Pro, the Google Play purchase. */
export interface Sender {
  deviceId: string;
  purchaseToken?: string;
  /** Sent when the student signed in to save progress. */
  session?: string;
}

/** Sent by a signed-in phone about its saved progress. */
export interface Session {
  session: string;
  /** The save that the phone has. */
  base?: string;
}

export interface SaveRequest extends Session {
  data: string;
  /** The student chose this phone's progress over the saved one. */
  replace: boolean;
}

export interface SignInRequest extends Sender {
  idToken: string;
}

export const LEVELS = ['school', 'college', 'university', 'masters'] as const;
export const SKILLS = ['beginner', 'intermediate', 'advanced'] as const;
export const AIMS = ['pass', 'top_grade'] as const;

/** What the student is in: it decides what to teach. */
export const STAGES = ['class_8', 'class_9', 'class_10', 'class_11', 'class_12', 'college', 'university', 'masters', 'work', 'exam', 'myself'] as const;
/** How to explain, by age: from 13, from 16, or for adults. */
export const STYLES = ['young', 'student', 'adult'] as const;

/** Who the material is for. Only these fixed words are accepted, so nothing here can carry instructions to the AI. */
export interface Learner {
  /** App versions before 0.17.0 send neither of these two. */
  stage?: (typeof STAGES)[number];
  style?: (typeof STYLES)[number];
  level: (typeof LEVELS)[number];
  skill: (typeof SKILLS)[number];
  aim: (typeof AIMS)[number];
}

export interface MaterialRequest extends Sender {
  learner: Learner;
  title: string;
  pages: Page[];
}

export const TUTOR_MODES = ['guide', 'simpler', 'example', 'quiz', 'mistakes'] as const;
export type TutorMode = (typeof TUTOR_MODES)[number];

export interface TutorMessage {
  role: 'student' | 'tutor';
  text: string;
}

/** A quiz question that the student answered wrong. */
export interface Mistake {
  question: string;
  rightAnswer: string;
  /** What the student picked instead. */
  chosen?: string;
}

export interface TutorRequest extends Sender {
  learner: Learner;
  subject: string;
  mode: TutorMode;
  /** Pro students can ask the stronger model. */
  deep: boolean;
  messages: TutorMessage[];
  passages: Page[];
  mistakes: Mistake[];
}

/** The subject the AI writes material for. The student types all three texts. */
export interface PathRequest extends Sender {
  learner: Learner;
  subject: string;
  examBoard: string;
  syllabus: string;
  /** The student knows something already, so a few questions find the place to begin. */
  check: boolean;
}

export interface StartTestRequest extends Sender {
  learner: Learner;
  subject: string;
  examBoard: string;
  topics: string[];
}

export interface LessonRequest extends Sender {
  learner: Learner;
  subject: string;
  examBoard: string;
  topic: string;
  summary: string;
  /** The other topics of the subject, which have their own lessons. */
  others: string[];
  /** Parts of the student's own material about this topic. */
  pages: Page[];
  /** Given for a short extra lesson about just these wrong answers. */
  mistakes: Mistake[];
}

/** A homework question as a photo, as text, or both. */
export interface SolveRequest extends Sender {
  learner: Learner;
  subject: string;
  question: string;
  image?: string;
}

export interface WrittenTestRequest extends MaterialRequest {
  questions: number;
}

export interface GradeRequest extends Sender {
  learner: Learner;
  subject: string;
  answers: { question: string; maxPoints: number; answer: string }[];
  /** The pages the questions came from. */
  pages: Page[];
}

/** The student's own work, for example a practice paper written by hand. */
export interface PaperRequest extends Sender {
  learner: Learner;
  subject: string;
  /** What the paper is about, and how it is graded. Can be empty. */
  task: string;
  text: string;
  images: string[];
}

export interface Report extends Sender {
  kind: 'question' | 'tutor' | 'lesson' | 'solution' | 'grading' | 'podcast';
  text: string;
  sourcePage?: number;
}

function shortText(value: unknown, length: number): string {
  return typeof value === 'string' ? value.trim().slice(0, length) : '';
}

function parse(body: string): any {
  try {
    const json = JSON.parse(body);
    if (json && typeof json === 'object') return json;
  } catch {
    // Reported below.
  }
  throw new UserError(400, 'The app sent a request the server could not read.');
}

function sender(json: any): Sender {
  if (typeof json.deviceId !== 'string' || !/^[0-9a-f]{64}$/.test(json.deviceId)) {
    throw new UserError(400, 'Please update the app and try again.');
  }
  return {
    deviceId: json.deviceId,
    purchaseToken: shortText(json.purchaseToken, 2000) || undefined,
    session: shortText(json.session, 200) || undefined,
  };
}

/** The first app versions send no learner. They get material that suits everyone from 13. */
function learner(value: any): Learner {
  const pick = <T extends string>(all: readonly T[], choice: unknown, otherwise: T) => all.find((one) => one === choice) ?? otherwise;
  return {
    stage: STAGES.find((one) => one === value?.stage),
    style: STYLES.find((one) => one === value?.style),
    level: pick(LEVELS, value?.level, 'school'),
    skill: pick(SKILLS, value?.skill, 'intermediate'),
    aim: pick(AIMS, value?.aim, 'pass'),
  };
}

/** App versions before 0.8.0 send none. */
function mistakes(value: unknown): Mistake[] {
  return (Array.isArray(value) ? value : [])
    .slice(0, MAX_MISTAKES)
    .map((one: any) => ({
      question: shortText(one?.question, 400),
      rightAnswer: shortText(one?.rightAnswer, 300),
      chosen: shortText(one?.chosen, 300) || undefined,
    }))
    .filter((one: Mistake) => one.question && one.rightAnswer);
}

function pages(value: unknown, most: number): Page[] {
  if (!Array.isArray(value) || value.length === 0) throw new UserError(400, 'Add at least one page of study material.');
  if (value.length > most) throw new UserError(400, `Choose ${most} pages or fewer.`);
  const result = value.map((page) => {
    if (!Number.isInteger(page?.pageNumber) || page.pageNumber < 1 || typeof page.text !== 'string') {
      throw new UserError(400, 'The app sent a page the server could not read.');
    }
    return { pageNumber: page.pageNumber, text: page.text.trim() };
  });
  if (new Set(result.map((page) => page.pageNumber)).size !== result.length) {
    throw new UserError(400, 'The app sent the same page twice.');
  }
  if (result.reduce((sum, page) => sum + page.text.length, 0) > MAX_CHARACTERS) {
    throw new UserError(422, 'These pages hold too much text. Choose fewer pages.');
  }
  return result;
}

function material(body: string, mostPages: number, fewestCharacters: number): MaterialRequest {
  const json = parse(body);
  const request = {
    ...sender(json),
    learner: learner(json.learner),
    title: shortText(json.title, 120) || 'Study set',
    pages: pages(json.pages, mostPages),
  };
  if (request.pages.reduce((sum, page) => sum + page.text.length, 0) < fewestCharacters) {
    throw new UserError(422, 'There is too little text to study. Add more material.');
  }
  return request;
}

export function parseSignIn(body: string): SignInRequest {
  const json = parse(body);
  const idToken = shortText(json.idToken, 5000);
  if (!idToken) throw new UserError(400, 'The app sent a request the server could not read.');
  return { ...sender(json), idToken };
}

const session = (json: any): Session => ({ session: shortText(json.session, 200), base: shortText(json.base, 100) || undefined });

export const parseSession = (body: string): Session => session(parse(body));

export function parseSave(body: string): SaveRequest {
  const json = parse(body);
  if (typeof json.data !== 'string' || !/^[A-Za-z0-9+/]+={0,2}$/.test(json.data)) {
    throw new UserError(400, 'The app sent progress the server could not read.');
  }
  return { ...session(json), data: json.data, replace: json.replace === true };
}

export const parseSender = (body: string): Sender => sender(parse(body));
export const parseStudySet = (body: string) => material(body, MAX_SET_PAGES, 100);
export const parseExam = (body: string) => ({ ...material(body, MAX_EXAM_PAGES, 1000), questions: EXAM_QUESTIONS });

export function parseTutor(body: string): TutorRequest {
  const json = parse(body);
  const messages: TutorMessage[] = (Array.isArray(json.messages) ? json.messages : [])
    .slice(-MAX_MESSAGES)
    .map((message: any) => ({ role: message?.role === 'tutor' ? 'tutor' : 'student', text: shortText(message?.text, 1500) }))
    .filter((message: TutorMessage) => message.text);
  if (messages.at(-1)?.role !== 'student') throw new UserError(400, 'Type a question for the tutor.');
  return {
    ...sender(json),
    learner: learner(json.learner),
    subject: shortText(json.subject, 80) || 'Study',
    mode: TUTOR_MODES.includes(json.mode) ? json.mode : 'guide',
    deep: json.deep === true,
    messages,
    passages: pages(json.passages, 4).map((page) => ({ ...page, text: page.text.slice(0, 1600) })),
    mistakes: mistakes(json.mistakes),
  };
}

function course(json: any) {
  const subject = shortText(json.subject, 80);
  if (!subject) throw new UserError(400, 'Enter a subject first.');
  return { ...sender(json), learner: learner(json.learner), subject, examBoard: shortText(json.examBoard, 80) };
}

const titles = (value: unknown): string[] =>
  (Array.isArray(value) ? value : []).slice(0, MAX_TOPICS).map((title) => shortText(title, 120)).filter(Boolean);

export function parsePath(body: string): PathRequest {
  const json = parse(body);
  return { ...course(json), syllabus: shortText(json.syllabus, MAX_SYLLABUS), check: json.check === true };
}

export function parseStartTest(body: string): StartTestRequest {
  const json = parse(body);
  const topics = titles(json.topics);
  if (topics.length === 0) throw new UserError(400, 'Make your topic list first.');
  return { ...course(json), topics };
}

export function parseLesson(body: string): LessonRequest {
  const json = parse(body);
  const topic = shortText(json.topic, 120);
  if (!topic) throw new UserError(400, 'Choose a topic first.');
  const own = Array.isArray(json.pages) && json.pages.length > 0 ? pages(json.pages, 4) : [];
  return {
    ...course(json),
    topic,
    summary: shortText(json.summary, 300),
    others: titles(json.others),
    pages: own.map((page) => ({ ...page, text: page.text.slice(0, 1600) })),
    mistakes: mistakes(json.mistakes),
  };
}

/** Photos arrive as JPEG in base64. */
function photos(value: unknown, most: number): string[] {
  const all = Array.isArray(value) ? value : [];
  if (all.length > most) throw new UserError(400, `Choose ${most} photos or fewer.`);
  if (all.some((one) => typeof one !== 'string' || !/^\/9j\/[A-Za-z0-9+/]+={0,2}$/.test(one))) {
    throw new UserError(400, 'The app sent a photo the server could not read.');
  }
  return all;
}

const about = (json: any) => ({ ...sender(json), learner: learner(json.learner), subject: shortText(json.subject, 80) || 'Study' });

export function parseSolve(body: string): SolveRequest {
  const json = parse(body);
  const question = shortText(json.question, 2000);
  const [image] = photos(json.image ? [json.image] : [], 1);
  if (!question && !image) throw new UserError(400, 'Take a photo of the question or type it.');
  return { ...about(json), question, image };
}

export const parseWrittenTest = (body: string): WrittenTestRequest => ({ ...material(body, MAX_SET_PAGES, 100), questions: WRITTEN_QUESTIONS });
export const parsePodcast = (body: string) => material(body, MAX_SET_PAGES, 100);

export function parseGrade(body: string): GradeRequest {
  const json = parse(body);
  const answers = (Array.isArray(json.answers) ? json.answers : []).slice(0, 10).map((one: any) => ({
    question: shortText(one?.question, 600),
    maxPoints: Math.min(20, Math.max(1, Math.round(Number(one?.maxPoints) || 5))),
    answer: shortText(one?.answer, 3000),
  })).filter((one: any) => one.question);
  if (!answers.some((one: any) => one.answer)) throw new UserError(400, 'Write at least one answer first.');
  return { ...about(json), answers, pages: pages(json.pages, 10) };
}

export function parsePaper(body: string): PaperRequest {
  const json = parse(body);
  const request = { ...about(json), task: shortText(json.task, 1000), text: shortText(json.text, 15_000), images: photos(json.images, MAX_PAPER_PHOTOS) };
  if (request.images.length === 0 && request.text.length < 40) throw new UserError(400, 'Add a photo of your paper or type your answer.');
  return request;
}

export function parseReport(body: string): Report {
  const json = parse(body);
  const text = shortText(json.text, 2000);
  if (!text || !['question', 'tutor', 'lesson', 'solution', 'grading', 'podcast'].includes(json.kind)) throw new UserError(400, 'The report is empty.');
  return {
    ...sender(json),
    kind: json.kind,
    text,
    sourcePage: Number.isInteger(json.sourcePage) ? json.sourcePage : undefined,
  };
}
