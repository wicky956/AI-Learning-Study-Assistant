import { ArrowUpRight } from 'lucide-react';
import { evaluateAgePolicy } from '../utils/studyRules';

interface NativeSponsorCardProps {
  age: number | null;
  placement: 'today' | 'post_session';
  onOpenUpgrade: () => void;
}

export function NativeSponsorCard({ age, placement, onOpenUpgrade }: NativeSponsorCardProps) {
  const policy = evaluateAgePolicy(age ?? 18);
  const isNonPersonalized = policy.allowed && policy.adMode === 'non_personalized';

  const copy =
    placement === 'today'
      ? {
          title: 'Quiet study timers and campus stationery essentials',
          body: 'Build a distraction-free desk setup for midterm week with ergonomic timers and grid notebooks.',
        }
      : {
          title: 'Keep every study session ad-free before exam week',
          body: 'Exam Pass unlocks 20 study sets/month, 200 AI tutor replies, and zero sponsor messages for 3 months.',
        };

  return (
    <aside
      aria-label="Sponsored notice"
      className="rounded-2xl border border-slate-200 bg-white px-5 py-4"
    >
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500">
        <span>{isNonPersonalized ? 'Non-personalized sponsor (13–17)' : 'Sponsored'}</span>
        <button
          type="button"
          onClick={onOpenUpgrade}
          className="inline-flex items-center gap-1 font-medium accent-text hover:underline whitespace-nowrap shrink-0"
        >
          Remove ads with Exam Pass
          <ArrowUpRight className="h-3.5 w-3.5" aria-hidden="true" />
        </button>
      </div>
      <p className="mt-2 text-sm font-semibold text-slate-900">{copy.title}</p>
      <p className="mt-1 text-xs leading-relaxed text-slate-600">{copy.body}</p>
    </aside>
  );
}
