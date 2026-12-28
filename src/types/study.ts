export type SubscriptionPlan = 'free' | 'exam_pass' | 'monthly' | 'yearly';

export type ThemeId = 'cobalt' | 'forest' | 'plum' | 'crimson';
export type CardStyleId = 'classic' | 'lined' | 'editorial';

export type Rating = 'again' | 'good' | 'easy';

export type ScreenId =
  | 'welcome'
  | 'today'
  | 'library'
  | 'new_set'
  | 'notes'
  | 'flashcards'
  | 'quiz'
  | 'practice_exam'
  | 'tutor'
  | 'plan'
  | 'upgrade'
  | 'settings';

export interface SourcePage {
  pageNumber: number;
  text: string;
}

export interface NoteSection {
  id: string;
  heading: string;
  bullets: string[];
  sourcePage: number;
}

export interface Flashcard {
  id: string;
  setId: string;
  topic: string;
  front: string;
  back: string;
  sourcePage: number;
  supportingQuote: string;
  // FSRS state
  stability: number; // in days
  difficulty: number; // 1 to 10
  reps: number;
  lapses: number;
  lastReviewAt: string | null;
  dueAt: string; // ISO string
  lastRating?: Rating;
}

export interface QuizQuestion {
  id: string;
  setId: string;
  topic: string;
  question: string;
  choices: [string, string, string, string];
  correctIndex: number;
  explanation: string;
  sourcePage: number;
  supportingQuote: string;
  reported?: boolean;
}

export interface StudySet {
  id: string;
  workspaceId: string;
  title: string;
  sourceType: 'pdf' | 'photo' | 'notes' | 'sample';
  sourceName: string;
  pageRangeLabel: string;
  createdAt: string;
  pages: SourcePage[];
  notes: NoteSection[];
  flashcards: Flashcard[];
  quizQuestions: QuizQuestion[];
  covered: boolean;
}

export interface QuizAttempt {
  id: string;
  workspaceId: string;
  setId: string;
  topic: string;
  correctCount: number;
  totalCount: number;
  completedAt: string;
  isPracticeExam?: boolean;
}

export interface ExamResultRecord {
  id: string;
  workspaceId: string;
  subject: string;
  examDate: string;
  predictedReadiness: number;
  actualScore: string;
  recordedAt: string;
}

export interface Workspace {
  id: string;
  subject: string;
  examDate: string | null; // YYYY-MM-DD or null for lifelong learner
  dailyMinutes: number;
  createdAt: string;
  examCompleted?: boolean;
}

export interface TutorMessage {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  citedPages?: number[];
  isSafetyResponse?: boolean;
  reported?: boolean;
  createdAt: string;
}

export interface UsageCounters {
  monthKey: string; // YYYY-MM
  studySetsCreated: number;
  tutorRepliesUsed: number;
  practiceExamsTaken: number;
  rewardedBonusDate: string | null; // YYYY-MM-DD
  rewardedBonusReplies: number;
}

export interface PlanScheduleDay {
  date: string; // YYYY-MM-DD
  dayIndex: number;
  phase: 'learn' | 'review' | 'exam';
  topics: string[];
  estimatedMinutes: number;
  repairedFromMissed?: boolean;
}

export interface ReadinessBreakdown {
  overall: number; // 0-100
  cardsScore: number; // 0-100 (50% weight)
  quizScore: number; // 0-100 (30% weight)
  topicsScore: number; // 0-100 (20% weight)
  rememberedCards: number;
  totalCards: number;
  topicsCovered: number;
  totalTopics: number;
  hasResults: boolean;
}

export interface BadgeStatus {
  id: 'first_set' | 'seven_day_streak' | 'topic_mastered' | 'exam_finished';
  title: string;
  description: string;
  earned: boolean;
}

export interface DailyProgress {
  date: string; // YYYY-MM-DD
  cardsReviewed: number;
  quizzesCompleted: number;
  planCompleted: boolean;
}

export interface UserProfile {
  onboarded: boolean;
  age: number | null;
  reminderEnabled: boolean;
  reminderTime: string; // HH:MM
  selectedTheme: ThemeId;
  selectedCardStyle: CardStyleId;
  plan: SubscriptionPlan;
  planActivatedAt: string | null;
  points: number;
  streakDays: number;
  completedDates: string[]; // YYYY-MM-DD
  restDaysUsedThisWeek: string[]; // YYYY-MM-DD
  firstQuizPromptShown: boolean;
  thirtyDayPromptShown: boolean;
  fourteenDayPromptShown: boolean;
  missedDayExtraMinutesApproved: boolean;
}

export interface AppState {
  profile: UserProfile;
  workspaces: Workspace[];
  activeWorkspaceId: string;
  studySets: StudySet[];
  quizAttempts: QuizAttempt[];
  examResults: ExamResultRecord[];
  tutorHistory: Record<string, TutorMessage[]>; // keyed by workspaceId
  usage: UsageCounters;
  todayProgress: DailyProgress;
}
