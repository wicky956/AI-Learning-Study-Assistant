import { useState } from 'react';
import {
  ArrowRight,
  BookOpen,
  CheckCircle2,
  ClipboardCheck,
  FilePlus2,
  Flame,
  Layers,
  MessageSquare,
  Plus,
  Sparkles,
  Trophy,
} from 'lucide-react';
import type {
  DailyProgress,
  ReadinessBreakdown,
  ScreenId,
  StudySet,
  UserProfile,
  Workspace,
} from '../types/study';
import {
  calculateLevel,
  daysUntilDate,
  isProPlan,
} from '../utils/studyRules';
import { MAX_SESSION_CARDS } from '../utils/fsrs';
import { NativeSponsorCard } from './NativeSponsorCard';

interface TodayScreenProps {
  profile: UserProfile;
  workspaces: Workspace[];
  activeWorkspace: Workspace;
  sets: StudySet[];
  readiness: ReadinessBreakdown;
  dueCardsCount: number;
  cappedOverflow: number;
  todayProgress: DailyProgress;
  weakestTopic: { setId: string; title: string } | null;
  countdownTrigger: '30_days' | '14_days' | null;
  onDismissCountdownTrigger: (kind: '30_days' | '14_days') => void;
  onSelectWorkspace: (workspaceId: string) => void;
  onRequestNewWorkspace: (subject: string, examDate: string | null) => void;
  onNavigate: (screen: ScreenId, setId?: string) => void;
  onLoadSampleSet: () => void;
  onRecordExamResult: (actualScore: string, nextSubject: string, nextDate: string | null) => void;
}

export function TodayScreen({
  profile,
  workspaces,
  activeWorkspace,
  sets,
  readiness,
  dueCardsCount,
  cappedOverflow,
  todayProgress,
  weakestTopic,
  countdownTrigger,
  onDismissCountdownTrigger,
  onSelectWorkspace,
  onRequestNewWorkspace,
  onNavigate,
  onLoadSampleSet,
  onRecordExamResult,
}: TodayScreenProps) {
  const [showNewWsForm, setShowNewWsForm] = useState(false);
  const [newWsSubject, setNewWsSubject] = useState('');
  const [showExamResultModal, setShowExamResultModal] = useState(false);
  const [actualScore, setActualScore] = useState('');
  const [nextSubject, setNextSubject] = useState('');
  const [nextDate, setNextDate] = useState('');

  const daysLeft = daysUntilDate(activeWorkspace.examDate);
  const levelInfo = calculateLevel(profile.points);
  const pro = isProPlan(profile.plan);
  const isExamDayOrPast = daysLeft !== null && daysLeft <= 0 && !activeWorkspace.examCompleted;
  const isFinalFourteenDays = daysLeft !== null && daysLeft > 0 && daysLeft <= 14;

  const sessionCardTarget = Math.min(dueCardsCount, MAX_SESSION_CARDS);
  const flashcardsDoneToday = dueCardsCount === 0 && todayProgress.cardsReviewed > 0;
  const quizDoneToday = todayProgress.quizzesCompleted > 0;

  // Readiness SVG ring math
  const radius = 38;
  const circumference = 2 * Math.PI * radius;
  const strokeOffset = circumference - (readiness.overall / 100) * circumference;

  const handleCreateWorkspace = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newWsSubject.trim()) return;
    onRequestNewWorkspace(newWsSubject.trim(), null);
    setNewWsSubject('');
    setShowNewWsForm(false);
  };

  const handleExamResultSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!actualScore.trim()) return;
    onRecordExamResult(
      actualScore.trim(),
      nextSubject.trim() || 'Next Exam Subject',
      nextDate || null
    );
    setShowExamResultModal(false);
    setActualScore('');
    setNextSubject('');
    setNextDate('');
  };

  return (
    <div className="space-y-6">
      {/* Workspace bar + Exam countdown header */}
      <section className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-x-2.5 gap-y-2 text-xs text-slate-500">
            <label htmlFor="workspace-select" className="sr-only">
              Active study workspace
            </label>
            <select
              id="workspace-select"
              value={activeWorkspace.id}
              onChange={(e) => {
                if (e.target.value === '__new__') {
                  if (!pro && workspaces.length >= 1) {
                    onNavigate('upgrade');
                  } else {
                    setShowNewWsForm(true);
                  }
                } else {
                  onSelectWorkspace(e.target.value);
                }
              }}
              className="min-h-[36px] rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-semibold text-slate-800 focus:border-blue-600 focus:outline-none"
            >
              {workspaces.map((ws) => (
                <option key={ws.id} value={ws.id}>
                  {ws.subject}
                </option>
              ))}
              <option value="__new__">
                {pro ? '+ New subject workspace' : '+ Add second workspace (Pro)'}
              </option>
            </select>
            <div className="flex items-center gap-2 font-mono tabular-nums whitespace-nowrap">
              <span>
                {daysLeft === null
                  ? 'Steady learning mode'
                  : daysLeft > 0
                  ? `${daysLeft} ${daysLeft === 1 ? 'day' : 'days'} until exam`
                  : daysLeft === 0
                  ? 'Exam day is today'
                  : 'Exam date reached'}
              </span>
              <span aria-hidden="true">·</span>
              <span>{activeWorkspace.dailyMinutes} min goal</span>
            </div>
          </div>
          <h1 className="mt-2 text-2xl sm:text-3xl font-bold tracking-tight text-slate-900">
            Today&apos;s study plan
          </h1>
        </div>

        <div className="flex items-center gap-3 text-sm">
          <div className="flex items-center gap-1.5 text-slate-700 font-medium font-mono tabular-nums">
            <Flame className="h-4 w-4 text-amber-600" aria-hidden="true" />
            <span>{profile.streakDays}d streak</span>
          </div>
          <span className="text-slate-300" aria-hidden="true">·</span>
          <div className="flex items-center gap-1.5 text-slate-700 font-medium font-mono tabular-nums">
            <Trophy className="h-4 w-4 accent-text" aria-hidden="true" />
            <span>
              Lv {levelInfo.level} ({profile.points} {profile.points === 1 ? 'pt' : 'pts'})
            </span>
          </div>
        </div>
      </section>

      {/* Inline New Workspace form (Pro) */}
      {showNewWsForm && (
        <form
          onSubmit={handleCreateWorkspace}
          className="rounded-2xl border border-slate-200 bg-white p-4 flex flex-col sm:flex-row gap-3 items-stretch sm:items-center"
        >
          <input
            type="text"
            value={newWsSubject}
            onChange={(e) => setNewWsSubject(e.target.value)}
            placeholder="Subject name (e.g., Organic Chemistry)"
            className="flex-1 min-h-[44px] rounded-xl border border-slate-300 px-3.5 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
          />
          <div className="flex gap-2">
            <button
              type="submit"
              className="min-h-[44px] rounded-xl accent-bg px-4 text-sm font-semibold text-white whitespace-nowrap"
            >
              Create workspace
            </button>
            <button
              type="button"
              onClick={() => setShowNewWsForm(false)}
              className="min-h-[44px] rounded-xl border border-slate-200 px-4 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
          </div>
        </form>
      )}

      {/* Exam Day Good-Luck & Result Prompt (Section 6 & 7) */}
      {isExamDayOrPast && (
        <section className="rounded-2xl border border-emerald-200 bg-emerald-50 p-5 sm:p-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <p className="text-xs font-semibold text-emerald-800">Exam day</p>
              <h2 className="mt-1 text-lg font-bold text-slate-900">
                Good luck on your {activeWorkspace.subject} exam!
              </h2>
              <p className="mt-1 text-sm text-slate-700">
                Take a breath and trust your reviews. After the exam, record your result and set your next goal.
              </p>
            </div>
            <button
              type="button"
              onClick={() => setShowExamResultModal(true)}
              className="min-h-[44px] rounded-xl bg-emerald-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-emerald-800 transition-colors whitespace-nowrap shrink-0"
            >
              Record result &amp; next exam
            </button>
          </div>
        </section>
      )}

      {/* 30-day or 14-day Exam Countdown Upgrade Prompt (Section 7) */}
      {countdownTrigger && (
        <section className="rounded-2xl border border-slate-200 bg-white p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <p className="text-xs font-medium accent-text font-mono tabular-nums">
              {daysLeft !== null
                ? `${daysLeft} ${daysLeft === 1 ? 'day' : 'days'} until exam`
                : 'Exam countdown'}
            </p>
            <h2 className="mt-1 text-base font-semibold text-slate-900">
              {countdownTrigger === '14_days'
                ? 'Ready for timed 40-question practice exams?'
                : 'Unlock unlimited practice exams and 20 study sets for exam season.'}
            </h2>
            <p className="mt-1 text-xs text-slate-600">
              Exam Pass is $19.99 once for 3 months — no subscription renewal.
            </p>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => {
                onDismissCountdownTrigger(countdownTrigger);
                onNavigate('upgrade');
              }}
              className="min-h-[44px] rounded-xl accent-bg px-4 text-sm font-semibold text-white whitespace-nowrap"
            >
              See Exam Pass
            </button>
            <button
              type="button"
              onClick={() => onDismissCountdownTrigger(countdownTrigger)}
              className="min-h-[44px] rounded-xl px-3 text-sm font-medium text-slate-600 hover:bg-slate-100"
            >
              Later
            </button>
          </div>
        </section>
      )}

      {/* Main 12-column Desktop Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left Primary Column: Daily Plan Tasks (8 cols) */}
        <div className="lg:col-span-8 space-y-5">
          {sets.length === 0 ? (
            /* Section 4 Empty state: No material */
            <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-slate-100 text-slate-700">
                <FilePlus2 className="h-6 w-6" aria-hidden="true" />
              </div>
              <h2 className="mt-4 text-xl font-bold text-slate-900">No study material yet</h2>
              <p className="mx-auto mt-2 max-w-md text-sm leading-relaxed text-slate-600">
                Upload a PDF, snap a photo of a textbook page, or paste lecture notes to build your
                daily plan in under 3 minutes.
              </p>
              <div className="mt-6 flex flex-col sm:flex-row justify-center gap-3">
                <button
                  type="button"
                  onClick={() => onNavigate('new_set')}
                  className="min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl accent-bg px-5 text-sm font-semibold text-white whitespace-nowrap"
                >
                  <Plus className="h-4 w-4" aria-hidden="true" />
                  Add a PDF or notes
                </button>
                <button
                  type="button"
                  onClick={onLoadSampleSet}
                  className="min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl border border-slate-300 bg-white px-5 text-sm font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap"
                >
                  Try sample Biology chapter
                </button>
              </div>
            </div>
          ) : (
            <div className="rounded-2xl border border-slate-200 bg-white overflow-hidden">
              <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
                <div>
                  <h2 className="text-base font-bold text-slate-900">Daily session</h2>
                  <p className="text-xs text-slate-500">
                    10–25 min core loop · Finish both steps to extend your streak (+20 pts)
                  </p>
                </div>
                {todayProgress.planCompleted ? (
                  <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-700 whitespace-nowrap shrink-0">
                    <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                    Completed today
                  </span>
                ) : (
                  <span className="text-xs font-medium text-slate-500 font-mono tabular-nums whitespace-nowrap shrink-0">
                    {(flashcardsDoneToday ? 1 : 0) + (quizDoneToday ? 1 : 0)} / 2 done
                  </span>
                )}
              </div>

              <div className="divide-y divide-slate-100">
                {/* Step 1: Review Due Flashcards */}
                <div className="p-5 sm:px-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                  <div className="flex items-start gap-4">
                    <div
                      className={`mt-0.5 flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${
                        flashcardsDoneToday
                          ? 'bg-emerald-50 text-emerald-700'
                          : 'accent-soft accent-text'
                      }`}
                    >
                      {flashcardsDoneToday ? (
                        <CheckCircle2 className="h-5 w-5" aria-hidden="true" />
                      ) : (
                        <Layers className="h-5 w-5" aria-hidden="true" />
                      )}
                    </div>
                    <div>
                      <p className="text-xs text-slate-500 font-mono tabular-nums">
                        Step 1 · Spaced repetition (FSRS)
                      </p>
                      <h3 className="mt-0.5 text-base font-semibold text-slate-900">
                        {dueCardsCount > 0
                          ? `Review ${sessionCardTarget} due ${sessionCardTarget === 1 ? 'flashcard' : 'flashcards'}`
                          : 'All due flashcards reviewed'}
                      </h3>
                      <p className="mt-1 text-xs text-slate-600">
                        {cappedOverflow > 0
                          ? `Capped at ${MAX_SESSION_CARDS} cards today (${cappedOverflow} saved for tomorrow so you never fall behind).`
                          : dueCardsCount > 0
                          ? `Scheduled shortly before you forget · +1 pt per card`
                          : 'Great retention! Take a quick quiz or review notes to keep momentum.'}
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onNavigate('flashcards')}
                    className={`min-h-[44px] inline-flex items-center justify-center gap-2 rounded-xl px-4 text-sm font-semibold transition-colors whitespace-nowrap shrink-0 ${
                      dueCardsCount > 0
                        ? 'accent-bg text-white'
                        : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                    }`}
                  >
                    {dueCardsCount > 0 ? 'Start cards' : 'Practice anyway'}
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </button>
                </div>

                {/* Step 2: Take Short Quiz on New or Weak Topic */}
                <div className="p-5 sm:px-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                  <div className="flex items-start gap-4">
                    <div
                      className={`mt-0.5 flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${
                        quizDoneToday
                          ? 'bg-emerald-50 text-emerald-700'
                          : 'bg-slate-100 text-slate-700'
                      }`}
                    >
                      {quizDoneToday ? (
                        <CheckCircle2 className="h-5 w-5" aria-hidden="true" />
                      ) : (
                        <ClipboardCheck className="h-5 w-5" aria-hidden="true" />
                      )}
                    </div>
                    <div>
                      <p className="text-xs text-slate-500 font-mono tabular-nums">
                        Step 2 · 10-question grounded check
                      </p>
                      <h3 className="mt-0.5 text-base font-semibold text-slate-900">
                        {weakestTopic
                          ? `Quiz: ${weakestTopic.title}`
                          : `Quiz: ${sets[0].title}`}
                      </h3>
                      <p className="mt-1 text-xs text-slate-600">
                        Instant source-page explanations · +2 pts per correct answer · Works offline
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onNavigate('quiz', weakestTopic?.setId ?? sets[0].id)}
                    className={`min-h-[44px] inline-flex items-center justify-center gap-2 rounded-xl px-4 text-sm font-semibold transition-colors whitespace-nowrap shrink-0 ${
                      !quizDoneToday && dueCardsCount === 0
                        ? 'accent-bg text-white'
                        : 'border border-slate-200 bg-white text-slate-800 hover:bg-slate-50'
                    }`}
                  >
                    {quizDoneToday ? 'Quiz again' : 'Start quiz'}
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </button>
                </div>

                {/* Step 3: Timed Practice Exam (Highlighted especially in final 14 days) */}
                <div className="p-5 sm:px-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                  <div className="flex items-start gap-4">
                    <div
                      className={`mt-0.5 flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${
                        isFinalFourteenDays
                          ? 'bg-amber-50 text-amber-700'
                          : 'bg-slate-100 text-slate-700'
                      }`}
                    >
                      <BookOpen className="h-5 w-5" aria-hidden="true" />
                    </div>
                    <div>
                      <p className="text-xs text-slate-500 font-mono tabular-nums">
                        {isFinalFourteenDays
                          ? 'Final 14-day readiness check · Timed exam'
                          : 'Readiness check · Timed exam'}
                      </p>
                      <h3 className="mt-0.5 text-base font-semibold text-slate-900">
                        Practice exam (up to 40 questions)
                      </h3>
                      <p className="mt-1 text-xs text-slate-600">
                        Timed with no hints until you submit · +50 pts on completion
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onNavigate('practice_exam')}
                    className="min-h-[44px] inline-flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-4 text-sm font-semibold text-slate-800 hover:bg-slate-50 transition-colors whitespace-nowrap shrink-0"
                  >
                    Open exam
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* Quick Jump Row: Notes & Tutor */}
          {sets.length > 0 && (
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <button
                type="button"
                aria-label="Short notes — Read and edit summaries"
                onClick={() => onNavigate('notes', sets[0].id)}
                className="text-left rounded-2xl border border-slate-200 bg-white p-5 hover:border-slate-300 transition-colors flex items-start justify-between gap-3"
              >
                <div>
                  <p className="text-xs text-slate-500">Short notes</p>
                  <p className="mt-1 text-base font-semibold text-slate-900">
                    Read &amp; edit summaries
                  </p>
                  <p className="mt-1 text-xs text-slate-600">
                    Jump straight to the source page for any concept.
                  </p>
                </div>
                <BookOpen className="h-5 w-5 shrink-0 text-slate-400" aria-hidden="true" />
              </button>

              <button
                type="button"
                aria-label="AI tutor — Explain a hard topic"
                onClick={() => onNavigate('tutor')}
                className="text-left rounded-2xl border border-slate-200 bg-white p-5 hover:border-slate-300 transition-colors flex items-start justify-between gap-3"
              >
                <div>
                  <p className="text-xs text-slate-500">AI tutor</p>
                  <p className="mt-1 text-base font-semibold text-slate-900">
                    Explain a hard topic
                  </p>
                  <p className="mt-1 text-xs text-slate-600">
                    Step-by-step guidance citing your exact pages.
                  </p>
                </div>
                <MessageSquare className="h-5 w-5 shrink-0 text-slate-400" aria-hidden="true" />
              </button>
            </div>
          )}

          {/* Section 7: One native ad on Today for Free users (never inside quiz/cards/exam/tutor) */}
          {!pro && (
            <NativeSponsorCard
              age={profile.age}
              placement="today"
              onOpenUpgrade={() => onNavigate('upgrade')}
            />
          )}
        </div>

        {/* Right Readiness & Progress Rail (4 cols) */}
        <aside className="lg:col-span-4 space-y-5">
          {/* Readiness Card */}
          <div className="rounded-2xl border border-slate-200 bg-white p-6">
            <div className="flex items-center justify-between">
              <h2 className="text-base font-bold text-slate-900">Exam readiness</h2>
              <button
                type="button"
                onClick={() => onNavigate('plan')}
                className="text-xs font-medium accent-text hover:underline"
              >
                View plan
              </button>
            </div>

            <div className="mt-5 flex items-center gap-5">
              <div className="relative h-24 w-24 shrink-0">
                <svg className="h-24 w-24 -rotate-90" viewBox="0 0 96 96" aria-hidden="true">
                  <circle
                    cx="48"
                    cy="48"
                    r={radius}
                    fill="none"
                    stroke="#E2E8F0"
                    strokeWidth="8"
                  />
                  <circle
                    cx="48"
                    cy="48"
                    r={radius}
                    fill="none"
                    stroke="var(--accent-primary)"
                    strokeWidth="8"
                    strokeLinecap="round"
                    strokeDasharray={circumference}
                    strokeDashoffset={strokeOffset}
                  />
                </svg>
                <div className="absolute inset-0 flex flex-col items-center justify-center">
                  <span className="text-2xl font-bold text-slate-900 font-mono tabular-nums">
                    {readiness.overall}%
                  </span>
                </div>
              </div>

              <div className="flex-1 space-y-2 text-xs">
                <div className="flex justify-between gap-2">
                  <span className="text-slate-600">Cards remembered (50%)</span>
                  <span className="font-semibold text-slate-900 font-mono tabular-nums">
                    {readiness.cardsScore}%
                  </span>
                </div>
                <div className="flex justify-between gap-2">
                  <span className="text-slate-600">Quiz accuracy (30%)</span>
                  <span className="font-semibold text-slate-900 font-mono tabular-nums">
                    {readiness.quizScore}%
                  </span>
                </div>
                <div className="flex justify-between gap-2">
                  <span className="text-slate-600">Topics covered (20%)</span>
                  <span className="font-semibold text-slate-900 font-mono tabular-nums">
                    {readiness.topicsScore}%
                  </span>
                </div>
              </div>
            </div>

            {!readiness.hasResults && (
              <p className="mt-4 text-xs leading-relaxed text-slate-500">
                Complete your first card review or quiz to populate your live readiness score.
              </p>
            )}
          </div>

          {/* Progression & Level Card */}
          <div className="rounded-2xl border border-slate-200 bg-white p-6">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-bold text-slate-900">
                Level {levelInfo.level} progress
              </h2>
              <span className="text-xs font-mono tabular-nums text-slate-500">
                {levelInfo.pointsInLevel} / 500 pts
              </span>
            </div>
            <div className="mt-3 h-2 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className="h-full rounded-full accent-bg transition-all duration-200"
                style={{ width: `${levelInfo.progressPercent}%` }}
              />
            </div>
            <p className="mt-2.5 text-xs text-slate-600">
              Earn {levelInfo.pointsToNextLevel} more points to unlock your next app color and card style.
              Rewards come strictly from real study.
            </p>
            <div className="mt-4 pt-4 border-t border-slate-100 flex items-center justify-between text-xs text-slate-600">
              <span>1 free rest day / week keeps your streak safe</span>
              {!pro && (
                <button
                  type="button"
                  onClick={() => onNavigate('upgrade')}
                  className="inline-flex items-center gap-1 font-semibold accent-text hover:underline whitespace-nowrap"
                >
                  <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
                  Exam Pass
                </button>
              )}
            </div>
          </div>
        </aside>
      </div>

      {/* Record Exam Result Modal */}
      {showExamResultModal && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
          role="dialog"
          aria-modal="true"
          aria-label="Record exam result"
        >
          <form
            onSubmit={handleExamResultSubmit}
            className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 space-y-4"
          >
            <h2 className="text-lg font-bold text-slate-900">Record your exam result</h2>
            <p className="text-xs text-slate-600">
              Compare your real score against your {readiness.overall}% predicted readiness and set up your next exam.
            </p>
            <div>
              <label htmlFor="exam-score-input" className="block text-xs font-medium text-slate-700">
                How did you score? (e.g., 88% or A-)
              </label>
              <input
                id="exam-score-input"
                type="text"
                required
                value={actualScore}
                onChange={(e) => setActualScore(e.target.value)}
                placeholder="e.g., 91%"
                className="mt-1.5 w-full min-h-[44px] rounded-xl border border-slate-300 px-3.5 text-sm text-slate-900"
              />
            </div>
            <div>
              <label htmlFor="next-exam-subject" className="block text-xs font-medium text-slate-700">
                Next exam subject (optional)
              </label>
              <input
                id="next-exam-subject"
                type="text"
                value={nextSubject}
                onChange={(e) => setNextSubject(e.target.value)}
                placeholder="e.g., Organic Chemistry Final"
                className="mt-1.5 w-full min-h-[44px] rounded-xl border border-slate-300 px-3.5 text-sm text-slate-900"
              />
            </div>
            <div>
              <label htmlFor="next-exam-date" className="block text-xs font-medium text-slate-700">
                Next exam date (optional)
              </label>
              <input
                id="next-exam-date"
                type="date"
                value={nextDate}
                onChange={(e) => setNextDate(e.target.value)}
                className="mt-1.5 w-full min-h-[44px] rounded-xl border border-slate-300 px-3.5 text-sm font-mono tabular-nums text-slate-900"
              />
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowExamResultModal(false)}
                className="min-h-[44px] rounded-xl border border-slate-200 px-4 text-sm font-medium text-slate-700"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="min-h-[44px] rounded-xl accent-bg px-4 text-sm font-semibold text-white"
              >
                Save &amp; continue
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
