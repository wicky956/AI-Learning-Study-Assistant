import { useState } from 'react';
import {
  Award,
  Calendar,
  CheckCircle2,
  ClipboardCheck,
  Clock,
  Flame,
  TrendingUp,
} from 'lucide-react';
import type {
  BadgeStatus,
  ExamResultRecord,
  QuizAttempt,
  ReadinessBreakdown,
  ScreenId,
  StudySet,
  UserProfile,
  Workspace,
} from '../types/study';
import {
  buildRevisionSchedule,
  calculateLevel,
  daysUntilDate,
  getTopicWeaknessScores,
  toDateKey,
} from '../utils/studyRules';

interface PlanScreenProps {
  profile: UserProfile;
  workspace: Workspace;
  sets: StudySet[];
  attempts: QuizAttempt[];
  examResults: ExamResultRecord[];
  readiness: ReadinessBreakdown;
  badges: BadgeStatus[];
  onUpdateWorkspaceGoal: (examDate: string | null, dailyMinutes: number) => void;
  onApproveExtraMissedMinutes: (approved: boolean) => void;
  onNavigate: (screen: ScreenId, setId?: string) => void;
}

export function PlanScreen({
  profile,
  workspace,
  sets,
  attempts,
  examResults,
  readiness,
  badges,
  onUpdateWorkspaceGoal,
  onApproveExtraMissedMinutes,
  onNavigate,
}: PlanScreenProps) {
  const [editingGoal, setEditingGoal] = useState(false);
  const [draftNoExam, setDraftNoExam] = useState(workspace.examDate === null);
  const [draftDate, setDraftDate] = useState(
    workspace.examDate ?? toDateKey(new Date(Date.now() + 21 * 86400000))
  );
  const [draftMinutes, setDraftMinutes] = useState(workspace.dailyMinutes);
  const [simulatedMissedDay, setSimulatedMissedDay] = useState(false);

  const daysLeft = daysUntilDate(workspace.examDate);
  const levelInfo = calculateLevel(profile.points);
  const topics = sets.map((s) => s.title);

  const schedule = buildRevisionSchedule({
    topics,
    examDate: workspace.examDate,
    dailyMinutes: workspace.dailyMinutes,
    missedTopicsCount: simulatedMissedDay ? 1 : 0,
    allowExceedDailyLimit: profile.missedDayExtraMinutesApproved,
  });

  const topicScores = getTopicWeaknessScores(sets, attempts);

  const handleSaveGoal = (e: React.FormEvent) => {
    e.preventDefault();
    onUpdateWorkspaceGoal(draftNoExam ? null : draftDate || null, draftMinutes);
    setEditingGoal(false);
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <p className="text-xs text-slate-500 font-mono tabular-nums">
            {workspace.subject} ·{' '}
            {daysLeft === null
              ? 'No fixed exam date'
              : daysLeft > 0
              ? `${daysLeft} days remaining`
              : 'Exam day reached'}{' '}
            · {workspace.dailyMinutes} min/day limit
          </p>
          <h1 className="mt-1 text-2xl sm:text-3xl font-bold tracking-tight text-slate-900">
            Study plan &amp; progress
          </h1>
        </div>
        <button
          type="button"
          onClick={() => setEditingGoal((v) => !v)}
          className="min-h-[44px] inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 text-sm font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap self-start sm:self-auto"
        >
          <Calendar className="h-4 w-4" aria-hidden="true" />
          {editingGoal ? 'Close editor' : 'Change dates & minutes'}
        </button>
      </div>

      {/* Inline Goal Editor */}
      {editingGoal && (
        <form
          onSubmit={handleSaveGoal}
          className="rounded-2xl border border-slate-200 bg-white p-6 grid grid-cols-1 sm:grid-cols-3 gap-4 items-end"
        >
          <div>
            <label htmlFor="plan-exam-date" className="block text-xs font-medium text-slate-700">
              Exam date
            </label>
            <input
              id="plan-exam-date"
              type="date"
              disabled={draftNoExam}
              value={draftDate}
              onChange={(e) => setDraftDate(e.target.value)}
              className="mt-1.5 w-full min-h-[44px] rounded-xl border border-slate-300 px-3 text-sm font-mono tabular-nums disabled:opacity-50"
            />
            <label className="mt-2 inline-flex items-center gap-2 text-xs text-slate-600 cursor-pointer">
              <input
                type="checkbox"
                checked={draftNoExam}
                onChange={(e) => setDraftNoExam(e.target.checked)}
                className="h-4 w-4 rounded"
              />
              Study without a date
            </label>
          </div>
          <div>
            <label htmlFor="plan-minutes" className="block text-xs font-medium text-slate-700">
              Daily limit (minutes)
            </label>
            <select
              id="plan-minutes"
              value={draftMinutes}
              onChange={(e) => setDraftMinutes(Number(e.target.value))}
              className="mt-1.5 w-full min-h-[44px] rounded-xl border border-slate-300 bg-white px-3 text-sm font-mono tabular-nums"
            >
              {[10, 15, 20, 25, 30, 45].map((m) => (
                <option key={m} value={m}>
                  {m} minutes / day
                </option>
              ))}
            </select>
          </div>
          <button
            type="submit"
            className="min-h-[44px] rounded-xl accent-bg px-5 text-sm font-semibold text-white"
          >
            Update schedule
          </button>
        </form>
      )}

      {/* Readiness + Schedule Split */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Left: Revision Schedule & Topic Progress (8 cols) */}
        <div className="lg:col-span-8 space-y-6">
          {/* Revision Schedule */}
          <section className="rounded-2xl border border-slate-200 bg-white overflow-hidden">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-6 py-4">
              <div>
                <h2 className="text-base font-bold text-slate-900">Revision calendar</h2>
                <p className="text-xs text-slate-500">
                  Topics spread evenly · Final 20% of days reserved for review
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSimulatedMissedDay((v) => !v)}
                className="min-h-[36px] rounded-lg border border-slate-200 px-3 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                {simulatedMissedDay ? 'Clear missed-day repair' : 'Preview missed-day repair'}
              </button>
            </div>

            {schedule.needsDailyLimitApproval && (
              <div className="border-b border-amber-200 bg-amber-50 px-6 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <p className="text-xs leading-relaxed text-amber-950">
                  A missed day is being spread across upcoming sessions. Your{' '}
                  <strong className="font-mono">{workspace.dailyMinutes} min</strong> daily limit is
                  kept untouched unless you allow +5 min/day to catch up faster.
                </p>
                <button
                  type="button"
                  onClick={() => onApproveExtraMissedMinutes(true)}
                  className="min-h-[38px] rounded-lg bg-amber-800 px-3.5 text-xs font-semibold text-white whitespace-nowrap shrink-0"
                >
                  Allow +5 min/day
                </button>
              </div>
            )}

            <div className="border-b border-slate-100 bg-slate-50/70 px-6 py-2.5 flex flex-wrap items-center gap-3 text-xs text-slate-600 font-mono tabular-nums">
              <span>
                Learn phase: <strong className="text-slate-900">{schedule.reviewStartDayIndex} days</strong>
              </span>
              <span aria-hidden="true">·</span>
              <span>
                Review window (last 20%):{' '}
                <strong className="accent-text">
                  {Math.max(0, schedule.totalDays - schedule.reviewStartDayIndex)} days
                </strong>
              </span>
            </div>

            <div className="divide-y divide-slate-100 max-h-[380px] overflow-y-auto">
              {schedule.days.slice(0, 30).map((day) => {
                const phaseLabel =
                  day.phase === 'exam'
                    ? 'Exam day'
                    : day.phase === 'review'
                    ? 'Review window (last 20%)'
                    : day.repairedFromMissed
                    ? 'Topic + missed-day catch-up'
                    : 'New topic';
                const phaseColor =
                  day.phase === 'exam'
                    ? 'text-emerald-700'
                    : day.phase === 'review'
                    ? 'accent-text'
                    : 'text-slate-500';

                return (
                  <div
                    key={day.date}
                    className="px-6 py-3.5 flex flex-wrap items-center justify-between gap-2 text-sm"
                  >
                    <div>
                      <p className="text-xs font-mono tabular-nums text-slate-500">
                        {day.date} · <span className={`font-sans font-medium ${phaseColor}`}>{phaseLabel}</span>
                      </p>
                      <p className="mt-0.5 font-medium text-slate-900">{day.topics.join(', ')}</p>
                    </div>
                    <span className="inline-flex items-center gap-1 text-xs font-mono tabular-nums text-slate-600">
                      <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                      {day.estimatedMinutes} min
                    </span>
                  </div>
                );
              })}
            </div>
          </section>

          {/* Progress by Topic & Weak Topics */}
          <section className="rounded-2xl border border-slate-200 bg-white overflow-hidden">
            <div className="border-b border-slate-100 px-6 py-4">
              <h2 className="text-base font-bold text-slate-900">Progress by topic</h2>
              <p className="text-xs text-slate-500">
                Weak topics (under 70% quiz accuracy or under 50% remembered cards) appear first for drills.
              </p>
            </div>
            {topicScores.length === 0 ? (
              <div className="p-6 text-sm text-slate-600">
                Add a study set to track topic mastery and weak areas here.
              </div>
            ) : (
              <div className="divide-y divide-slate-100">
                {topicScores.map((topic) => (
                  <div
                    key={topic.setId}
                    className="px-6 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                  >
                    <div>
                      <div className="flex items-center gap-2">
                        <p className="text-sm font-semibold text-slate-900">{topic.title}</p>
                        {topic.isWeak && (
                          <span className="text-xs font-semibold text-amber-700">Needs review</span>
                        )}
                      </div>
                      <p className="mt-1 text-xs text-slate-500 font-mono tabular-nums">
                        Cards remembered: {topic.rememberedPct}% · Quiz accuracy:{' '}
                        {topic.accuracy !== null ? `${topic.accuracy}%` : 'No quiz yet'}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => onNavigate('quiz', topic.setId)}
                      className="min-h-[40px] inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-3.5 text-xs font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap self-start sm:self-auto"
                    >
                      <ClipboardCheck className="h-3.5 w-3.5" aria-hidden="true" />
                      Drill topic
                    </button>
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>

        {/* Right: Readiness Explanation + Badges + Exam History (4 cols) */}
        <aside className="lg:col-span-4 space-y-6">
          {/* Readiness Breakdown or Empty State Explanation (Section 4) */}
          <div className="rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-base font-bold text-slate-900">Readiness score</h2>
              <span className="text-xl font-bold accent-text font-mono tabular-nums">
                {readiness.overall}%
              </span>
            </div>

            {!readiness.hasResults ? (
              <div className="rounded-xl bg-slate-50 border border-slate-200 p-4 text-xs leading-relaxed text-slate-600 space-y-1.5">
                <p className="font-semibold text-slate-900">How readiness is calculated</p>
                <p>
                  No study results yet. Once you review cards and take quizzes, your 0–100% score
                  updates using 50% remembered cards, 30% quiz results, and 20% topics covered.
                </p>
              </div>
            ) : (
              <div className="space-y-3 text-xs">
                <div>
                  <div className="flex justify-between mb-1">
                    <span className="text-slate-600">Remembered cards (50%)</span>
                    <span className="font-mono font-semibold tabular-nums text-slate-900">
                      {readiness.rememberedCards}/{readiness.totalCards} ({readiness.cardsScore}%)
                    </span>
                  </div>
                  <div className="h-1.5 rounded-full bg-slate-100 overflow-hidden">
                    <div className="h-full accent-bg" style={{ width: `${readiness.cardsScore}%` }} />
                  </div>
                </div>
                <div>
                  <div className="flex justify-between mb-1">
                    <span className="text-slate-600">Quiz accuracy (30%)</span>
                    <span className="font-mono font-semibold tabular-nums text-slate-900">
                      {readiness.quizScore}%
                    </span>
                  </div>
                  <div className="h-1.5 rounded-full bg-slate-100 overflow-hidden">
                    <div className="h-full bg-emerald-600" style={{ width: `${readiness.quizScore}%` }} />
                  </div>
                </div>
                <div>
                  <div className="flex justify-between mb-1">
                    <span className="text-slate-600">Topics covered (20%)</span>
                    <span className="font-mono font-semibold tabular-nums text-slate-900">
                      {readiness.topicsCovered}/{readiness.totalTopics} ({readiness.topicsScore}%)
                    </span>
                  </div>
                  <div className="h-1.5 rounded-full bg-slate-100 overflow-hidden">
                    <div className="h-full bg-slate-800" style={{ width: `${readiness.topicsScore}%` }} />
                  </div>
                </div>
              </div>
            )}

            <div className="pt-3 border-t border-slate-100 flex items-center justify-between text-xs text-slate-600 font-mono tabular-nums">
              <span className="inline-flex items-center gap-1.5">
                <Flame className="h-3.5 w-3.5 text-amber-600" aria-hidden="true" />
                {profile.streakDays}d streak
              </span>
              <span className="inline-flex items-center gap-1.5">
                <TrendingUp className="h-3.5 w-3.5 accent-text" aria-hidden="true" />
                Lv {levelInfo.level} · {profile.points} pts
              </span>
            </div>
          </div>

          {/* Badges (Section 6: Earned only, never bought) */}
          <div className="rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
            <div>
              <h2 className="text-base font-bold text-slate-900">Learning badges</h2>
              <p className="text-xs text-slate-500">
                Rewards mark real learning and can never be bought.
              </p>
            </div>
            <div className="space-y-3">
              {badges.map((badge) => (
                <div
                  key={badge.id}
                  className={`flex items-start gap-3 rounded-xl border p-3.5 ${
                    badge.earned
                      ? 'border-emerald-200 bg-emerald-50/50'
                      : 'border-slate-200 bg-slate-50/50 opacity-75'
                  }`}
                >
                  <div
                    className={`mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-lg ${
                      badge.earned ? 'bg-emerald-100 text-emerald-800' : 'bg-slate-200 text-slate-500'
                    }`}
                  >
                    {badge.earned ? (
                      <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                    ) : (
                      <Award className="h-4 w-4" aria-hidden="true" />
                    )}
                  </div>
                  <div>
                    <p className="text-xs font-semibold text-slate-900">
                      {badge.title}{' '}
                      <span className="font-normal text-slate-500">
                        · {badge.earned ? 'Earned' : 'Locked'}
                      </span>
                    </p>
                    <p className="mt-0.5 text-xs text-slate-600">{badge.description}</p>
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* Past Recorded Exam Results */}
          {examResults.length > 0 && (
            <div className="rounded-2xl border border-slate-200 bg-white p-6 space-y-3">
              <h2 className="text-sm font-bold text-slate-900">Recorded exam results</h2>
              <div className="space-y-2 text-xs">
                {examResults.map((res) => (
                  <div
                    key={res.id}
                    className="flex items-center justify-between border-b border-slate-100 pb-2 last:border-0 last:pb-0"
                  >
                    <div>
                      <p className="font-semibold text-slate-900">{res.subject}</p>
                      <p className="text-slate-500 font-mono tabular-nums">
                        Predicted {res.predictedReadiness}%
                      </p>
                    </div>
                    <span className="font-mono font-bold text-emerald-700">{res.actualScore}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </aside>
      </div>
    </div>
  );
}
