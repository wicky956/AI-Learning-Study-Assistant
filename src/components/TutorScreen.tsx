import { useEffect, useRef, useState } from 'react';
import {
  BookOpen,
  Flag,
  Gift,
  HeartHandshake,
  Loader2,
  Send,
} from 'lucide-react';
import type {
  ScreenId,
  StudySet,
  SubscriptionPlan,
  TutorMessage,
  UsageCounters,
} from '../types/study';
import {
  CRISIS_SUPPORT_RESPONSE,
  detectCrisisIntent,
  searchRelevantPassages,
} from '../utils/passageSearch';
import {
  getEffectiveTutorLimit,
  getNextMonthResetDate,
  REWARDED_AD_BONUS_REPLIES,
  toDateKey,
} from '../utils/studyRules';

interface TutorScreenProps {
  subject: string;
  sets: StudySet[];
  messages: TutorMessage[];
  plan: SubscriptionPlan;
  usage: UsageCounters;
  prefillPrompt: string | null;
  onClearPrefill: () => void;
  onAppendMessages: (newMessages: TutorMessage[], consumeQuota: boolean) => void;
  onReportReply: (messageId: string, excerpt: string) => void;
  onClaimRewardedBonus: () => void;
  onOpenSource: (set: StudySet, pageNumber: number) => void;
  onNavigate: (screen: ScreenId) => void;
}

type TutorMode = 'default' | 'simpler' | 'example' | 'quiz_me';

export function TutorScreen({
  subject,
  sets,
  messages,
  plan,
  usage,
  prefillPrompt,
  onClearPrefill,
  onAppendMessages,
  onReportReply,
  onClaimRewardedBonus,
  onOpenSource,
  onNavigate,
}: TutorScreenProps) {
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [watchingReward, setWatchingReward] = useState(false);
  const bottomRef = useRef<HTMLDivElement | null>(null);

  const todayKey = toDateKey();
  const effectiveLimit = getEffectiveTutorLimit(plan, usage, todayKey);
  const remaining = Math.max(0, effectiveLimit - usage.tutorRepliesUsed);
  const limitReached = remaining <= 0;
  const bonusAlreadyClaimedToday = usage.rewardedBonusDate === todayKey;

  useEffect(() => {
    if (prefillPrompt) {
      setInput(prefillPrompt);
      onClearPrefill();
    }
  }, [prefillPrompt, onClearPrefill]);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length, sending]);

  const sendQuestion = async (questionText: string, mode: TutorMode = 'default') => {
    const clean = questionText.trim();
    if (!clean || sending) return;
    setError(null);

    const userMsg: TutorMessage = {
      id: `tm_u_${Date.now()}`,
      role: 'user',
      text: clean,
      createdAt: new Date().toISOString(),
    };

    // Section 5 Safety Rule: fixed caring reply for self-harm or danger, NOT an AI call & 0 quota deducted
    if (detectCrisisIntent(clean)) {
      const safetyMsg: TutorMessage = {
        id: `tm_s_${Date.now() + 1}`,
        role: 'assistant',
        text: CRISIS_SUPPORT_RESPONSE,
        isSafetyResponse: true,
        createdAt: new Date().toISOString(),
      };
      onAppendMessages([userMsg, safetyMsg], false);
      setInput('');
      return;
    }

    if (limitReached) {
      setError(`You have reached your monthly tutor limit. Resets ${getNextMonthResetDate()}.`);
      return;
    }

    setInput('');
    setSending(true);

    try {
      // On-device word search over student's own pages (Section 8)
      const passages = searchRelevantPassages(
        clean,
        sets.map((s) => ({ setTitle: s.title, pages: s.pages })),
        4
      );

      // Section 5 cost control: send only last 8 messages
      const lastEight = messages.slice(-8).map((m) => ({ role: m.role, text: m.text }));

      const res = await fetch('/api/tutor/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          subject,
          question: clean,
          mode,
          history: lastEight,
          passages,
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data?.error || 'Tutor could not reply right now.');
      }

      const aiMsg: TutorMessage = {
        id: `tm_a_${Date.now() + 1}`,
        role: 'assistant',
        text: String(data.reply || ''),
        citedPages: Array.isArray(data.citedPages) ? data.citedPages : [],
        isSafetyResponse: Boolean(data.isSafetyResponse),
        createdAt: new Date().toISOString(),
      };
      onAppendMessages([userMsg, aiMsg], !data.isSafetyResponse);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to reach the tutor right now.');
    } finally {
      setSending(false);
    }
  };

  const handleRewardedBonus = () => {
    if (bonusAlreadyClaimedToday || watchingReward) return;
    setWatchingReward(true);
    window.setTimeout(() => {
      onClaimRewardedBonus();
      setWatchingReward(false);
    }, 1200);
  };

  const handleQuickAction = (mode: TutorMode, label: string) => {
    const lastUserMessage = [...messages].reverse().find((m) => m.role === 'user');
    const prompt =
      mode === 'quiz_me'
        ? `Quiz me with one step-by-step check question from my ${subject} notes.`
        : lastUserMessage
        ? `${label}: ${lastUserMessage.text}`
        : `${label} a core concept from my ${subject} notes.`;
    sendQuestion(prompt, mode);
  };

  const findSetWithPage = (pageNum: number): StudySet | null => {
    return sets.find((s) => s.pages.some((p) => p.pageNumber === pageNum)) ?? sets[0] ?? null;
  };

  return (
    <div className="max-w-3xl mx-auto flex flex-col space-y-4">
      {/* Header — strictly ZERO banner ads inside Tutor (Section 7) */}
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <p className="text-xs text-slate-500 font-mono tabular-nums">
            {subject} · {remaining} / {effectiveLimit} replies left this month · Grounded in your pages
          </p>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">AI tutor</h1>
        </div>
        <div className="text-xs text-slate-500">
          Guides step by step · Last 8 messages kept for context
        </div>
      </div>

      {/* Chat transcript container */}
      <div className="rounded-2xl border border-slate-200 bg-white flex flex-col min-h-[420px] max-h-[60vh] overflow-hidden">
        <div className="flex-1 overflow-y-auto p-5 space-y-4">
          {messages.length === 0 ? (
            <div className="py-10 text-center space-y-3 max-w-md mx-auto">
              <h2 className="text-base font-bold text-slate-900">Ask about any hard topic</h2>
              <p className="text-sm text-slate-600 leading-relaxed">
                Your tutor searches only the study sets you added, names the exact page, and walks
                you through step by step.
              </p>
              {sets.length === 0 && (
                <button
                  type="button"
                  onClick={() => onNavigate('new_set')}
                  className="mt-2 min-h-[44px] rounded-xl accent-bg px-4 text-xs font-semibold text-white"
                >
                  Add study material first
                </button>
              )}
            </div>
          ) : (
            messages.map((msg) => (
              <div
                key={msg.id}
                className={`flex flex-col ${msg.role === 'user' ? 'items-end' : 'items-start'}`}
              >
                <div
                  className={`max-w-[88%] rounded-2xl px-4 py-3.5 text-sm leading-relaxed whitespace-pre-wrap ${
                    msg.role === 'user'
                      ? 'accent-bg text-white'
                      : msg.isSafetyResponse
                      ? 'border border-emerald-200 bg-emerald-50 text-slate-900'
                      : 'border border-slate-200 bg-slate-50 text-slate-800'
                  }`}
                >
                  {msg.isSafetyResponse && (
                    <div className="mb-2 flex items-center gap-1.5 text-xs font-semibold text-emerald-800">
                      <HeartHandshake className="h-4 w-4" aria-hidden="true" />
                      Support resources
                    </div>
                  )}
                  <p>{msg.text}</p>

                  {msg.role === 'assistant' && !msg.isSafetyResponse && (
                    <div className="mt-3 pt-2.5 border-t border-slate-200/80 flex flex-wrap items-center justify-between gap-3 text-xs">
                      <div className="flex flex-wrap items-center gap-2">
                        {msg.citedPages && msg.citedPages.length > 0 ? (
                          msg.citedPages.map((pg) => {
                            const matchedSet = findSetWithPage(pg);
                            return (
                              <button
                                key={pg}
                                type="button"
                                onClick={() => matchedSet && onOpenSource(matchedSet, pg)}
                                className="inline-flex items-center gap-1 font-mono tabular-nums accent-text hover:underline"
                              >
                                <BookOpen className="h-3.5 w-3.5" aria-hidden="true" />
                                Page {pg}
                              </button>
                            );
                          })
                        ) : (
                          <span className="text-slate-500">Based on your workspace notes</span>
                        )}
                      </div>

                      {/* Section 5 Google policy requirement: Report button on every AI reply */}
                      <button
                        type="button"
                        disabled={msg.reported}
                        onClick={() => onReportReply(msg.id, msg.text)}
                        className="inline-flex items-center gap-1 text-slate-500 hover:text-red-700 disabled:opacity-50"
                      >
                        <Flag className="h-3.5 w-3.5" aria-hidden="true" />
                        {msg.reported ? 'Reported' : 'Report'}
                      </button>
                    </div>
                  )}
                </div>
              </div>
            ))
          )}

          {sending && (
            <div className="flex items-center gap-2 text-xs text-slate-500">
              <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
              Checking your source pages…
            </div>
          )}
          <div ref={bottomRef} />
        </div>

        {/* Limit reached banner (Section 4 & Section 7 rewarded unlock) */}
        {limitReached && (
          <div className="border-t border-amber-200 bg-amber-50 px-5 py-4 space-y-2.5">
            <p className="text-sm font-semibold text-slate-900">
              Monthly tutor limit reached · Resets {getNextMonthResetDate()}
            </p>
            <div className="flex flex-wrap items-center gap-2.5">
              <button
                type="button"
                onClick={() => onNavigate('upgrade')}
                className="min-h-[40px] rounded-xl accent-bg px-4 text-xs font-semibold text-white"
              >
                Upgrade for 200 replies/mo
              </button>
              {!bonusAlreadyClaimedToday && (
                <button
                  type="button"
                  onClick={handleRewardedBonus}
                  disabled={watchingReward}
                  className="min-h-[40px] inline-flex items-center gap-1.5 rounded-xl border border-amber-300 bg-white px-4 text-xs font-semibold text-amber-900 hover:bg-amber-100/50"
                >
                  <Gift className="h-3.5 w-3.5" aria-hidden="true" />
                  {watchingReward
                    ? 'Unlocking bonus replies…'
                    : `Watch short sponsor message for +${REWARDED_AD_BONUS_REPLIES} replies (1/day)`}
                </button>
              )}
            </div>
          </div>
        )}

        {/* Quick actions + Composer */}
        <div className="border-t border-slate-200 p-4 space-y-3 bg-white">
          <div className="flex flex-wrap gap-2" role="group" aria-label="Quick tutor actions">
            <button
              type="button"
              disabled={sending}
              onClick={() => handleQuickAction('simpler', 'Explain simpler')}
              className="min-h-[36px] rounded-lg bg-slate-100 px-3 text-xs font-medium text-slate-700 hover:bg-slate-200 whitespace-nowrap"
            >
              Simpler
            </button>
            <button
              type="button"
              disabled={sending}
              onClick={() => handleQuickAction('example', 'Give an example')}
              className="min-h-[36px] rounded-lg bg-slate-100 px-3 text-xs font-medium text-slate-700 hover:bg-slate-200 whitespace-nowrap"
            >
              Example
            </button>
            <button
              type="button"
              disabled={sending}
              onClick={() => handleQuickAction('quiz_me', 'Quiz me')}
              className="min-h-[36px] rounded-lg bg-slate-100 px-3 text-xs font-medium text-slate-700 hover:bg-slate-200 whitespace-nowrap"
            >
              Quiz me
            </button>
          </div>

          {error && (
            <p role="alert" className="text-xs font-medium text-red-600">
              {error}
            </p>
          )}

          <form
            onSubmit={(e) => {
              e.preventDefault();
              sendQuestion(input, 'default');
            }}
            className="flex items-center gap-2"
          >
            <label htmlFor="tutor-question-input" className="sr-only">
              Ask your AI tutor a question
            </label>
            <input
              id="tutor-question-input"
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Ask about a concept from your notes…"
              className="flex-1 min-h-[46px] rounded-xl border border-slate-300 px-4 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
            <button
              type="submit"
              disabled={sending || !input.trim()}
              aria-label="Send question to tutor"
              className="min-h-[46px] min-w-[46px] inline-flex items-center justify-center rounded-xl accent-bg px-4 text-sm font-semibold text-white disabled:opacity-50"
            >
              <Send className="h-4 w-4" />
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
