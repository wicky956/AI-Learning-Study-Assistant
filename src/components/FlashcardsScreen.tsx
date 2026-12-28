import { useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  BookOpen,
  CheckCircle2,
  ClipboardCheck,
  RotateCcw,
} from 'lucide-react';
import type {
  CardStyleId,
  Flashcard,
  Rating,
  ScreenId,
  StudySet,
  SubscriptionPlan,
} from '../types/study';
import { getDueCards, MAX_SESSION_CARDS, previewIntervals } from '../utils/fsrs';
import { isProPlan } from '../utils/studyRules';
import { NativeSponsorCard } from './NativeSponsorCard';

interface FlashcardsScreenProps {
  sets: StudySet[];
  filterSetId: string | null;
  cardStyle: CardStyleId;
  plan: SubscriptionPlan;
  age: number | null;
  onRateCard: (setId: string, cardId: string, rating: Rating) => void;
  onOpenSource: (set: StudySet, pageNumber: number, quote?: string) => void;
  onNavigate: (screen: ScreenId, setId?: string) => void;
}

export function FlashcardsScreen({
  sets,
  filterSetId,
  cardStyle,
  plan,
  age,
  onRateCard,
  onOpenSource,
  onNavigate,
}: FlashcardsScreenProps) {
  const scopedSets = useMemo(
    () => (filterSetId ? sets.filter((s) => s.id === filterSetId) : sets),
    [sets, filterSetId]
  );

  const allScopedCards = useMemo(
    () => scopedSets.flatMap((s) => s.flashcards),
    [scopedSets]
  );

  // Snapshot initial session queue (capped at 40 cards per Section 5)
  const [practiceAllMode, setPracticeAllMode] = useState(false);
  const initialQueue = useMemo(() => {
    const due = getDueCards(allScopedCards, new Date(), MAX_SESSION_CARDS);
    if (due.sessionCards.length > 0) {
      return { queue: due.sessionCards, overflow: due.cappedOverflow };
    }
    if (practiceAllMode) {
      return { queue: allScopedCards.slice(0, MAX_SESSION_CARDS), overflow: 0 };
    }
    return { queue: [], overflow: 0 };
    // Intentionally build queue when scope or practiceAllMode changes
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [filterSetId, practiceAllMode, sets.length]);

  const [queue, setQueue] = useState<Flashcard[]>(initialQueue.queue);
  const [currentIndex, setCurrentIndex] = useState(0);
  const [flipped, setFlipped] = useState(false);
  const [reviewedCount, setReviewedCount] = useState(0);
  const [rememberedCount, setRememberedCount] = useState(0);
  const [finished, setFinished] = useState(false);

  useEffect(() => {
    setQueue(initialQueue.queue);
    setCurrentIndex(0);
    setFlipped(false);
    setReviewedCount(0);
    setRememberedCount(0);
    setFinished(false);
  }, [initialQueue.queue]);

  const currentCard = queue[currentIndex] ?? null;
  const currentSet = currentCard
    ? sets.find((s) => s.id === currentCard.setId) ?? null
    : null;

  // Keyboard shortcut: Space to flip
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.code === 'Space' && currentCard && !finished) {
        if ((e.target as HTMLElement)?.tagName === 'INPUT' || (e.target as HTMLElement)?.tagName === 'TEXTAREA') {
          return;
        }
        e.preventDefault();
        setFlipped((v) => !v);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [currentCard, finished]);

  const handleRate = (rating: Rating) => {
    if (!currentCard) return;
    onRateCard(currentCard.setId, currentCard.id, rating);
    setReviewedCount((c) => c + 1);
    if (rating === 'good' || rating === 'easy') {
      setRememberedCount((c) => c + 1);
    }

    if (currentIndex + 1 >= queue.length) {
      setFinished(true);
    } else {
      setCurrentIndex((i) => i + 1);
      setFlipped(false);
    }
  };

  const cardSurfaceClasses =
    cardStyle === 'lined'
      ? 'bg-[repeating-linear-gradient(to_bottom,#ffffff,#ffffff_31px,#f1f5f9_32px)] border-slate-300'
      : cardStyle === 'editorial'
      ? 'bg-slate-900 text-white border-slate-800'
      : 'bg-white border-slate-200';

  const isDarkCard = cardStyle === 'editorial';

  // Empty state: nothing due (Section 4: "Nothing due: offer a quick quiz")
  if (!finished && queue.length === 0) {
    return (
      <div className="max-w-xl mx-auto rounded-2xl border border-slate-200 bg-white p-8 text-center space-y-4">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-emerald-50 text-emerald-700">
          <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
        </div>
        <h1 className="text-xl font-bold text-slate-900">Nothing due right now</h1>
        <p className="text-sm text-slate-600">
          All scheduled flashcards are fresh in memory. Take a quick 10-question quiz to boost your
          readiness score, or review cards early.
        </p>
        <div className="pt-2 flex flex-col sm:flex-row justify-center gap-3">
          {sets.length > 0 && (
            <button
              type="button"
              onClick={() => onNavigate('quiz', filterSetId ?? sets[0].id)}
              className="min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl accent-bg px-5 text-sm font-semibold text-white whitespace-nowrap"
            >
              <ClipboardCheck className="h-4 w-4" aria-hidden="true" />
              Take a quick quiz
            </button>
          )}
          {allScopedCards.length > 0 && (
            <button
              type="button"
              onClick={() => setPracticeAllMode(true)}
              className="min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl border border-slate-300 bg-white px-5 text-sm font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap"
            >
              <RotateCcw className="h-4 w-4" aria-hidden="true" />
              Review {Math.min(allScopedCards.length, MAX_SESSION_CARDS)} cards early
            </button>
          )}
        </div>
      </div>
    );
  }

  // Finished session summary (Section 7: post-session sponsor slot allowed here for Free users)
  if (finished) {
    const pro = isProPlan(plan);
    const pct = reviewedCount > 0 ? Math.round((rememberedCount / reviewedCount) * 100) : 100;
    return (
      <div className="max-w-xl mx-auto space-y-5">
        <div className="rounded-2xl border border-slate-200 bg-white p-8 text-center space-y-5">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl bg-emerald-50 text-emerald-700">
            <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-2xl font-bold text-slate-900">Flashcard session complete</h1>
            <p className="mt-1 text-sm text-slate-600">
              Your FSRS schedule and readiness score have been updated.
            </p>
          </div>

          <div className="grid grid-cols-3 gap-3 border-y border-slate-100 py-4 text-center">
            <div>
              <p className="text-2xl font-bold text-slate-900 font-mono tabular-nums">
                {reviewedCount}
              </p>
              <p className="text-xs text-slate-500">Cards reviewed</p>
            </div>
            <div>
              <p className="text-2xl font-bold text-emerald-700 font-mono tabular-nums">{pct}%</p>
              <p className="text-xs text-slate-500">Remembered</p>
            </div>
            <div>
              <p className="text-2xl font-bold accent-text font-mono tabular-nums">
                +{reviewedCount}
              </p>
              <p className="text-xs text-slate-500">Points earned</p>
            </div>
          </div>

          <div className="flex flex-col sm:flex-row justify-center gap-3">
            {sets.length > 0 && (
              <button
                type="button"
                onClick={() => onNavigate('quiz', filterSetId ?? sets[0].id)}
                className="min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl accent-bg px-5 text-sm font-semibold text-white whitespace-nowrap"
              >
                Continue to 10-question quiz
              </button>
            )}
            <button
              type="button"
              onClick={() => onNavigate('today')}
              className="min-h-[48px] inline-flex items-center justify-center rounded-xl border border-slate-300 bg-white px-5 text-sm font-semibold text-slate-800 hover:bg-slate-50"
            >
              Back to Today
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

  // Active flashcard review — strictly ZERO ads inside flashcards (Section 7)
  const intervals = currentCard ? previewIntervals(currentCard) : null;
  const progressPct = queue.length > 0 ? Math.round(((currentIndex) / queue.length) * 100) : 0;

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
        <div className="text-xs text-slate-500 font-mono tabular-nums">
          Card {currentIndex + 1} of {queue.length}
          {initialQueue.overflow > 0 ? ` · Capped at ${MAX_SESSION_CARDS}` : ''}
        </div>
      </div>

      {/* Progress bar */}
      <div className="h-1.5 w-full overflow-hidden rounded-full bg-slate-200">
        <div
          className="h-full rounded-full accent-bg transition-all duration-200"
          style={{ width: `${progressPct}%` }}
        />
      </div>

      {currentCard && (
        <div
          className={`rounded-2xl border p-6 sm:p-8 min-h-[320px] flex flex-col justify-between transition-colors ${cardSurfaceClasses}`}
        >
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <span className={isDarkCard ? 'text-slate-300' : 'text-slate-500'}>
              {currentCard.topic} · {flipped ? 'Answer' : 'Prompt'}
            </span>
            {currentSet && (
              <button
                type="button"
                onClick={() =>
                  onOpenSource(currentSet, currentCard.sourcePage, currentCard.supportingQuote)
                }
                className={`inline-flex items-center gap-1.5 font-mono tabular-nums hover:underline ${
                  isDarkCard ? 'text-blue-300' : 'accent-text'
                }`}
              >
                <BookOpen className="h-3.5 w-3.5" aria-hidden="true" />
                Page {currentCard.sourcePage}
              </button>
            )}
          </div>

          <div className="my-8 space-y-6">
            <p
              className={`text-xl sm:text-2xl font-semibold leading-snug ${
                isDarkCard ? 'text-white' : 'text-slate-900'
              }`}
            >
              {currentCard.front}
            </p>

            {flipped && (
              <div
                className={`border-t pt-6 ${
                  isDarkCard ? 'border-slate-700 text-slate-100' : 'border-slate-200 text-slate-800'
                }`}
              >
                <p className="text-base sm:text-lg leading-relaxed">{currentCard.back}</p>
                {currentCard.supportingQuote && (
                  <p
                    className={`mt-4 text-xs leading-relaxed ${
                      isDarkCard ? 'text-slate-400' : 'text-slate-500'
                    }`}
                  >
                    Source (Page {currentCard.sourcePage}): &ldquo;{currentCard.supportingQuote}&rdquo;
                  </p>
                )}
              </div>
            )}
          </div>

          <div className="pt-2">
            {!flipped ? (
              <button
                type="button"
                onClick={() => setFlipped(true)}
                className="w-full min-h-[48px] rounded-xl accent-bg text-sm font-semibold text-white transition-colors"
              >
                Show answer (Space)
              </button>
            ) : (
              <div className="grid grid-cols-3 gap-3" role="group" aria-label="Rate how well you remembered">
                <button
                  type="button"
                  onClick={() => handleRate('again')}
                  className="min-h-[56px] rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-center hover:bg-red-100 transition-colors"
                >
                  <span className="block text-sm font-bold text-red-800">Again</span>
                  <span className="block text-[11px] font-mono tabular-nums text-red-700">
                    {intervals?.again}
                  </span>
                </button>
                <button
                  type="button"
                  onClick={() => handleRate('good')}
                  className="min-h-[56px] rounded-xl border border-blue-200 bg-blue-50 px-3 py-2 text-center hover:bg-blue-100 transition-colors"
                >
                  <span className="block text-sm font-bold text-blue-900">Good</span>
                  <span className="block text-[11px] font-mono tabular-nums text-blue-800">
                    {intervals?.good}
                  </span>
                </button>
                <button
                  type="button"
                  onClick={() => handleRate('easy')}
                  className="min-h-[56px] rounded-xl border border-emerald-200 bg-emerald-50 px-3 py-2 text-center hover:bg-emerald-100 transition-colors"
                >
                  <span className="block text-sm font-bold text-emerald-900">Easy</span>
                  <span className="block text-[11px] font-mono tabular-nums text-emerald-800">
                    {intervals?.easy}
                  </span>
                </button>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
