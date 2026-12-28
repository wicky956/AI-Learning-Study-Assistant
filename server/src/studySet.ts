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

export interface StudyMaterial {
  notes: Note[];
  flashcards: Flashcard[];
  quizQuestions: QuizQuestion[];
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

function words(text: string): string {
  return ` ${text.toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(Boolean).join(' ')} `;
}
