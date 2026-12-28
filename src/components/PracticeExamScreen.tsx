import { useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  BookOpen,
  CheckCircle2,
  Clock,
  Flag,
  Loader2,
  Pause,
  Play,
  Sparkles,
  XCircle,
} from 'lucide-react';
import type {
  QuizQuestion,
  ScreenId,
  StudySet,
  SubscriptionPlan,
  UsageCounters,
} from '../types/study';
import { getPlanLimits, POINTS_FOR_PRACTICE_EXAM } from '../utils/studyRules';

interface PracticeExamScreenProps {
  subject: string;
  sets: StudySet[];
  plan: SubscriptionPlan;
  usage: UsageCounters;
  onConsumeExamQuota: () => void;
  onCompleteExam: (correctCount: number, totalCount: number) => void;
  onReportQuestion: (setId: string, questionId: string, excerpt: string, sourcePage: number) => void;
  onOpenSource: (set: StudySet, pageNumber: number, quote?: string) => void;
  onNavigate: (screen: ScreenId, setId?: string) => void;
}

type ExamPhase = 'lobby' | 'running' | 'review';

function formatClock(totalSeconds: number): string {
  const mins = Math.floor(totalSeconds / 60);
  const secs = totalSeconds % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

export function PracticeExamScreen({
  subject,
  sets,
  plan,
  usage,
  onConsumeExamQuota,
  onCompleteExam,
  onReportQuestion,
  onOpenSource,
  onNavigate,
}: PracticeExamScreenProps) {
  const availableQuestions = useMemo(
    () => sets.flatMap((s) => s.quizQuestions.filter((q) => !q.reported)),
    [sets]
  );

  const limits = getPlanLimits(plan);
  const limitReached = usage.practiceExamsTaken >= limits.practiceExamsPerMonth;
  const tooLittleMaterial = availableQuestions.length < 5;

  const [phase, setPhase] = useState<ExamPhase>('lobby');
  const [examQuestions, setExamQuestions] = useState<QuizQuestion[]>([]);
  const [answers, setAnswers] = useState<Record<string, number>>({});
  const [currentIndex, setCurrentIndex] = useState(0);
  const [secondsLeft, setSecondsLeft] = useState(30 * 60);
  const [paused, setPaused] = useState(false);
  const [generatingFull, setGeneratingFull] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reportedIds, setReportedIds] = useState<Set<string>>(new Set());

  useEffect(() => {
    if (phase !== 'running' || paused) return;
    const id = window.setInterval(() => {
      setSecondsLeft((prev) => {
        if (prev <= 1) {
          window.clearInterval(id);
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [phase, paused]);

  // Auto-submit when timer reaches 0
  useEffect(() => {
    if (phase === 'running' && secondsLeft === 0 && examQuestions.length > 0) {
      finishExam();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [secondsLeft, phase]);

  const startExamWithQuestions = (list: QuizQuestion[]) => {
    onConsumeExamQuota();
    setExamQuestions(list);
    setAnswers({});
    setCurrentIndex(0);
    setPaused(false);
    // 1 minute per question (40 min for a full 40-question exam)
    setSecondsLeft(Math.max(5, list.length) * 60);
    setPhase('running');
  };

  const handleStartOffline = () => {
    setError(null);
    if (limitReached) {
      onNavigate('upgrade');
      return;
    }
    startExamWithQuestions(availableQuestions.slice(0, 40));
  };

  const handleGenerateFull40 = async () => {
    setError(null);
    if (limitReached) {
      onNavigate('upgrade');
      return;
    }
    setGeneratingFull(true);
    try {
      const allPages = sets.flatMap((s) => s.pages).slice(0, 20);
      const needed = Math.min(40, Math.max(10, 40 - availableQuestions.length));
      const res = await fetch('/api/practice-exams/generate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ subject, pages: allPages, neededCount: needed }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data?.error || 'Could not expand practice exam.');
      }
      const primarySetId = sets[0]?.id ?? 'exam';
      const generated: QuizQuestion[] = (data.questions || []).map(
        (
          q: {
            topic?: string;
            question: string;
            choices: [string, string, string, string];
            correctIndex: number;
            explanation: string;
            sourcePage: number;
            supportingQuote: string;
          },
          i: number
        ) => ({
          id: `exam_gen_${Date.now()}_${i}`,
          setId: primarySetId,
          topic: q.topic || subject,
          question: q.question,
          choices: q.choices,
          correctIndex: q.correctIndex,
          explanation: q.explanation,
          sourcePage: q.sourcePage,
          supportingQuote: q.supportingQuote,
        })
      );
      const combined = [...availableQuestions, ...generated].slice(0, 40);
      startExamWithQuestions(combined);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to generate extra exam questions.');
    } finally {
      setGeneratingFull(false);
    }
  };

  const finishExam = () => {
    const correct = examQuestions.reduce((acc, q) => {
      return acc + (answers[q.id] === q.correctIndex ? 1 : 0);
    }, 0);
    onCompleteExam(correct, examQuestions.length);
    setPhase('review');
  };

  // Section 4 empty state: Too little material
  if (tooLittleMaterial && phase === 'lobby') {
    return (
      <div className="max-w-xl mx-auto rounded-2xl border border-slate-200 bg-white p-8 text-center space-y-4">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-amber-50 text-amber-700">
          <AlertCircle className="h-6 w-6" aria-hidden="true" />
        </div>
        <h1 className="text-xl font-bold text-slate-900">Too little material for a practice exam</h1>
        <p className="text-sm text-slate-600">
          Add at least one study set with 5 or more quiz questions so we can build a timed practice
          exam grounded strictly in your notes.
        </p>
        <button
          type="button"
          onClick={() => onNavigate('new_set')}
          className="min-h-[48px] rounded-xl accent-bg px-5 text-sm font-semibold text-white"
        >
          Add study material
        </button>
      </div>
    );
  }

  // Lobby
  if (phase === 'lobby') {
    return (
      <div className="max-w-2xl mx-auto space-y-6">
        <div>
          <p className="text-xs text-slate-500 font-mono tabular-nums">
            {subject} · Monthly practice exams: {usage.practiceExamsTaken} /{' '}
            {limits.practiceExamsPerMonth}
          </p>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">Practice exam</h1>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 space-y-6">
          <div className="space-y-2">
            <h2 className="text-lg font-bold text-slate-900">Timed readiness simulation</h2>
            <p className="text-sm leading-relaxed text-slate-600">
              Practice under real exam conditions: a countdown timer, no hints or explanations until
              you submit, and a full page-cited review at the end. Completing an exam awards{' '}
              <span className="font-semibold text-slate-900 font-mono tabular-nums">
                +{POINTS_FOR_PRACTICE_EXAM} pts
              </span>
              .
            </p>
          </div>

          <div className="grid grid-cols-3 gap-4 border-y border-slate-100 py-4 text-sm">
            <div>
              <p className="text-xs text-slate-500">Ready offline</p>
              <p className="mt-0.5 text-lg font-bold text-slate-900 font-mono tabular-nums">
                {Math.min(40, availableQuestions.length)} Qs
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">Full target</p>
              <p className="mt-0.5 text-lg font-bold text-slate-900 font-mono tabular-nums">
                Up to 40 Qs
              </p>
            </div>
            <div>
              <p className="text-xs text-slate-500">Hints during exam</p>
              <p className="mt-0.5 text-lg font-bold text-slate-900">None</p>
            </div>
          </div>

          {limitReached && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <span>
                You have used your {limits.practiceExamsPerMonth} free sample practice exam. Upgrade
                to Exam Pass for 20 practice exams per month.
              </span>
              <button
                type="button"
                onClick={() => onNavigate('upgrade')}
                className="min-h-[40px] rounded-lg accent-bg px-4 text-xs font-semibold text-white whitespace-nowrap shrink-0"
              >
                Unlock Exam Pass
              </button>
            </div>
          )}

          {error && (
            <p role="alert" className="text-sm text-red-600">
              {error}
            </p>
          )}

          <div className="flex flex-col sm:flex-row gap-3">
            <button
              type="button"
              onClick={handleStartOffline}
              disabled={generatingFull}
              className="flex-1 min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl accent-bg px-5 text-sm font-semibold text-white whitespace-nowrap"
            >
              <Play className="h-4 w-4" aria-hidden="true" />
              Start exam ({Math.min(40, availableQuestions.length)} questions)
            </button>

            {availableQuestions.length < 40 && (
              <button
                type="button"
                onClick={handleGenerateFull40}
                disabled={generatingFull}
                className="min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl border border-slate-300 bg-white px-5 text-sm font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap"
              >
                {generatingFull ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    Generating 40 Qs…
                  </>
                ) : (
                  <>
                    <Sparkles className="h-4 w-4" aria-hidden="true" />
                    Expand to 40 with AI
                  </>
                )}
              </button>
            )}
          </div>
        </div>
      </div>
    );
  }

  // Running exam — strictly NO hints and ZERO ads
  if (phase === 'running') {
    const q = examQuestions[currentIndex];
    const answeredCount = Object.keys(answers).length;

    return (
      <div className="max-w-3xl mx-auto space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white px-5 py-3.5">
          <div className="flex items-center gap-3 text-sm">
            <Clock className="h-4 w-4 text-slate-500" aria-hidden="true" />
            <span className="font-mono font-bold tabular-nums text-slate-900">
              {formatClock(secondsLeft)}
            </span>
            <span className="text-slate-300" aria-hidden="true">·</span>
            <span className="text-xs text-slate-600 font-mono tabular-nums">
              {answeredCount} / {examQuestions.length} answered
            </span>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setPaused((p) => !p)}
              className="min-h-[40px] inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-3.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              {paused ? (
                <>
                  <Play className="h-3.5 w-3.5" aria-hidden="true" />
                  Resume
                </>
              ) : (
                <>
                  <Pause className="h-3.5 w-3.5" aria-hidden="true" />
                  Pause
                </>
              )}
            </button>
            <button
              type="button"
              onClick={finishExam}
              className="min-h-[40px] rounded-xl accent-bg px-4 text-xs font-semibold text-white"
            >
              Submit exam
            </button>
          </div>
        </div>

        {paused ? (
          <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center space-y-4">
            <h2 className="text-xl font-bold text-slate-900">Exam paused</h2>
            <p className="text-sm text-slate-600">
              Timer is stopped at {formatClock(secondsLeft)}. Resume when you are ready.
            </p>
            <button
              type="button"
              onClick={() => setPaused(false)}
              className="min-h-[48px] rounded-xl accent-bg px-6 text-sm font-semibold text-white"
            >
              Resume exam
            </button>
          </div>
        ) : (
          q && (
            <div className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 space-y-6">
              <div className="flex items-center justify-between text-xs text-slate-500 font-mono tabular-nums">
                <span>
                  Question {currentIndex + 1} of {examQuestions.length}
                </span>
                <span>No hints until submitted</span>
              </div>

              <h2 className="text-lg sm:text-xl font-bold leading-snug text-slate-900">
                {q.question}
              </h2>

              <div className="space-y-3">
                {q.choices.map((choice, idx) => {
                  const selected = answers[q.id] === idx;
                  const letter = ['A', 'B', 'C', 'D'][idx];
                  return (
                    <button
                      key={idx}
                      type="button"
                      onClick={() => setAnswers((prev) => ({ ...prev, [q.id]: idx }))}
                      className={`w-full min-h-[52px] text-left rounded-xl border px-4 py-3.5 text-sm font-medium transition-colors flex items-start gap-3 ${
                        selected
                          ? 'accent-border accent-soft text-slate-900 ring-1 ring-blue-600'
                          : 'border-slate-200 bg-white text-slate-800 hover:bg-slate-50'
                      }`}
                    >
                      <span className="font-mono text-xs font-bold mt-0.5 shrink-0">{letter}.</span>
                      <span className="flex-1 leading-relaxed">{choice}</span>
                    </button>
                  );
                })}
              </div>

              <div className="flex items-center justify-between pt-2 border-t border-slate-100">
                <button
                  type="button"
                  disabled={currentIndex === 0}
                  onClick={() => setCurrentIndex((i) => Math.max(0, i - 1))}
                  className="min-h-[44px] rounded-xl border border-slate-200 px-4 text-sm font-medium text-slate-700 disabled:opacity-40"
                >
                  Previous
                </button>
                {currentIndex + 1 < examQuestions.length ? (
                  <button
                    type="button"
                    onClick={() => setCurrentIndex((i) => i + 1)}
                    className="min-h-[44px] rounded-xl accent-bg px-5 text-sm font-semibold text-white"
                  >
                    Next
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={finishExam}
                    className="min-h-[44px] rounded-xl accent-bg px-5 text-sm font-semibold text-white"
                  >
                    Submit exam
                  </button>
                )}
              </div>
            </div>
          )
        )}

        {/* Question number grid */}
        <div className="rounded-2xl border border-slate-200 bg-white p-4">
          <div className="flex flex-wrap gap-2">
            {examQuestions.map((item, idx) => {
              const isCurrent = idx === currentIndex;
              const isDone = answers[item.id] !== undefined;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setCurrentIndex(idx)}
                  className={`h-9 w-9 rounded-lg text-xs font-mono font-semibold tabular-nums transition-colors ${
                    isCurrent
                      ? 'accent-bg text-white'
                      : isDone
                      ? 'bg-slate-900 text-white'
                      : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
                  }`}
                >
                  {idx + 1}
                </button>
              );
            })}
          </div>
        </div>
      </div>
    );
  }

  // Review phase
  const total = examQuestions.length;
  const correct = examQuestions.filter((q) => answers[q.id] === q.correctIndex).length;
  const pct = total > 0 ? Math.round((correct / total) * 100) : 0;

  return (
    <div className="max-w-3xl mx-auto space-y-6">
      <div className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <p className="text-xs text-slate-500">Practice exam review</p>
          <h1 className="mt-1 text-2xl font-bold text-slate-900 font-mono tabular-nums">
            {pct}% ({correct} / {total})
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            +{POINTS_FOR_PRACTICE_EXAM} points awarded · Review every answer and source page below.
          </p>
        </div>
        <button
          type="button"
          onClick={() => onNavigate('today')}
          className="min-h-[44px] rounded-xl accent-bg px-5 text-sm font-semibold text-white whitespace-nowrap shrink-0"
        >
          Back to Today
        </button>
      </div>

      <div className="space-y-4">
        {examQuestions.map((q, idx) => {
          const picked = answers[q.id];
          const right = picked === q.correctIndex;
          const setForQuestion = sets.find((s) => s.id === q.setId) ?? sets[0];
          const wasReported = reportedIds.has(q.id);

          return (
            <article key={q.id} className="rounded-2xl border border-slate-200 bg-white p-5 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                <span className="inline-flex items-center gap-1.5 font-semibold">
                  {right ? (
                    <>
                      <CheckCircle2 className="h-4 w-4 text-emerald-600" aria-hidden="true" />
                      <span className="text-emerald-800">Q{idx + 1} · Correct</span>
                    </>
                  ) : (
                    <>
                      <XCircle className="h-4 w-4 text-red-600" aria-hidden="true" />
                      <span className="text-red-800">Q{idx + 1} · Incorrect</span>
                    </>
                  )}
                </span>

                <div className="flex items-center gap-3">
                  {setForQuestion && (
                    <button
                      type="button"
                      onClick={() => onOpenSource(setForQuestion, q.sourcePage, q.supportingQuote)}
                      className="inline-flex items-center gap-1 font-mono tabular-nums accent-text hover:underline"
                    >
                      <BookOpen className="h-3.5 w-3.5" aria-hidden="true" />
                      Page {q.sourcePage}
                    </button>
                  )}
                  <button
                    type="button"
                    disabled={wasReported}
                    onClick={() => {
                      onReportQuestion(q.setId, q.id, q.question, q.sourcePage);
                      setReportedIds((prev) => new Set(prev).add(q.id));
                    }}
                    className="inline-flex items-center gap-1 text-slate-500 hover:text-red-700 disabled:opacity-50"
                  >
                    <Flag className="h-3.5 w-3.5" aria-hidden="true" />
                    {wasReported ? 'Reported' : 'Report'}
                  </button>
                </div>
              </div>

              <p className="text-sm font-semibold text-slate-900">{q.question}</p>
              <div className="text-xs space-y-1 text-slate-700">
                <p>
                  Your answer:{' '}
                  <span className={right ? 'font-semibold text-emerald-800' : 'font-semibold text-red-700'}>
                    {picked !== undefined ? q.choices[picked] : 'Not answered'}
                  </span>
                </p>
                {!right && (
                  <p>
                    Correct answer:{' '}
                    <span className="font-semibold text-emerald-800">
                      {q.choices[q.correctIndex]}
                    </span>
                  </p>
                )}
              </div>
              <p className="text-xs leading-relaxed text-slate-600 bg-slate-50 rounded-xl p-3">
                {q.explanation}
              </p>
            </article>
          );
        })}
      </div>
    </div>
  );
}
