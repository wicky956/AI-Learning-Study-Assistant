import test from 'node:test';
import assert from 'node:assert/strict';
import {
  MAX_SESSION_CARDS,
  getDueCards,
  isCardRemembered,
  rateFlashcard,
} from './fsrs';
import {
  buildRevisionSchedule,
  calculateLevel,
  calculateReadinessScore,
  calculateStreakWithRestDay,
  evaluateAgePolicy,
  evaluateBadges,
} from './studyRules';
import {
  detectCrisisIntent,
  filterGroundedItems,
  searchRelevantPassages,
} from './passageSearch';
import type { Flashcard, QuizAttempt, StudySet } from '../types/study';

function makeCard(id: string, overrides: Partial<Flashcard> = {}): Flashcard {
  return {
    id,
    setId: 'set-1',
    topic: 'Cellular Respiration',
    front: `Question ${id}`,
    back: `Answer ${id}`,
    sourcePage: 1,
    supportingQuote: 'Glycolysis occurs in the cytoplasm and produces 2 ATP.',
    stability: 0.4,
    difficulty: 5,
    reps: 0,
    lapses: 0,
    lastReviewAt: null,
    dueAt: new Date(Date.now() - 1000).toISOString(),
    ...overrides,
  };
}

test('FSRS caps a flashcard session at 40 cards even when 60 are overdue', () => {
  const cards = Array.from({ length: 60 }, (_, i) => makeCard(`c-${i}`));
  const result = getDueCards(cards, new Date());
  assert.equal(result.sessionCards.length, MAX_SESSION_CARDS);
  assert.equal(result.totalDueCount, 60);
  assert.equal(result.cappedOverflow, 20);
});

test('FSRS rating Good increases stability and marks card remembered, while Again resets reps', () => {
  const base = makeCard('c-1');
  const now = new Date('2026-12-27T12:00:00Z');
  const afterGood = rateFlashcard(base, 'good', now);
  assert.equal(afterGood.reps, 1);
  assert.ok(afterGood.stability >= 1);
  assert.equal(isCardRemembered(afterGood), true);

  const afterAgain = rateFlashcard(afterGood, 'again', now);
  assert.equal(afterAgain.reps, 0);
  assert.equal(afterAgain.lapses, 1);
  assert.equal(isCardRemembered(afterAgain), false);
});

test('Readiness score weights 50% remembered cards, 30% quiz results, 20% topics covered', () => {
  const setA: StudySet = {
    id: 'set-1',
    workspaceId: 'ws-1',
    title: 'Glycolysis',
    sourceType: 'sample',
    sourceName: 'Sample',
    pageRangeLabel: 'Pages 1–2',
    createdAt: new Date().toISOString(),
    pages: [{ pageNumber: 1, text: 'Glycolysis text' }],
    notes: [],
    flashcards: [
      makeCard('c-1', { reps: 2, stability: 4, lastRating: 'good', lastReviewAt: new Date().toISOString() }),
      makeCard('c-2', { reps: 0, stability: 0.4 }),
    ],
    quizQuestions: [],
    covered: true,
  };
  const setB: StudySet = {
    ...setA,
    id: 'set-2',
    title: 'Citric Acid Cycle',
    flashcards: [
      makeCard('c-3', { reps: 2, stability: 4, lastRating: 'easy', lastReviewAt: new Date().toISOString() }),
      makeCard('c-4', { reps: 2, stability: 4, lastRating: 'good', lastReviewAt: new Date().toISOString() }),
    ],
    covered: false,
  };
  // 3 of 4 cards remembered = 75% (50% weight -> 37.5)
  // Quiz accuracy 8/10 = 80% (30% weight -> 24)
  // Topics covered 1/2 = 50% (20% weight -> 10)
  // Total = round(71.5) = 72
  const attempts: QuizAttempt[] = [
    {
      id: 'q-1',
      workspaceId: 'ws-1',
      setId: 'set-1',
      topic: 'Glycolysis',
      correctCount: 8,
      totalCount: 10,
      completedAt: new Date().toISOString(),
    },
  ];
  const score = calculateReadinessScore([setA, setB], attempts);
  assert.equal(score.cardsScore, 75);
  assert.equal(score.quizScore, 80);
  assert.equal(score.topicsScore, 50);
  assert.equal(score.overall, 72);
});

test('Levels advance every 500 points and unlock themes', () => {
  assert.equal(calculateLevel(0).level, 1);
  assert.equal(calculateLevel(499).level, 1);
  assert.equal(calculateLevel(500).level, 2);
  assert.deepEqual(calculateLevel(500).unlockedThemes, ['cobalt', 'forest']);
  assert.equal(calculateLevel(1000).level, 3);
});

test('Streak allows one free rest day per week without resetting', () => {
  const today = new Date(2026, 11, 27); // Dec 27, 2026
  // Completed Dec 27, 26, (missed 25 -> rest day), 24, 23
  const dates = ['2026-12-27', '2026-12-26', '2026-12-24', '2026-12-23'];
  const result = calculateStreakWithRestDay(dates, today);
  assert.equal(result.streakDays, 4);
  assert.equal(result.restDayUsedInWindow, true);
});

test('Revision schedule reserves last 20% of days for review and respects daily cap on missed-day repair', () => {
  const today = new Date(2026, 11, 27);
  const examDate = '2027-01-06'; // 10 days away
  const plan = buildRevisionSchedule({
    topics: ['Glycolysis', 'Citric Acid Cycle', 'Electron Transport'],
    examDate,
    dailyMinutes: 20,
    missedTopicsCount: 1,
    allowExceedDailyLimit: false,
    today,
  });
  assert.equal(plan.totalDays, 10);
  const reviewOrExam = plan.days.filter((d) => d.phase === 'review' || d.phase === 'exam');
  assert.equal(reviewOrExam.length, 2); // 20% of 10 days
  assert.equal(plan.needsDailyLimitApproval, true);
  assert.ok(plan.days.every((d) => d.estimatedMinutes <= 20));
});

test('Age policy blocks under 13, enforces non-personalized ads for 13-17, standard for 18+', () => {
  assert.equal(evaluateAgePolicy(12).allowed, false);
  const teen = evaluateAgePolicy(15);
  assert.equal(teen.allowed, true);
  if (teen.allowed) assert.equal(teen.adMode, 'non_personalized');
  const adult = evaluateAgePolicy(21);
  assert.equal(adult.allowed, true);
  if (adult.allowed) assert.equal(adult.adMode, 'standard');
});

test('Passage search ranks matching student pages first and crisis detection catches self-harm', () => {
  const passages = searchRelevantPassages('ATP synthase proton gradient', [
    {
      setTitle: 'Biology Ch 9',
      pages: [
        { pageNumber: 1, text: 'History of cell theory and microscope optics.' },
        { pageNumber: 4, text: 'ATP synthase uses the proton gradient across the inner mitochondrial membrane.' },
      ],
    },
  ]);
  assert.equal(passages[0]?.pageNumber, 4);
  assert.equal(detectCrisisIntent('I want to hurt myself before finals'), true);
  assert.equal(detectCrisisIntent('How does glycolysis produce pyruvate?'), false);
});

test('Grounding filter drops items without valid source page or supporting quote', () => {
  const items = [
    { id: '1', sourcePage: 2, supportingQuote: 'Pyruvate enters the mitochondrial matrix.' },
    { id: '2', sourcePage: 99, supportingQuote: 'Invalid page number.' },
    { id: '3', sourcePage: 2, supportingQuote: '' },
  ];
  const filtered = filterGroundedItems(items, [1, 2, 3]);
  assert.equal(filtered.length, 1);
  assert.equal(filtered[0].id, '1');
});

test('Badges evaluate earned states accurately', () => {
  const badges = evaluateBadges({
    studySets: [],
    streakDays: 7,
    attempts: [],
    examResultsCount: 1,
  });
  assert.equal(badges.find((b) => b.id === 'first_set')?.earned, false);
  assert.equal(badges.find((b) => b.id === 'seven_day_streak')?.earned, true);
  assert.equal(badges.find((b) => b.id === 'exam_finished')?.earned, true);
});
