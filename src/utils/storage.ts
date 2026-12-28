import type { AppState } from '../types/study';
import { createSampleStudySet } from '../data/sampleStudySet';
import { getMonthKey, toDateKey } from './studyRules';

const STORAGE_KEY = 'exampace_state_v1';

export function createInitialState(autostart = false): AppState {
  const now = new Date();
  const defaultExamDate = new Date(now.getTime() + 18 * 24 * 60 * 60 * 1000);
  const wsId = 'ws_default';
  const todayKey = toDateKey(now);
  const monthKey = getMonthKey(now);

  const sampleSet = autostart ? [createSampleStudySet(wsId)] : [];

  return {
    profile: {
      onboarded: autostart,
      age: autostart ? 20 : null,
      reminderEnabled: true,
      reminderTime: '19:00',
      selectedTheme: 'cobalt',
      selectedCardStyle: 'classic',
      plan: 'free',
      planActivatedAt: null,
      points: autostart ? 45 : 0,
      streakDays: autostart ? 2 : 0,
      completedDates: autostart
        ? [
            toDateKey(new Date(now.getTime() - 2 * 86400000)),
            toDateKey(new Date(now.getTime() - 1 * 86400000)),
          ]
        : [],
      restDaysUsedThisWeek: [],
      firstQuizPromptShown: false,
      thirtyDayPromptShown: false,
      fourteenDayPromptShown: false,
      missedDayExtraMinutesApproved: false,
    },
    workspaces: [
      {
        id: wsId,
        subject: 'Biology 101',
        examDate: toDateKey(defaultExamDate),
        dailyMinutes: 20,
        createdAt: now.toISOString(),
      },
    ],
    activeWorkspaceId: wsId,
    studySets: sampleSet,
    quizAttempts: [],
    examResults: [],
    tutorHistory: {},
    usage: {
      monthKey,
      studySetsCreated: 0,
      tutorRepliesUsed: 0,
      practiceExamsTaken: 0,
      rewardedBonusDate: null,
      rewardedBonusReplies: 0,
    },
    todayProgress: {
      date: todayKey,
      cardsReviewed: 0,
      quizzesCompleted: 0,
      planCompleted: false,
    },
  };
}

export function loadAppState(autostart = false): AppState {
  if (autostart) {
    return createInitialState(true);
  }
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return createInitialState(false);
    const parsed = JSON.parse(raw) as AppState;
    if (!parsed || !parsed.profile || !Array.isArray(parsed.workspaces)) {
      return createInitialState(false);
    }

    const todayKey = toDateKey();
    const monthKey = getMonthKey();

    // Roll over monthly counters when month changes
    if (parsed.usage?.monthKey !== monthKey) {
      parsed.usage = {
        monthKey,
        studySetsCreated: 0,
        tutorRepliesUsed: 0,
        practiceExamsTaken: 0,
        rewardedBonusDate: null,
        rewardedBonusReplies: 0,
      };
    }

    // Roll over daily progress when date changes
    if (parsed.todayProgress?.date !== todayKey) {
      parsed.todayProgress = {
        date: todayKey,
        cardsReviewed: 0,
        quizzesCompleted: 0,
        planCompleted: false,
      };
    }

    return parsed;
  } catch {
    return createInitialState(false);
  }
}

export function saveAppState(state: AppState): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Ignore storage quota errors gracefully
  }
}

export function clearAppState(): void {
  try {
    localStorage.removeItem(STORAGE_KEY);
  } catch {
    // Ignore
  }
}
