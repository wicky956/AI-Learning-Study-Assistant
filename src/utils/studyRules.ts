import type {
  BadgeStatus,
  CardStyleId,
  Flashcard,
  PlanScheduleDay,
  QuizAttempt,
  ReadinessBreakdown,
  StudySet,
  SubscriptionPlan,
  ThemeId,
  UsageCounters,
  UserProfile,
} from '../types/study';
import { isCardRemembered } from './fsrs';

export const POINTS_PER_CARD = 1;
export const POINTS_PER_CORRECT_QUIZ = 2;
export const POINTS_FOR_DAILY_PLAN = 20;
export const POINTS_FOR_PRACTICE_EXAM = 50;
export const POINTS_PER_LEVEL = 500;
export const REWARDED_AD_BONUS_REPLIES = 5;

export interface PlanLimits {
  studySetsPerMonth: number;
  tutorRepliesPerMonth: number;
  practiceExamsPerMonth: number;
  maxWorkspaces: number;
  hasAds: boolean;
}

export const FREE_LIMITS: PlanLimits = {
  studySetsPerMonth: 3,
  tutorRepliesPerMonth: 10,
  practiceExamsPerMonth: 1,
  maxWorkspaces: 1,
  hasAds: true,
};

export const PRO_LIMITS: PlanLimits = {
  studySetsPerMonth: 20,
  tutorRepliesPerMonth: 200,
  practiceExamsPerMonth: 20,
  maxWorkspaces: 999,
  hasAds: false,
};

export function isProPlan(plan: SubscriptionPlan): boolean {
  return plan === 'exam_pass' || plan === 'monthly' || plan === 'yearly';
}

export function getPlanLimits(plan: SubscriptionPlan): PlanLimits {
  return isProPlan(plan) ? PRO_LIMITS : FREE_LIMITS;
}

export type AgePolicy =
  | { allowed: false; reason: string }
  | { allowed: true; adMode: 'non_personalized' | 'standard' };

/**
 * Enforces Section 11 & Section 7 age rules:
 * - Under 13: blocked
 * - 13 to 17: allowed, strictly non-personalized ads
 * - 18+: allowed, standard ads
 */
export function evaluateAgePolicy(age: number): AgePolicy {
  if (!Number.isFinite(age) || age < 13) {
    return {
      allowed: false,
      reason: 'ExamPace is designed for students aged 13 and older.',
    };
  }
  if (age <= 17) {
    return { allowed: true, adMode: 'non_personalized' };
  }
  return { allowed: true, adMode: 'standard' };
}

export function toDateKey(date: Date = new Date()): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function getMonthKey(date: Date = new Date()): string {
  return toDateKey(date).slice(0, 7);
}

export function getNextMonthResetDate(date: Date = new Date()): string {
  const next = new Date(date.getFullYear(), date.getMonth() + 1, 1);
  return next.toLocaleDateString('en-US', { month: 'long', day: 'numeric', year: 'numeric' });
}

export function daysUntilDate(examDate: string | null, today = new Date()): number | null {
  if (!examDate) return null;
  const start = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  const parts = examDate.split('-').map(Number);
  if (parts.length !== 3 || parts.some(Number.isNaN)) return null;
  const target = new Date(parts[0], parts[1] - 1, parts[2]);
  return Math.round((target.getTime() - start.getTime()) / (24 * 60 * 60 * 1000));
}

/**
 * Readiness score (0 to 100%):
 * - 50% from remembered flashcards
 * - 30% from quiz results
 * - 20% from topics covered
 */
export function calculateReadinessScore(
  sets: StudySet[],
  attempts: QuizAttempt[]
): ReadinessBreakdown {
  const allCards: Flashcard[] = sets.flatMap((s) => s.flashcards);
  const totalCards = allCards.length;
  const rememberedCards = allCards.filter(isCardRemembered).length;
  const cardsScore = totalCards > 0 ? Math.round((rememberedCards / totalCards) * 100) : 0;

  const recentAttempts = attempts.slice(-10);
  let quizScore = 0;
  if (recentAttempts.length > 0) {
    const totalCorrect = recentAttempts.reduce((sum, a) => sum + a.correctCount, 0);
    const totalQuestions = recentAttempts.reduce((sum, a) => sum + a.totalCount, 0);
    quizScore = totalQuestions > 0 ? Math.round((totalCorrect / totalQuestions) * 100) : 0;
  }

  const totalTopics = sets.length;
  const topicsCovered = sets.filter((s) => s.covered).length;
  const topicsScore = totalTopics > 0 ? Math.round((topicsCovered / totalTopics) * 100) : 0;

  const hasResults =
    allCards.some((c) => c.lastReviewAt !== null) || attempts.length > 0 || topicsCovered > 0;

  const overall = Math.round(cardsScore * 0.5 + quizScore * 0.3 + topicsScore * 0.2);

  return {
    overall,
    cardsScore,
    quizScore,
    topicsScore,
    rememberedCards,
    totalCards,
    topicsCovered,
    totalTopics,
    hasResults,
  };
}

export interface LevelInfo {
  level: number;
  pointsInLevel: number;
  pointsToNextLevel: number;
  progressPercent: number;
  unlockedThemes: ThemeId[];
  unlockedCardStyles: CardStyleId[];
}

export function calculateLevel(points: number): LevelInfo {
  const safePoints = Math.max(0, Math.floor(points));
  const level = Math.floor(safePoints / POINTS_PER_LEVEL) + 1;
  const pointsInLevel = safePoints % POINTS_PER_LEVEL;
  const pointsToNextLevel = POINTS_PER_LEVEL - pointsInLevel;
  const progressPercent = Math.round((pointsInLevel / POINTS_PER_LEVEL) * 100);

  const unlockedThemes: ThemeId[] = ['cobalt'];
  if (level >= 2) unlockedThemes.push('forest');
  if (level >= 3) unlockedThemes.push('plum');
  if (level >= 4) unlockedThemes.push('crimson');

  const unlockedCardStyles: CardStyleId[] = ['classic'];
  if (level >= 2) unlockedCardStyles.push('lined');
  if (level >= 3) unlockedCardStyles.push('editorial');

  return {
    level,
    pointsInLevel,
    pointsToNextLevel,
    progressPercent,
    unlockedThemes,
    unlockedCardStyles,
  };
}

/**
 * Computes study streak allowing 1 free rest day per 7-day rolling window.
 */
export function calculateStreakWithRestDay(
  completedDates: string[],
  today = new Date()
): { streakDays: number; restDayUsedInWindow: boolean } {
  if (completedDates.length === 0) {
    return { streakDays: 0, restDayUsedInWindow: false };
  }
  const dateSet = new Set(completedDates);
  const cursor = new Date(today.getFullYear(), today.getMonth(), today.getDate());

  // If today isn't finished yet, start counting from yesterday so the streak isn't zeroed mid-day
  if (!dateSet.has(toDateKey(cursor))) {
    cursor.setDate(cursor.getDate() - 1);
  }

  let streakDays = 0;
  let restDayUsedInWindow = false;
  let daysSinceRest = 7;

  for (let i = 0; i < 365; i++) {
    const key = toDateKey(cursor);
    if (dateSet.has(key)) {
      streakDays += 1;
      daysSinceRest += 1;
    } else if (daysSinceRest >= 7) {
      // Allow 1 free rest day per week without breaking streak
      restDayUsedInWindow = true;
      daysSinceRest = 0;
    } else {
      break;
    }
    cursor.setDate(cursor.getDate() - 1);
  }

  return { streakDays, restDayUsedInWindow };
}

/**
 * Generates a daily plan up to the exam date:
 * - Spreads new topics evenly across the first 80% of days
 * - Reserves the last 20% of days strictly for review
 * - Missed-day repair spreads overflow over upcoming days without exceeding dailyMinutes unless approved
 */
export function buildRevisionSchedule(params: {
  topics: string[];
  examDate: string | null;
  dailyMinutes: number;
  missedTopicsCount?: number;
  allowExceedDailyLimit?: boolean;
  today?: Date;
}): {
  days: PlanScheduleDay[];
  reviewStartDayIndex: number;
  totalDays: number;
  needsDailyLimitApproval: boolean;
} {
  const today = params.today ?? new Date();
  const rawDaysLeft = daysUntilDate(params.examDate, today);
  const totalDays = rawDaysLeft === null ? 14 : Math.max(1, Math.min(rawDaysLeft, 60));

  const reviewDaysCount = totalDays >= 5 ? Math.max(1, Math.ceil(totalDays * 0.2)) : totalDays > 1 ? 1 : 0;
  const learnDaysCount = Math.max(1, totalDays - reviewDaysCount);

  const topicsList = params.topics.length > 0 ? params.topics : ['Core Foundations'];
  const missedCount = Math.max(0, params.missedTopicsCount ?? 0);

  const days: PlanScheduleDay[] = [];
  let needsDailyLimitApproval = false;

  for (let i = 0; i < totalDays; i++) {
    const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() + i);
    const isExam = rawDaysLeft !== null && i === totalDays - 1 && rawDaysLeft <= 60;
    const isReview = i >= learnDaysCount;

    if (isExam && totalDays > 1) {
      days.push({
        date: toDateKey(d),
        dayIndex: i,
        phase: 'exam',
        topics: ['Light review & exam day'],
        estimatedMinutes: Math.min(15, params.dailyMinutes),
      });
      continue;
    }

    if (isReview) {
      days.push({
        date: toDateKey(d),
        dayIndex: i,
        phase: 'review',
        topics: ['Spaced review & practice quiz'],
        estimatedMinutes: params.dailyMinutes,
      });
      continue;
    }

    // Spread topics evenly across learnDaysCount
    const topicIdx = Math.floor((i / learnDaysCount) * topicsList.length);
    const assignedTopic = topicsList[Math.min(topicIdx, topicsList.length - 1)];

    let estimatedMinutes = params.dailyMinutes;
    let repairedFromMissed = false;

    if (missedCount > 0 && i < Math.min(missedCount + 2, learnDaysCount)) {
      repairedFromMissed = true;
      const extraMinutes = 5;
      if (params.allowExceedDailyLimit) {
        estimatedMinutes = params.dailyMinutes + extraMinutes;
      } else {
        // Never exceed chosen daily limit without asking
        needsDailyLimitApproval = true;
        estimatedMinutes = params.dailyMinutes;
      }
    }

    days.push({
      date: toDateKey(d),
      dayIndex: i,
      phase: 'learn',
      topics: [assignedTopic],
      estimatedMinutes,
      repairedFromMissed,
    });
  }

  return {
    days,
    reviewStartDayIndex: learnDaysCount,
    totalDays,
    needsDailyLimitApproval,
  };
}

export function evaluateBadges(params: {
  studySets: StudySet[];
  streakDays: number;
  attempts: QuizAttempt[];
  examResultsCount: number;
}): BadgeStatus[] {
  const hasMasteredTopic = params.studySets.some((set) => {
    const setCards = set.flashcards;
    if (setCards.length === 0) return false;
    const remembered = setCards.filter(isCardRemembered).length;
    return remembered / setCards.length >= 0.8;
  });

  const hasFinishedPracticeOrRealExam =
    params.examResultsCount > 0 || params.attempts.some((a) => a.isPracticeExam);

  return [
    {
      id: 'first_set',
      title: 'First study set',
      description: 'Turn your first notes or PDF into cards and a quiz.',
      earned: params.studySets.length >= 1,
    },
    {
      id: 'seven_day_streak',
      title: '7-day streak',
      description: 'Finish your daily plan for 7 days (1 free rest day allowed).',
      earned: params.streakDays >= 7,
    },
    {
      id: 'topic_mastered',
      title: 'Topic mastered',
      description: 'Remember at least 80% of flashcards in any study set.',
      earned: hasMasteredTopic,
    },
    {
      id: 'exam_finished',
      title: 'Exam finished',
      description: 'Complete a timed practice exam or record your real exam result.',
      earned: hasFinishedPracticeOrRealExam,
    },
  ];
}

export function getEffectiveTutorLimit(plan: SubscriptionPlan, usage: UsageCounters, todayKey: string): number {
  const base = getPlanLimits(plan).tutorRepliesPerMonth;
  const bonus = usage.rewardedBonusDate === todayKey ? usage.rewardedBonusReplies : 0;
  return base + bonus;
}

export function checkCountdownUpgradeTrigger(
  profile: UserProfile,
  examDate: string | null,
  hasCompletedQuiz = false,
  today = new Date()
): '30_days' | '14_days' | null {
  if (isProPlan(profile.plan) || !hasCompletedQuiz) return null;
  const daysLeft = daysUntilDate(examDate, today);
  if (daysLeft === null) return null;
  if (daysLeft <= 14 && daysLeft > 0 && !profile.fourteenDayPromptShown) {
    return '14_days';
  }
  if (daysLeft <= 30 && daysLeft > 14 && !profile.thirtyDayPromptShown) {
    return '30_days';
  }
  return null;
}

export function getTopicWeaknessScores(
  sets: StudySet[],
  attempts: QuizAttempt[]
): Array<{ setId: string; title: string; accuracy: number | null; rememberedPct: number; isWeak: boolean }> {
  return sets.map((set) => {
    const totalCards = set.flashcards.length;
    const remembered = set.flashcards.filter(isCardRemembered).length;
    const rememberedPct = totalCards > 0 ? Math.round((remembered / totalCards) * 100) : 0;

    const setAttempts = attempts.filter((a) => a.setId === set.id);
    let accuracy: number | null = null;
    if (setAttempts.length > 0) {
      const correct = setAttempts.reduce((s, a) => s + a.correctCount, 0);
      const total = setAttempts.reduce((s, a) => s + a.totalCount, 0);
      accuracy = total > 0 ? Math.round((correct / total) * 100) : null;
    }

    const isWeak = (accuracy !== null && accuracy < 70) || (totalCards > 0 && rememberedPct < 50);
    return {
      setId: set.id,
      title: set.title,
      accuracy,
      rememberedPct,
      isWeak,
    };
  });
}
