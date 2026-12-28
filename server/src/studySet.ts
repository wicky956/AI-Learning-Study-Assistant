import { UserError } from './errors.ts';

export const MAX_PAGES = 20;
export const MAX_CHARACTERS = 90_000;

export interface Page {
  pageNumber: number;
  text: string;
}

export interface StudySetRequest {
  deviceId: string;
  title: string;
  pages: Page[];
}

export interface Note {
  heading: string;
  bullets: string[];
  sourcePage: number;
}

export interface Flashcard {
  front: string;
  back: string;
  sourcePage: number;
  supportingQuote: string;
}

export interface QuizQuestion {
  question: string;
  choices: string[];
  correctIndex: number;
  explanation: string;
  sourcePage: number;
  supportingQuote: string;
}

export interface StudyMaterial {
  notes: Note[];
  flashcards: Flashcard[];
  quizQuestions: QuizQuestion[];
}

export function parseRequest(body: string): StudySetRequest {
  let json: any;
  try {
    json = JSON.parse(body);
  } catch {
    throw new UserError(400, 'The app sent a request the server could not read.');
  }
  if (typeof json?.deviceId !== 'string' || !/^[0-9a-f]{64}$/.test(json.deviceId)) {
    throw new UserError(400, 'Please update the app and try again.');
  }
  if (!Array.isArray(json.pages) || json.pages.length === 0) {
    throw new UserError(400, 'Add at least one page of study material.');
  }
  if (json.pages.length > MAX_PAGES) {
    throw new UserError(400, `A study set covers up to ${MAX_PAGES} pages. Choose a smaller part.`);
  }
  const pages: Page[] = json.pages.map((page: any) => {
    if (!Number.isInteger(page?.pageNumber) || page.pageNumber < 1 || typeof page.text !== 'string') {
      throw new UserError(400, 'The app sent a page the server could not read.');
    }
    return { pageNumber: page.pageNumber, text: page.text.trim() };
  });
  if (new Set(pages.map((page) => page.pageNumber)).size !== pages.length) {
    throw new UserError(400, 'The app sent the same page twice.');
  }
  const characters = pages.reduce((sum, page) => sum + page.text.length, 0);
  if (characters < 100) {
    throw new UserError(422, 'There is too little text to study. Add more pages.');
  }
  if (characters > MAX_CHARACTERS) {
    throw new UserError(422, 'These pages hold too much text for one set. Choose fewer pages.');
  }
  const title = typeof json.title === 'string' ? json.title.trim().slice(0, 120) : '';
  return { deviceId: json.deviceId, title: title || 'Study set', pages };
}

function words(text: string): string {
  return ` ${text.toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(Boolean).join(' ')} `;
}

/** Drops everything that does not quote the page it names. The app checks the same rule again. */
export function keepSupported(material: StudyMaterial, pages: Page[]): StudyMaterial {
  const pageWords = new Map(pages.map((page) => [page.pageNumber, words(page.text)]));
  const supported = (item: { sourcePage: number; supportingQuote: string }) => {
    const quote = words(item.supportingQuote);
    return quote.trim().split(' ').length >= 3 && (pageWords.get(item.sourcePage)?.includes(quote) ?? false);
  };
  return {
    notes: material.notes.filter((note) => note.bullets.length > 0 && pageWords.has(note.sourcePage)),
    flashcards: material.flashcards.filter((card) => card.front.trim() && card.back.trim() && supported(card)),
    quizQuestions: material.quizQuestions.filter(
      (question) =>
        question.choices.length === 4 &&
        new Set(question.choices.map((choice) => choice.trim().toLowerCase())).size === 4 &&
        question.correctIndex >= 0 &&
        question.correctIndex <= 3 &&
        supported(question),
    ),
  };
}
