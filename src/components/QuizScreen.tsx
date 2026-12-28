import { useMemo, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  BookOpen,
  CheckCircle2,
  Flag,
  MessageSquare,
  XCircle,
} from 'lucide-react';
import type {
  QuizQuestion,
  ScreenId,
  StudySet,
  SubscriptionPlan,
} from '../types/study';
import { isProPlan, POINTS_PER_CORRECT_QUIZ } from '../utils/studyRules';
import { NativeSponsorCard } from './NativeSponsorCard';

interface QuizScreenProps {
  sets: StudySet[];
  selectedSetId: string | null;
  plan: SubscriptionPlan;
  age: number | null;
  showFirstQuizUpgradePrompt: boolean;
  onDismissFirstQuizPrompt: () => void;
  onReportQuestion: (setId: string, questionId: string, excerpt: string, sourcePage: number) => void;
  onCompleteQuiz: (setId: string, topic: string, correctCount: number, totalCount: number) => void;
  onAskTutorAboutQuestion: (promptText: string) => void;
  onOpenSource: (set: StudySet, pageNumber: number, quote?: string) => void;
  onNavigate: (screen: ScreenId, setId?: string) => void;
}

export function QuizScreen({
  sets,
  selectedSetId,
  plan,
  age,
  showFirstQuizUpgradePrompt,
  onDismissFirstQuizPrompt,
  onReportQuestion,
  onCompleteQuiz,
  onAskTutorAboutQuestion,
  onOpenSource,
  onNavigate,
}: QuizScreenProps) {
  const activeSet = useMemo(
    () => sets.find((s) => s.id === selectedSetId) ?? sets[0] ?? null,
    [sets, selectedSetId]
  );

  // Quiz has up to 10 non-reported questions (Section 5)
  const initialQuestions = useMemo(
    () => (activeSet ? activeSet.quizQuestions.filter((q) => !q.reported).slice(0, 10) : []),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [activeSet?.id]
  );

  const [questions, setQuestions] = useState<QuizQuestion[]>(initialQuestions);
  const [currentIndex, setCurrentIndex] = useState(0);
  const [selectedChoice, setSelectedChoice] = useState<number | null>(null);
  const [correctCount, setCorrectCount] = useState(0);
  const [answeredCount, setAnsweredCount] = useState(0);
  const [finished, setFinished] = useState(false);
  const [reportNotice, setReportNotice] = useState<string | null>(null);

  if (!activeSet || questions.length === 0) {
    return (
      <div className="max-w-xl mx-auto rounded-2xl border border-slate-200 bg-white p-8 text-center space-y-4">
        <h1 className="text-xl font-bold text-slate-900">No quiz questions available</h1>
        <p className="text-sm text-slate-600">
          Add study material or create a study set with quiz questions enabled to practice here.
        </p>
        <button
          type="button"
          onClick={() => onNavigate('new_set')}
          className="min-h-[48px] rounded-xl accent-bg px-5 text-sm font-semibold text-white"
        >
          Create study set
        </button>
      </div>
    );
  }

  const currentQuestion = questions[currentIndex] ?? null;

  const handleSelectChoice = (choiceIdx: number) => {
    if (selectedChoice !== null || !currentQuestion) return;
    setSelectedChoice(choiceIdx);
    setAnsweredCount((c) => c + 1);
    if (choiceIdx === currentQuestion.correctIndex) {
      setCorrectCount((c) => c + 1);
    }
  };

  const handleNext = () => {
    setReportNotice(null);
    if (currentIndex + 1 >= questions.length) {
      setFinished(true);
      onCompleteQuiz(activeSet.id, activeSet.title, correctCount, Math.max(1, answeredCount));
    } else {
      setCurrentIndex((i) => i + 1);
      setSelectedChoice(null);
    }
  };

  const handleReport = () => {
    if (!currentQuestion) return;
    onReportQuestion(
      activeSet.id,
      currentQuestion.id,
      currentQuestion.question,
      currentQuestion.sourcePage
    );

    // Section 5: "A reported question leaves the student's practice at once."
    const remaining = questions.filter((q) => q.id !== currentQuestion.id);
    setQuestions(remaining);
    setSelectedChoice(null);
    setReportNotice('Question reported and removed from your practice.');

    if (remaining.length === 0 || currentIndex >= remaining.length) {
      if (answeredCount > 0) {
        setFinished(true);
        onCompleteQuiz(activeSet.id, activeSet.title, correctCount, answeredCount);
      } else {
        setCurrentIndex(0);
      }
    }
  };

  if (finished) {
    const pro = isProPlan(plan);
    const total = Math.max(1, answeredCount);
    const accuracy = Math.round((correctCount / total) * 100);
    const earnedPoints = correctCount * POINTS_PER_CORRECT_QUIZ;

    return (
      <div className="max-w-xl mx-auto space-y-5">
        <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center space-y-5">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-emerald-50 text-emerald-700">
            <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
          </div>
          <div>
            <p className="text-xs text-slate-500">{activeSet.title}</p>
            <h1 className="mt-1 text-2xl font-bold text-slate-900">Quiz complete</h1>
            <p className="mt-1 text-sm text-slate-600">
              Your readiness score and weak-topic tracker are now up to date.
            </p>
          </div>

          <div className="grid grid-cols-3 gap-3 border-y border-slate-100 py-4 text-center">
            <div>
              <p className="text-2xl font-bold text-slate-900 font-mono tabular-nums">
                {correctCount}/{total}
              </p>
              <p className="text-xs text-slate-500">Correct</p>
            </div>
            <div>
              <p className="text-2xl font-bold text-emerald-700 font-mono tabular-nums">
                {accuracy}%
              </p>
              <p className="text-xs text-slate-500">Accuracy</p>
            </div>
            <div>
              <p className="text-2xl font-bold accent-text font-mono tabular-nums">
                +{earnedPoints}
              </p>
              <p className="text-xs text-slate-500">Points earned</p>
            </div>
          </div>

          {/* Section 7: After the first finished quiz, show Exam Pass offer */}
          {!pro && showFirstQuizUpgradePrompt && (
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-left space-y-2.5">
              <p className="text-sm font-semibold text-slate-900">
                Your notes work — ready for exam week?
              </p>
              <p className="text-xs leading-relaxed text-slate-600">
                Exam Pass is $19.99 once for 3 months (no renewal). Get 20 study sets/month, 200
                tutor replies, timed 40-question practice exams, and ad-free sessions.
              </p>
              <div className="flex flex-wrap gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => {
                    onDismissFirstQuizPrompt();
                    onNavigate('upgrade');
                  }}
                  className="min-h-[40px] rounded-lg accent-bg px-4 text-xs font-semibold text-white"
                >
                  View Exam Pass
                </button>
                <button
                  type="button"
                  onClick={onDismissFirstQuizPrompt}
                  className="min-h-[40px] rounded-lg px-3 text-xs font-medium text-slate-600 hover:bg-slate-200/70"
                >
                  Keep studying free
                </button>
              </div>
            </div>
          )}

          <div className="flex flex-col sm:flex-row justify-center gap-3">
            <button
              type="button"
              onClick={() => onNavigate('today')}
              className="min-h-[48px] rounded-xl accent-bg px-5 text-sm font-semibold text-white"
            >
              Back to Today
            </button>
            <button
              type="button"
              onClick={() => {
                setCurrentIndex(0);
                setSelectedChoice(null);
                setCorrectCount(0);
                setAnsweredCount(0);
                setFinished(false);
              }}
              className="min-h-[48px] rounded-xl border border-slate-300 bg-white px-5 text-sm font-semibold text-slate-800 hover:bg-slate-50"
            >
              Retake quiz
            </button>
          </div>
        </div>

        {!pro && (
          <NativeSponsorCard
            age={age}
            placement="post_session"
            onOpenUpgrade={() => onNavigate('upgrade')}
          />
        )}
      </div>
    );
  }

  // Active quiz — ZERO ads inside quiz (Section 7)
  const progressPct = Math.round((currentIndex / questions.length) * 100);
  const isAnswered = selectedChoice !== null;
  const isCorrect = currentQuestion && selectedChoice === currentQuestion.correctIndex;

  return (
    <div className="max-w-2xl mx-auto space-y-5">
      <div className="flex items-center justify-between gap-4">
        <button
          type="button"
          onClick={() => onNavigate('today')}
          className="min-h-[44px] inline-flex items-center gap-2 text-sm font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Today
        </button>
        <span className="text-xs text-slate-500 font-mono tabular-nums">
          Question {currentIndex + 1} of {questions.length} · Works offline
        </span>
      </div>

      <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-200">
        <div
          className="h-full rounded-full accent-bg transition-all duration-200"
          style={{ width: `${progressPct}%` }}
        />
      </div>

      {reportNotice && (
        <div
          role="status"
          className="rounded-xl border border-slate-200 bg-white px-4 py-3 text-xs font-medium text-slate-700"
        >
          {reportNotice}
        </div>
      )}

      {currentQuestion && (
        <div className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500">
            <span>{currentQuestion.topic}</span>
            <button
              type="button"
              onClick={handleReport}
              className="inline-flex items-center gap-1.5 text-slate-500 hover:text-red-700 transition-colors min-h-[36px]"
            >
              <Flag className="h-3.5 w-3.5" aria-hidden="true" />
              Report mistake
            </button>
          </div>

          <h1 className="text-lg sm:text-xl font-bold leading-snug text-slate-900">
            {currentQuestion.question}
          </h1>

          <div className="space-y-3" role="radiogroup" aria-label="Answer choices">
            {currentQuestion.choices.map((choice, idx) => {
              const letter = ['A', 'B', 'C', 'D'][idx];
              let styleClass =
                'border-slate-200 bg-white text-slate-800 hover:border-slate-300 hover:bg-slate-50';
              if (isAnswered) {
                if (idx === currentQuestion.correctIndex) {
                  styleClass = 'border-emerald-500 bg-emerald-50 text-emerald-950';
                } else if (idx === selectedChoice) {
                  styleClass = 'border-red-400 bg-red-50 text-red-950';
                } else {
                  styleClass = 'border-slate-200 bg-white text-slate-400';
                }
              }

              return (
                <button
                  key={idx}
                  type="button"
                  disabled={isAnswered}
                  onClick={() => handleSelectChoice(idx)}
                  className={`w-full min-h-[52px] text-left rounded-xl border px-4 py-3.5 text-sm font-medium transition-colors flex items-start gap-3 ${styleClass}`}
                >
                  <span className="font-mono text-xs font-bold mt-0.5 shrink-0">{letter}.</span>
                  <span className="flex-1 leading-relaxed">{choice}</span>
                </button>
              );
            })}
          </div>

          {isAnswered && (
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-5 space-y-3">
              <div className="flex items-center gap-2 text-sm font-bold">
                {isCorrect ? (
                  <>
                    <CheckCircle2 className="h-4 w-4 text-emerald-600" aria-hidden="true" />
                    <span className="text-emerald-800">Correct (+2 pts)</span>
                  </>
                ) : (
                  <>
                    <XCircle className="h-4 w-4 text-red-600" aria-hidden="true" />
                    <span className="text-red-800">Not quite — see why</span>
                  </>
                )}
              </div>
              <p className="text-sm leading-relaxed text-slate-700">
                {currentQuestion.explanation}
              </p>

              <div className="flex flex-wrap items-center gap-4 pt-1 text-xs font-medium">
                <button
                  type="button"
                  onClick={() =>
                    onOpenSource(
                      activeSet,
                      currentQuestion.sourcePage,
                      currentQuestion.supportingQuote
                    )
                  }
                  className="inline-flex items-center gap-1.5 accent-text hover:underline min-h-[36px]"
                >
                  <BookOpen className="h-3.5 w-3.5" aria-hidden="true" />
                  Jump to source (Page {currentQuestion.sourcePage})
                </button>
                <button
                  type="button"
                  onClick={() =>
                    onAskTutorAboutQuestion(
                      `Can you explain why "${currentQuestion.choices[currentQuestion.correctIndex]}" is the right answer to: "${currentQuestion.question}" (Page ${currentQuestion.sourcePage})?`
                    )
                  }
                  className="inline-flex items-center gap-1.5 text-slate-700 hover:text-slate-900 hover:underline min-h-[36px]"
                >
                  <MessageSquare className="h-3.5 w-3.5" aria-hidden="true" />
                  Explain with tutor
                </button>
              </div>
            </div>
          )}

          {isAnswered && (
            <div className="flex justify-end">
              <button
                type="button"
                onClick={handleNext}
                className="min-h-[48px] inline-flex items-center gap-2 rounded-xl accent-bg px-6 text-sm font-semibold text-white"
              >
                {currentIndex + 1 >= questions.length ? 'Finish quiz' : 'Next question'}
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
