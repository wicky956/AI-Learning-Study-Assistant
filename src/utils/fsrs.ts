import type { Flashcard, Rating } from '../types/study';

export const MAX_SESSION_CARDS = 40;
const DAY_MS = 24 * 60 * 60 * 1000;

export interface FSRSPreview {
  again: string;
  good: string;
  easy: string;
}

function clamp(value: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, value));
}

export function formatIntervalLabel(days: number): string {
  if (days < 1 / 24) {
    const mins = Math.max(1, Math.round(days * 24 * 60));
    return `${mins} min`;
  }
  if (days < 1) {
    const hrs = Math.max(1, Math.round(days * 24));
    return `${hrs} hr`;
  }
  const rounded = Math.round(days);
  if (rounded === 1) return '1 day';
  if (rounded < 30) return `${rounded} days`;
  const months = (rounded / 30).toFixed(1).replace(/\.0$/, '');
  return `${months} mo`;
}

/**
 * Computes next FSRS-inspired stability, difficulty, and interval (in days).
 * Schedules cards shortly before predicted forgetting (90% target retrievability).
 */
export function computeNextFSRS(
  card: Pick<Flashcard, 'stability' | 'difficulty' | 'reps' | 'lapses'>,
  rating: Rating
): { stability: number; difficulty: number; intervalDays: number; reps: number; lapses: number } {
  const prevStability = card.stability > 0 ? card.stability : 0.4;
  const prevDifficulty = card.difficulty > 0 ? card.difficulty : 5;

  if (rating === 'again') {
    const nextDifficulty = clamp(prevDifficulty + 1.1, 1, 10);
    const nextStability = Math.max(0.25, prevStability * 0.35);
    return {
      stability: Number(nextStability.toFixed(2)),
      difficulty: Number(nextDifficulty.toFixed(2)),
      intervalDays: 10 / (24 * 60), // 10 minutes
      reps: 0,
      lapses: card.lapses + 1,
    };
  }

  if (rating === 'good') {
    const nextDifficulty = clamp(prevDifficulty - 0.15, 1, 10);
    const growth = card.reps === 0 ? 1.8 : 1.7 + (10 - nextDifficulty) * 0.12;
    const nextStability = card.reps === 0 ? 1 : clamp(prevStability * growth, 1, 180);
    return {
      stability: Number(nextStability.toFixed(2)),
      difficulty: Number(nextDifficulty.toFixed(2)),
      intervalDays: Math.max(1, Math.round(nextStability)),
      reps: card.reps + 1,
      lapses: card.lapses,
    };
  }

  // rating === 'easy'
  const nextDifficulty = clamp(prevDifficulty - 0.65, 1, 10);
  const growth = card.reps === 0 ? 3.5 : 2.3 + (10 - nextDifficulty) * 0.18;
  const nextStability = card.reps === 0 ? 4 : clamp(prevStability * growth, 2, 365);
  return {
    stability: Number(nextStability.toFixed(2)),
    difficulty: Number(nextDifficulty.toFixed(2)),
    intervalDays: Math.max(2, Math.round(nextStability)),
    reps: card.reps + 1,
    lapses: card.lapses,
  };
}

export function previewIntervals(card: Flashcard): FSRSPreview {
  return {
    again: formatIntervalLabel(computeNextFSRS(card, 'again').intervalDays),
    good: formatIntervalLabel(computeNextFSRS(card, 'good').intervalDays),
    easy: formatIntervalLabel(computeNextFSRS(card, 'easy').intervalDays),
  };
}

export function rateFlashcard(card: Flashcard, rating: Rating, now = new Date()): Flashcard {
  const next = computeNextFSRS(card, rating);
  const dueTime = now.getTime() + next.intervalDays * DAY_MS;

  return {
    ...card,
    stability: next.stability,
    difficulty: next.difficulty,
    reps: next.reps,
    lapses: next.lapses,
    lastReviewAt: now.toISOString(),
    dueAt: new Date(dueTime).toISOString(),
    lastRating: rating,
  };
}

/**
 * Returns due cards sorted by most overdue first, strictly capped at 40 cards per session
 * so a missed week never creates an overwhelming backlog.
 */
export function getDueCards(
  cards: Flashcard[],
  now = new Date(),
  cap = MAX_SESSION_CARDS
): { sessionCards: Flashcard[]; totalDueCount: number; cappedOverflow: number } {
  const nowMs = now.getTime();
  const due = cards
    .filter((c) => new Date(c.dueAt).getTime() <= nowMs)
    .sort((a, b) => new Date(a.dueAt).getTime() - new Date(b.dueAt).getTime());

  const sessionCards = due.slice(0, cap);
  return {
    sessionCards,
    totalDueCount: due.length,
    cappedOverflow: Math.max(0, due.length - cap),
  };
}

export function isCardRemembered(card: Flashcard): boolean {
  return card.reps >= 1 && card.stability >= 1 && card.lastRating !== 'again';
}
