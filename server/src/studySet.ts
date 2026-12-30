import { type Board, usableDrawing } from './board.ts';

export interface Page {
  pageNumber: number;
  text: string;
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

/** A question that the student answers in their own words. */
export interface WrittenQuestion {
  question: string;
  maxPoints: number;
  sourcePage: number;
  supportingQuote: string;
}

/** A term of the subject with what it means. */
export interface Word {
  word: string;
  meaning: string;
  sourcePage: number;
  supportingQuote: string;
}

export interface StudyMaterial {
  words: Word[];
  notes: Note[];
  flashcards: Flashcard[];
  quizQuestions: QuizQuestion[];
}

export function hasValidChoices({ choices, correctIndex }: Pick<QuizQuestion, 'choices' | 'correctIndex'>): boolean {
  return choices.length === 4 && new Set(choices.map((choice) => choice.trim().toLowerCase())).size === 4 && correctIndex >= 0 && correctIndex <= 3;
}

/** Tells if an item quotes the page it names. */
export function quoteCheck(pages: Page[]): (item: { sourcePage: number; supportingQuote: string }) => boolean {
  const pageWords = new Map(pages.map((page) => [page.pageNumber, words(page.text)]));
  return (item) => {
    const quote = words(item.supportingQuote);
    return quote.trim().split(' ').length >= 3 && (pageWords.get(item.sourcePage)?.includes(quote) ?? false);
  };
}

/** Drops everything that does not quote the page it names. The app checks the same rule again. */
export function keepSupported(material: StudyMaterial, pages: Page[]): StudyMaterial {
  const known = new Set(pages.map((page) => page.pageNumber));
  const supported = quoteCheck(pages);
  return {
    words: (material.words ?? []).filter((one) => one.word.trim() && one.meaning.trim() && supported(one)),
    notes: material.notes.filter((note) => note.bullets.length > 0 && known.has(note.sourcePage)),
    flashcards: material.flashcards.filter((card) => card.front.trim() && card.back.trim() && supported(card)),
    quizQuestions: material.quizQuestions.filter(
      (question) => hasValidChoices(question) && supported(question),
    ),
  };
}

/** Keeps one board for each page, without drawings that the app could not draw. */
export function keepBoards(boards: Board[], pages: Page[]): Board[] {
  const open = new Set(pages.map((page) => page.pageNumber));
  return boards
    .filter((board) => board.say.trim() && open.delete(board.page))
    .map((board) => ({ page: board.page, say: board.say.trim(), simpler: board.simpler.trim(), drawing: usableDrawing(board.drawing) }));
}

function words(text: string): string {
  return ` ${text.toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(Boolean).join(' ')} `;
}
