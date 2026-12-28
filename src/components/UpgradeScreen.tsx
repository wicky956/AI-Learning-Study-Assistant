import { useState } from 'react';
import { Check, RefreshCw, ShieldCheck } from 'lucide-react';
import type { SubscriptionPlan } from '../types/study';
import { isProPlan } from '../utils/studyRules';

interface UpgradeScreenProps {
  currentPlan: SubscriptionPlan;
  onActivatePlan: (plan: SubscriptionPlan) => void;
  onBack: () => void;
}

const OFFERS: Array<{
  id: Exclude<SubscriptionPlan, 'free'>;
  name: string;
  price: string;
  cadence: string;
  bestFor: string;
  lead?: boolean;
  note: string;
}> = [
  {
    id: 'exam_pass',
    name: 'Exam Pass',
    price: '$19.99',
    cadence: 'for 3 months · paid once',
    bestFor: 'Students with one exam',
    lead: true,
    note: 'Prepaid pass with zero auto-renewal.',
  },
  {
    id: 'yearly',
    name: 'Yearly',
    price: '$44.99',
    cadence: 'per year',
    bestFor: 'University students with several exams',
    note: 'Covers fall, spring, and summer terms.',
  },
  {
    id: 'monthly',
    name: 'Monthly',
    price: '$9.99',
    cadence: 'per month',
    bestFor: 'Short need',
    note: 'Cancel any time in Google Play.',
  },
];

const COMPARISON_ROWS = [
  { item: 'Study sets created', free: '3 / month', pro: '20 / month' },
  { item: 'Grounded AI tutor replies', free: '10 / month', pro: '200 / month' },
  { item: 'Timed 40-question practice exams', free: '1 sample', pro: '20 / month' },
  { item: 'Reviewing cards & quizzes already made', free: 'Unlimited (offline)', pro: 'Unlimited (offline)' },
  { item: 'Subject workspaces', free: '1 workspace', pro: 'Unlimited' },
  { item: 'Native sponsor cards on Today', free: 'Shown (non-personalized 13–17)', pro: 'Completely ad-free' },
];

export function UpgradeScreen({
  currentPlan,
  onActivatePlan,
  onBack,
}: UpgradeScreenProps) {
  const [selected, setSelected] = useState<Exclude<SubscriptionPlan, 'free'>>(
    currentPlan !== 'free' ? currentPlan : 'exam_pass'
  );
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [billingUnavailable, setBillingUnavailable] = useState(false);

  const pro = isProPlan(currentPlan);

  const handleCheckout = (mode: 'buy' | 'trial' | 'restore') => {
    setBillingUnavailable(false);
    if (mode === 'restore') {
      if (pro) {
        setStatusMessage('Your active pass is already restored on this device.');
      } else {
        setBillingUnavailable(true);
      }
      return;
    }

    onActivatePlan(selected);
    const chosen = OFFERS.find((o) => o.id === selected);
    setStatusMessage(
      mode === 'trial'
        ? `7-day preview trial started for ${chosen?.name}. Pro limits and ad-free study are active now.`
        : `${chosen?.name} activated (preview billing simulation). Pro limits and ad-free study are active now.`
    );
  };

  return (
    <div className="max-w-4xl mx-auto space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="text-xs text-slate-500">
            Current plan:{' '}
            <strong className="text-slate-900">
              {currentPlan === 'free'
                ? 'Free'
                : OFFERS.find((o) => o.id === currentPlan)?.name ?? 'Pro'}
            </strong>
          </p>
          <h1 className="mt-1 text-2xl sm:text-3xl font-bold tracking-tight text-slate-900">
            Upgrade for exam season
          </h1>
        </div>
        <button
          type="button"
          onClick={onBack}
          className="min-h-[44px] rounded-xl border border-slate-200 bg-white px-4 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          Back
        </button>
      </div>

      {/* 3 Offer Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        {OFFERS.map((offer) => {
          const isSelected = selected === offer.id;
          const isActive = currentPlan === offer.id;
          return (
            <button
              key={offer.id}
              type="button"
              onClick={() => setSelected(offer.id)}
              className={`text-left rounded-2xl border p-6 transition-colors flex flex-col justify-between space-y-4 ${
                isSelected
                  ? 'border-blue-600 bg-white ring-1 ring-blue-600'
                  : 'border-slate-200 bg-white hover:border-slate-300'
              }`}
            >
              <div>
                <div className="flex items-center justify-between gap-2 text-xs">
                  <span className={offer.lead ? 'font-semibold accent-text' : 'text-slate-500'}>
                    {offer.lead ? 'Recommended · No renewal' : offer.bestFor}
                  </span>
                  {isActive && <span className="font-semibold text-emerald-700">Active</span>}
                </div>
                <h2 className="mt-2 text-lg font-bold text-slate-900">{offer.name}</h2>
                <p className="mt-2 text-3xl font-bold text-slate-900 font-mono tabular-nums">
                  {offer.price}
                </p>
                <p className="mt-0.5 text-xs text-slate-500">{offer.cadence}</p>
              </div>
              <div className="pt-3 border-t border-slate-100 text-xs text-slate-600 space-y-1">
                <p className="font-medium text-slate-800">{offer.bestFor}</p>
                <p>{offer.note}</p>
              </div>
            </button>
          );
        })}
      </div>

      {/* Action Bar */}
      <div className="rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
        {billingUnavailable && (
          <div
            role="alert"
            className="rounded-xl border border-amber-200 bg-amber-50 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs text-amber-950"
          >
            <span>
              Billing store unavailable in web preview — no previous Google Play purchase was found to restore.
            </span>
            <button
              type="button"
              onClick={() => setBillingUnavailable(false)}
              className="inline-flex items-center gap-1.5 font-semibold text-amber-900 hover:underline whitespace-nowrap"
            >
              <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
              Retry
            </button>
          </div>
        )}

        {statusMessage && (
          <div
            role="status"
            className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm font-medium text-emerald-900 flex items-center gap-2"
          >
            <Check className="h-4 w-4 shrink-0 text-emerald-700" aria-hidden="true" />
            {statusMessage}
          </div>
        )}

        <div className="flex flex-col sm:flex-row gap-3">
          <button
            type="button"
            onClick={() => handleCheckout('buy')}
            className="flex-1 min-h-[48px] rounded-xl accent-bg px-6 text-sm font-semibold text-white whitespace-nowrap"
          >
            Activate {OFFERS.find((o) => o.id === selected)?.name} (
            {OFFERS.find((o) => o.id === selected)?.price})
          </button>
          <button
            type="button"
            onClick={() => handleCheckout('trial')}
            className="min-h-[48px] rounded-xl border border-slate-300 bg-white px-5 text-sm font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap"
          >
            Start 7-day trial
          </button>
          <button
            type="button"
            onClick={() => handleCheckout('restore')}
            className="min-h-[48px] rounded-xl px-4 text-sm font-medium text-slate-600 hover:bg-slate-100 whitespace-nowrap"
          >
            Restore purchase
          </button>
        </div>

        <p className="flex items-center gap-2 text-xs text-slate-500">
          <ShieldCheck className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
          Reviewing cards and quizzes you already made is always free and works offline. Rewards and badges are earned through study and never sold.
        </p>
      </div>

      {/* Limits Comparison Table */}
      <div className="rounded-2xl border border-slate-200 bg-white overflow-hidden">
        <div className="border-b border-slate-100 px-6 py-4">
          <h2 className="text-base font-bold text-slate-900">Free vs. Pro limits</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-100 text-xs text-slate-500">
                <th className="px-6 py-3 font-medium">Feature</th>
                <th className="px-6 py-3 font-medium">Free</th>
                <th className="px-6 py-3 font-medium text-slate-900">Pro / Exam Pass</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {COMPARISON_ROWS.map((row) => (
                <tr key={row.item}>
                  <td className="px-6 py-3.5 font-medium text-slate-900">{row.item}</td>
                  <td className="px-6 py-3.5 text-slate-600 font-mono text-xs tabular-nums">
                    {row.free}
                  </td>
                  <td className="px-6 py-3.5 font-semibold accent-text font-mono text-xs tabular-nums">
                    {row.pro}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
