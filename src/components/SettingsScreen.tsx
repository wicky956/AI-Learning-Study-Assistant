import { useState } from 'react';
import { Bell, Download, Lock, Palette, Shield, Trash2 } from 'lucide-react';
import type {
  AppState,
  CardStyleId,
  ScreenId,
  ThemeId,
} from '../types/study';
import { calculateLevel, evaluateAgePolicy, isProPlan } from '../utils/studyRules';

interface SettingsScreenProps {
  state: AppState;
  onUpdateReminder: (enabled: boolean, time: string) => void;
  onUpdateAppearance: (theme: ThemeId, cardStyle: CardStyleId) => void;
  onDowngradeToFree: () => void;
  onDeleteEverything: () => void;
  onNavigate: (screen: ScreenId) => void;
}

const THEMES: Array<{ id: ThemeId; name: string; swatch: string; unlockLevel: number }> = [
  { id: 'cobalt', name: 'Academic Cobalt', swatch: '#1d4ed8', unlockLevel: 1 },
  { id: 'forest', name: 'Botanical Green', swatch: '#047857', unlockLevel: 2 },
  { id: 'plum', name: 'Deep Plum', swatch: '#6d28d9', unlockLevel: 3 },
  { id: 'crimson', name: 'Oxford Crimson', swatch: '#be123c', unlockLevel: 4 },
];

const CARD_STYLES: Array<{ id: CardStyleId; name: string; desc: string; unlockLevel: number }> = [
  { id: 'classic', name: 'Classic Index', desc: 'Clean white paper surface', unlockLevel: 1 },
  { id: 'lined', name: 'Ruled Study Card', desc: 'Subtle horizontal notebook lines', unlockLevel: 2 },
  { id: 'editorial', name: 'Evening Slate', desc: 'High-contrast dark flashcard deck', unlockLevel: 3 },
];

export function SettingsScreen({
  state,
  onUpdateReminder,
  onUpdateAppearance,
  onDowngradeToFree,
  onDeleteEverything,
  onNavigate,
}: SettingsScreenProps) {
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [exportSuccess, setExportSuccess] = useState(false);

  const { profile } = state;
  const levelInfo = calculateLevel(profile.points);
  const agePolicy = evaluateAgePolicy(profile.age ?? 18);
  const pro = isProPlan(profile.plan);

  const handleExport = () => {
    const blob = new Blob([JSON.stringify(state, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `exampace-study-export-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    URL.revokeObjectURL(url);
    setExportSuccess(true);
    window.setTimeout(() => setExportSuccess(false), 3000);
  };

  return (
    <div className="max-w-3xl mx-auto space-y-6">
      <div>
        <p className="text-xs text-slate-500">Control and trust</p>
        <h1 className="mt-1 text-2xl sm:text-3xl font-bold tracking-tight text-slate-900">
          Settings
        </h1>
      </div>

      {/* Daily Reminder */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
        <div className="flex items-center gap-2.5">
          <Bell className="h-4 w-4 text-slate-500" aria-hidden="true" />
          <h2 className="text-base font-bold text-slate-900">Daily study reminder</h2>
        </div>
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <label className="inline-flex items-center gap-3 text-sm text-slate-800 cursor-pointer min-h-[44px]">
            <input
              type="checkbox"
              checked={profile.reminderEnabled}
              onChange={(e) => onUpdateReminder(e.target.checked, profile.reminderTime)}
              className="h-4 w-4 rounded border-slate-300"
            />
            Send one daily reminder at my chosen time
          </label>
          <div className="flex items-center gap-2">
            <label htmlFor="reminder-time" className="text-xs text-slate-500">
              Time
            </label>
            <input
              id="reminder-time"
              type="time"
              disabled={!profile.reminderEnabled}
              value={profile.reminderTime}
              onChange={(e) => onUpdateReminder(profile.reminderEnabled, e.target.value)}
              className="min-h-[44px] rounded-xl border border-slate-300 px-3 text-sm font-mono tabular-nums disabled:opacity-50"
            />
          </div>
        </div>
      </section>

      {/* Earned Themes & Card Styles (Section 6: Unlocked every 500 points) */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2.5">
            <Palette className="h-4 w-4 text-slate-500" aria-hidden="true" />
            <h2 className="text-base font-bold text-slate-900">Unlocked app color &amp; card style</h2>
          </div>
          <span className="text-xs text-slate-500 font-mono tabular-nums">
            Level {levelInfo.level} · {profile.points} pts
          </span>
        </div>

        <div>
          <p className="text-xs font-medium text-slate-600 mb-2.5">App accent color (new level every 500 pts)</p>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {THEMES.map((t) => {
              const unlocked = levelInfo.unlockedThemes.includes(t.id);
              const active = profile.selectedTheme === t.id;
              return (
                <button
                  key={t.id}
                  type="button"
                  disabled={!unlocked}
                  onClick={() => onUpdateAppearance(t.id, profile.selectedCardStyle)}
                  className={`min-h-[60px] rounded-xl border p-3 text-left transition-colors ${
                    active
                      ? 'border-slate-900 bg-slate-50'
                      : 'border-slate-200 bg-white hover:bg-slate-50'
                  } disabled:opacity-50`}
                >
                  <div className="flex items-center justify-between">
                    <span
                      className="h-4 w-4 rounded-full"
                      style={{ backgroundColor: t.swatch }}
                      aria-hidden="true"
                    />
                    {!unlocked && <Lock className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />}
                  </div>
                  <p className="mt-2 text-xs font-semibold text-slate-900">{t.name}</p>
                  <p className="text-[11px] text-slate-500 font-mono tabular-nums">
                    {unlocked ? (active ? 'Active' : 'Unlocked') : `Lv ${t.unlockLevel}`}
                  </p>
                </button>
              );
            })}
          </div>
        </div>

        <div>
          <p className="text-xs font-medium text-slate-600 mb-2.5">Flashcard style</p>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            {CARD_STYLES.map((style) => {
              const unlocked = levelInfo.unlockedCardStyles.includes(style.id);
              const active = profile.selectedCardStyle === style.id;
              return (
                <button
                  key={style.id}
                  type="button"
                  disabled={!unlocked}
                  onClick={() => onUpdateAppearance(profile.selectedTheme, style.id)}
                  className={`min-h-[64px] rounded-xl border p-3.5 text-left transition-colors ${
                    active
                      ? 'border-slate-900 bg-slate-50'
                      : 'border-slate-200 bg-white hover:bg-slate-50'
                  } disabled:opacity-50`}
                >
                  <div className="flex items-center justify-between">
                    <p className="text-xs font-semibold text-slate-900">{style.name}</p>
                    {!unlocked && <Lock className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />}
                  </div>
                  <p className="mt-1 text-[11px] text-slate-500">
                    {unlocked ? style.desc : `Unlocks at Level ${style.unlockLevel}`}
                  </p>
                </button>
              );
            })}
          </div>
        </div>
      </section>

      {/* Subscription & Privacy */}
      <section className="rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
        <div className="flex items-center gap-2.5">
          <Shield className="h-4 w-4 text-slate-500" aria-hidden="true" />
          <h2 className="text-base font-bold text-slate-900">Plan, privacy &amp; data control</h2>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs text-slate-600 border-y border-slate-100 py-4">
          <div>
            <p className="font-semibold text-slate-900">Subscription status</p>
            <p className="mt-1">
              {pro ? `Active (${profile.plan.replace('_', ' ')})` : 'Free tier'}
            </p>
            <div className="mt-2 flex gap-3">
              <button
                type="button"
                onClick={() => onNavigate('upgrade')}
                className="font-semibold accent-text hover:underline"
              >
                {pro ? 'Manage pass' : 'View Exam Pass'}
              </button>
              {pro && (
                <button
                  type="button"
                  onClick={onDowngradeToFree}
                  className="text-slate-500 hover:text-slate-800 hover:underline"
                >
                  Switch to Free preview
                </button>
              )}
            </div>
          </div>
          <div>
            <p className="font-semibold text-slate-900">Age &amp; ad privacy</p>
            <p className="mt-1">
              Age recorded: <span className="font-mono tabular-nums">{profile.age ?? '—'}</span> ·{' '}
              {agePolicy.allowed && agePolicy.adMode === 'non_personalized'
                ? 'Non-personalized sponsors only (13–17)'
                : 'Standard privacy controls (18+)'}
            </p>
          </div>
        </div>

        <p className="text-xs leading-relaxed text-slate-500">
          Private study use only — study sets are stored locally on your device and are never shared
          in a public marketplace. Text sent to the AI is discarded after the reply. Copyright or
          content removal inquiries: <span className="font-mono">rights@exampace.app</span>.
        </p>

        <div className="flex flex-wrap items-center gap-3 pt-1">
          <button
            type="button"
            onClick={handleExport}
            className="min-h-[44px] inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 text-sm font-semibold text-slate-800 hover:bg-slate-50"
          >
            <Download className="h-4 w-4" aria-hidden="true" />
            Export my study data (JSON)
          </button>

          {!confirmDelete ? (
            <button
              type="button"
              onClick={() => setConfirmDelete(true)}
              className="min-h-[44px] inline-flex items-center gap-2 rounded-xl border border-red-200 bg-white px-4 text-sm font-semibold text-red-700 hover:bg-red-50"
            >
              <Trash2 className="h-4 w-4" aria-hidden="true" />
              Delete everything
            </button>
          ) : (
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => {
                  setConfirmDelete(false);
                  onDeleteEverything();
                }}
                className="min-h-[44px] rounded-xl bg-red-600 px-4 text-sm font-semibold text-white hover:bg-red-700"
              >
                Confirm delete all local data
              </button>
              <button
                type="button"
                onClick={() => setConfirmDelete(false)}
                className="min-h-[44px] rounded-xl border border-slate-200 px-3 text-sm font-medium text-slate-700"
              >
                Cancel
              </button>
            </div>
          )}
        </div>

        {exportSuccess && (
          <p role="status" className="text-xs font-medium text-emerald-700">
            Your study data export has been downloaded.
          </p>
        )}
      </section>
    </div>
  );
}
