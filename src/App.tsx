import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  BookOpen,
  CalendarDays,
  Home,
  MessageSquare,
  Plus,
  Settings,
} from 'lucide-react';
import type {
  AppState,
  CardStyleId,
  Flashcard,
  NoteSection,
  Rating,
  ScreenId,
  StudySet,
  SubscriptionPlan,
  ThemeId,
  TutorMessage,
} from './types/study';
import { createSampleStudySet } from './data/sampleStudySet';
import { getDueCards, rateFlashcard } from './utils/fsrs';
import {
  calculateReadinessScore,
  calculateStreakWithRestDay,
  checkCountdownUpgradeTrigger,
  evaluateBadges,
  getTopicWeaknessScores,
  isProPlan,
  POINTS_FOR_DAILY_PLAN,
  POINTS_FOR_PRACTICE_EXAM,
  POINTS_PER_CARD,
  POINTS_PER_CORRECT_QUIZ,
  REWARDED_AD_BONUS_REPLIES,
  toDateKey,
} from './utils/studyRules';
import { clearAppState, createInitialState, loadAppState, saveAppState } from './utils/storage';
import { WelcomeScreen } from './components/WelcomeScreen';
import { TodayScreen } from './components/TodayScreen';
import { NewStudySetScreen } from './components/NewStudySetScreen';
import { LibraryNotesScreen } from './components/LibraryNotesScreen';
import { FlashcardsScreen } from './components/FlashcardsScreen';
import { QuizScreen } from './components/QuizScreen';
import { PracticeExamScreen } from './components/PracticeExamScreen';
import { TutorScreen } from './components/TutorScreen';
import { PlanScreen } from './components/PlanScreen';
import { UpgradeScreen } from './components/UpgradeScreen';
import { SettingsScreen } from './components/SettingsScreen';
import { SourceDrawer } from './components/SourceDrawer';

const NAV_ITEMS: Array<{ id: ScreenId; label: string; icon: typeof Home }> = [
  { id: 'today', label: 'Today', icon: Home },
  { id: 'library', label: 'Library', icon: BookOpen },
  { id: 'plan', label: 'Plan', icon: CalendarDays },
  { id: 'tutor', label: 'Tutor', icon: MessageSquare },
  { id: 'settings', label: 'Settings', icon: Settings },
];

export default function App() {
  const isAutostart = useMemo(() => {
    if (typeof window === 'undefined') return false;
    return new URLSearchParams(window.location.search).get('autostart') === '1';
  }, []);

  const [state, setState] = useState<AppState>(() => loadAppState(isAutostart));
  const [screen, setScreen] = useState<ScreenId>(() =>
    state.profile.onboarded ? 'today' : 'welcome'
  );
  const [selectedSetId, setSelectedSetId] = useState<string | null>(
    () => state.studySets[0]?.id ?? null
  );
  const [tutorPrefill, setTutorPrefill] = useState<string | null>(null);
  const [sourceDrawer, setSourceDrawer] = useState<{
    open: boolean;
    set: StudySet | null;
    pageNumber: number | null;
    quote?: string;
  }>({ open: false, set: null, pageNumber: null });

  // Persist to localStorage on every state update
  useEffect(() => {
    saveAppState(state);
  }, [state]);

  // Apply earned level accent theme to documentElement
  useEffect(() => {
    const theme = state.profile.selectedTheme;
    if (theme === 'cobalt') {
      document.documentElement.removeAttribute('data-theme');
    } else {
      document.documentElement.setAttribute('data-theme', theme);
    }
  }, [state.profile.selectedTheme]);

  const activeWorkspace = useMemo(
    () =>
      state.workspaces.find((w) => w.id === state.activeWorkspaceId) ?? state.workspaces[0],
    [state.workspaces, state.activeWorkspaceId]
  );

  const workspaceSets = useMemo(
    () => state.studySets.filter((s) => s.workspaceId === activeWorkspace.id),
    [state.studySets, activeWorkspace.id]
  );

  const workspaceAttempts = useMemo(
    () => state.quizAttempts.filter((a) => a.workspaceId === activeWorkspace.id),
    [state.quizAttempts, activeWorkspace.id]
  );

  const workspaceCards = useMemo(
    () => workspaceSets.flatMap((s) => s.flashcards),
    [workspaceSets]
  );

  const dueSummary = useMemo(() => getDueCards(workspaceCards), [workspaceCards]);

  const readiness = useMemo(
    () => calculateReadinessScore(workspaceSets, workspaceAttempts),
    [workspaceSets, workspaceAttempts]
  );

  const badges = useMemo(
    () =>
      evaluateBadges({
        studySets: state.studySets,
        streakDays: state.profile.streakDays,
        attempts: state.quizAttempts,
        examResultsCount: state.examResults.length,
      }),
    [state.studySets, state.profile.streakDays, state.quizAttempts, state.examResults.length]
  );

  const weakestTopic = useMemo(() => {
    const scores = getTopicWeaknessScores(workspaceSets, workspaceAttempts);
    const weak = scores.find((s) => s.isWeak);
    return weak ? { setId: weak.setId, title: weak.title } : null;
  }, [workspaceSets, workspaceAttempts]);

  const countdownTrigger = useMemo(
    () =>
      checkCountdownUpgradeTrigger(
        state.profile,
        activeWorkspace.examDate,
        state.quizAttempts.length > 0
      ),
    [state.profile, activeWorkspace.examDate, state.quizAttempts.length]
  );

  const navigate = useCallback((nextScreen: ScreenId, setId?: string) => {
    if (setId) setSelectedSetId(setId);
    setScreen(nextScreen === 'notes' ? 'library' : nextScreen);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }, []);

  const openSource = useCallback((set: StudySet, pageNumber: number, quote?: string) => {
    setSourceDrawer({ open: true, set, pageNumber, quote });
  }, []);

  // Helper to check if today's daily plan just completed (reviewed cards + finished a quiz)
  const applyDailyPlanCompletion = (draft: AppState): AppState => {
    const todayKey = toDateKey();
    const doneNow =
      !draft.todayProgress.planCompleted &&
      draft.todayProgress.cardsReviewed > 0 &&
      draft.todayProgress.quizzesCompleted > 0;

    if (!doneNow) return draft;

    const updatedDates = draft.profile.completedDates.includes(todayKey)
      ? draft.profile.completedDates
      : [...draft.profile.completedDates, todayKey];

    const { streakDays } = calculateStreakWithRestDay(updatedDates);

    return {
      ...draft,
      todayProgress: {
        ...draft.todayProgress,
        planCompleted: true,
      },
      profile: {
        ...draft.profile,
        points: draft.profile.points + POINTS_FOR_DAILY_PLAN,
        completedDates: updatedDates,
        streakDays,
      },
    };
  };

  // 1. Onboarding Complete
  const handleCompleteOnboarding = (config: {
    subject: string;
    examDate: string | null;
    dailyMinutes: number;
    age: number;
    loadSample: boolean;
  }) => {
    const wsId = state.activeWorkspaceId;
    const sampleSet = config.loadSample ? createSampleStudySet(wsId) : null;

    setState((prev) => ({
      ...prev,
      profile: {
        ...prev.profile,
        onboarded: true,
        age: config.age,
      },
      workspaces: prev.workspaces.map((ws) =>
        ws.id === wsId
          ? {
              ...ws,
              subject: config.subject,
              examDate: config.examDate,
              dailyMinutes: config.dailyMinutes,
            }
          : ws
      ),
      studySets: sampleSet ? [sampleSet] : prev.studySets,
    }));

    if (sampleSet) {
      setSelectedSetId(sampleSet.id);
      setScreen('today');
    } else {
      setScreen('new_set');
    }
  };

  // 2. Load offline sample chapter
  const handleLoadSampleSet = () => {
    const alreadyHas = workspaceSets.some((s) => s.sourceType === 'sample');
    if (alreadyHas) {
      const existing = workspaceSets.find((s) => s.sourceType === 'sample')!;
      setSelectedSetId(existing.id);
      setScreen('library');
      return;
    }
    const sample = createSampleStudySet(activeWorkspace.id);
    setState((prev) => ({
      ...prev,
      studySets: [sample, ...prev.studySets],
    }));
    setSelectedSetId(sample.id);
    setScreen('today');
  };

  // 3. Created a new AI study set
  const handleStudySetCreated = (newSet: StudySet) => {
    const nextUsed = state.usage.studySetsCreated + 1;
    const shouldPromptUpgrade = !isProPlan(state.profile.plan) && nextUsed === 3;

    setState((prev) => ({
      ...prev,
      studySets: [newSet, ...prev.studySets],
      usage: {
        ...prev.usage,
        studySetsCreated: prev.usage.studySetsCreated + 1,
      },
    }));
    setSelectedSetId(newSet.id);
    // Section 7: Upgrade screen appears when 3rd study set of the month is used
    setScreen(shouldPromptUpgrade ? 'upgrade' : 'library');
  };

  // 4. Rate flashcard with FSRS
  const handleRateCard = (setId: string, cardId: string, rating: Rating) => {
    setState((prev) => {
      const nextSets = prev.studySets.map((set) => {
        if (set.id !== setId) return set;
        return {
          ...set,
          flashcards: set.flashcards.map((card) =>
            card.id === cardId ? rateFlashcard(card, rating) : card
          ),
        };
      });

      const updated: AppState = {
        ...prev,
        studySets: nextSets,
        profile: {
          ...prev.profile,
          points: prev.profile.points + POINTS_PER_CARD,
        },
        todayProgress: {
          ...prev.todayProgress,
          cardsReviewed: prev.todayProgress.cardsReviewed + 1,
        },
      };
      return applyDailyPlanCompletion(updated);
    });
  };

  // 5. Complete quiz
  const handleCompleteQuiz = (
    setId: string,
    topic: string,
    correctCount: number,
    totalCount: number
  ) => {
    setState((prev) => {
      const earned = correctCount * POINTS_PER_CORRECT_QUIZ;
      const attempt = {
        id: `qa_${Date.now()}`,
        workspaceId: activeWorkspace.id,
        setId,
        topic,
        correctCount,
        totalCount,
        completedAt: new Date().toISOString(),
      };
      const updatedSets = prev.studySets.map((s) =>
        s.id === setId ? { ...s, covered: true } : s
      );
      const updated: AppState = {
        ...prev,
        studySets: updatedSets,
        quizAttempts: [...prev.quizAttempts, attempt],
        profile: {
          ...prev.profile,
          points: prev.profile.points + earned,
        },
        todayProgress: {
          ...prev.todayProgress,
          quizzesCompleted: prev.todayProgress.quizzesCompleted + 1,
        },
      };
      return applyDailyPlanCompletion(updated);
    });
  };

  // 6. Report quiz question -> immediately removed from practice + anonymized server log
  const handleReportQuestion = (
    setId: string,
    questionId: string,
    excerpt: string,
    sourcePage: number
  ) => {
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.map((s) =>
        s.id === setId
          ? {
              ...s,
              quizQuestions: s.quizQuestions.map((q) =>
                q.id === questionId ? { ...q, reported: true } : q
              ),
            }
          : s
      ),
    }));
    fetch('/api/reports', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        kind: 'quiz_question',
        reason: 'Reported mistake by student',
        excerpt,
        sourcePage,
      }),
    }).catch(() => {});
  };

  // 7. Practice Exam handlers
  const handleConsumeExamQuota = () => {
    setState((prev) => ({
      ...prev,
      usage: {
        ...prev.usage,
        practiceExamsTaken: prev.usage.practiceExamsTaken + 1,
      },
    }));
  };

  const handleCompleteExam = (correctCount: number, totalCount: number) => {
    setState((prev) => ({
      ...prev,
      quizAttempts: [
        ...prev.quizAttempts,
        {
          id: `exam_${Date.now()}`,
          workspaceId: activeWorkspace.id,
          setId: workspaceSets[0]?.id ?? 'exam',
          topic: `${activeWorkspace.subject} Practice Exam`,
          correctCount,
          totalCount,
          completedAt: new Date().toISOString(),
          isPracticeExam: true,
        },
      ],
      profile: {
        ...prev.profile,
        points: prev.profile.points + POINTS_FOR_PRACTICE_EXAM,
      },
    }));
  };

  // 8. Tutor handlers
  const handleAppendTutorMessages = (newMessages: TutorMessage[], consumeQuota: boolean) => {
    setState((prev) => {
      const wsId = activeWorkspace.id;
      const existing = prev.tutorHistory[wsId] ?? [];
      return {
        ...prev,
        tutorHistory: {
          ...prev.tutorHistory,
          [wsId]: [...existing, ...newMessages],
        },
        usage: {
          ...prev.usage,
          tutorRepliesUsed: prev.usage.tutorRepliesUsed + (consumeQuota ? 1 : 0),
        },
      };
    });
  };

  const handleReportTutorReply = (messageId: string, excerpt: string) => {
    setState((prev) => {
      const wsId = activeWorkspace.id;
      return {
        ...prev,
        tutorHistory: {
          ...prev.tutorHistory,
          [wsId]: (prev.tutorHistory[wsId] ?? []).map((m) =>
            m.id === messageId ? { ...m, reported: true } : m
          ),
        },
      };
    });
    fetch('/api/reports', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        kind: 'tutor_reply',
        reason: 'Reported AI tutor reply',
        excerpt,
      }),
    }).catch(() => {});
  };

  const handleClaimRewardedBonus = () => {
    const todayKey = toDateKey();
    setState((prev) => ({
      ...prev,
      usage: {
        ...prev.usage,
        rewardedBonusDate: todayKey,
        rewardedBonusReplies: REWARDED_AD_BONUS_REPLIES,
      },
    }));
  };

  // 9. Library editing handlers
  const handleUpdateNote = (setId: string, note: NoteSection) => {
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.map((s) =>
        s.id === setId
          ? { ...s, notes: s.notes.map((n) => (n.id === note.id ? note : n)) }
          : s
      ),
    }));
  };

  const handleUpdateFlashcard = (setId: string, card: Flashcard) => {
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.map((s) =>
        s.id === setId
          ? { ...s, flashcards: s.flashcards.map((c) => (c.id === card.id ? card : c)) }
          : s
      ),
    }));
  };

  const handleDeleteFlashcard = (setId: string, cardId: string) => {
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.map((s) =>
        s.id === setId
          ? { ...s, flashcards: s.flashcards.filter((c) => c.id !== cardId) }
          : s
      ),
    }));
  };

  const handleAddFlashcard = (
    setId: string,
    front: string,
    back: string,
    sourcePage: number
  ) => {
    const targetSet = state.studySets.find((s) => s.id === setId);
    if (!targetSet) return;
    const card: Flashcard = {
      id: `custom_fc_${Date.now()}`,
      setId,
      topic: targetSet.title,
      front,
      back,
      sourcePage,
      supportingQuote: 'Added by student',
      stability: 0.4,
      difficulty: 5,
      reps: 0,
      lapses: 0,
      lastReviewAt: null,
      dueAt: new Date().toISOString(),
    };
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.map((s) =>
        s.id === setId ? { ...s, flashcards: [card, ...s.flashcards] } : s
      ),
    }));
  };

  const handleDeleteQuestion = (setId: string, questionId: string) => {
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.map((s) =>
        s.id === setId
          ? { ...s, quizQuestions: s.quizQuestions.filter((q) => q.id !== questionId) }
          : s
      ),
    }));
  };

  const handleToggleCovered = (setId: string) => {
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.map((s) =>
        s.id === setId ? { ...s, covered: !s.covered } : s
      ),
    }));
  };

  const handleDeleteSet = (setId: string) => {
    setState((prev) => ({
      ...prev,
      studySets: prev.studySets.filter((s) => s.id !== setId),
    }));
    if (selectedSetId === setId) {
      setSelectedSetId(null);
    }
  };

  // 10. Workspace, Goal, Subscription & Settings handlers
  const handleCreateWorkspace = (subject: string, examDate: string | null) => {
    const id = `ws_${Date.now()}`;
    setState((prev) => ({
      ...prev,
      workspaces: [
        ...prev.workspaces,
        {
          id,
          subject,
          examDate,
          dailyMinutes: activeWorkspace.dailyMinutes,
          createdAt: new Date().toISOString(),
        },
      ],
      activeWorkspaceId: id,
    }));
    setSelectedSetId(null);
  };

  const handleRecordExamResult = (
    actualScore: string,
    nextSubject: string,
    nextDate: string | null
  ) => {
    setState((prev) => ({
      ...prev,
      examResults: [
        {
          id: `er_${Date.now()}`,
          workspaceId: activeWorkspace.id,
          subject: activeWorkspace.subject,
          examDate: activeWorkspace.examDate ?? toDateKey(),
          predictedReadiness: readiness.overall,
          actualScore,
          recordedAt: new Date().toISOString(),
        },
        ...prev.examResults,
      ],
      workspaces: prev.workspaces.map((ws) =>
        ws.id === activeWorkspace.id
          ? {
              ...ws,
              subject: nextSubject || ws.subject,
              examDate: nextDate,
              examCompleted: !nextDate,
            }
          : ws
      ),
    }));
  };

  const handleActivatePlan = (plan: SubscriptionPlan) => {
    setState((prev) => ({
      ...prev,
      profile: {
        ...prev.profile,
        plan,
        planActivatedAt: new Date().toISOString(),
      },
    }));
  };

  const handleDeleteEverything = () => {
    clearAppState();
    const fresh = createInitialState(false);
    setState(fresh);
    setSelectedSetId(null);
    setScreen('welcome');
  };

  if (screen === 'welcome' || !state.profile.onboarded) {
    return <WelcomeScreen onComplete={handleCompleteOnboarding} />;
  }

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 flex flex-col">
      {/* Desktop 3-Zone Top Bar (Brand | 5 single-line nav links | 1 Primary CTA) */}
      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur-sm">
        <div className="mx-auto flex h-[52px] md:h-16 max-w-6xl items-center justify-between gap-8 px-4 sm:px-6">
          {/* Zone 1: Single-element brand wordmark */}
          <button
            type="button"
            onClick={() => navigate('today')}
            className="text-lg font-extrabold tracking-tight text-slate-900 whitespace-nowrap shrink-0 font-[var(--font-display)]"
          >
            ExamPace
          </button>

          {/* Zone 2: Desktop single-line nav links */}
          <nav
            aria-label="Primary navigation"
            className="hidden md:flex items-center gap-6 text-sm font-medium"
          >
            {NAV_ITEMS.map((item) => {
              const active =
                screen === item.id ||
                (item.id === 'library' && screen === 'notes') ||
                (item.id === 'today' &&
                  (screen === 'flashcards' || screen === 'quiz' || screen === 'practice_exam'));
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => navigate(item.id)}
                  className={`py-1.5 transition-colors whitespace-nowrap shrink-0 border-b-2 ${
                    active
                      ? 'accent-text border-current font-semibold'
                      : 'text-slate-600 border-transparent hover:text-slate-900'
                  }`}
                >
                  {item.label}
                </button>
              );
            })}
          </nav>

          {/* Zone 3: 1 Primary CTA */}
          <button
            type="button"
            onClick={() => navigate('new_set')}
            className="min-h-[38px] md:min-h-[40px] inline-flex items-center gap-1.5 rounded-xl accent-bg px-3.5 md:px-4 text-xs md:text-sm font-semibold text-white transition-colors whitespace-nowrap shrink-0"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            Add Material
          </button>
        </div>
      </header>

      {/* Main Content Workspace (padded bottom for mobile fixed tab bar) */}
      <main className="flex-1 mx-auto w-full max-w-6xl px-4 sm:px-6 py-6 sm:py-8 pb-24 md:pb-12">
        {screen === 'today' && (
          <TodayScreen
            profile={state.profile}
            workspaces={state.workspaces}
            activeWorkspace={activeWorkspace}
            sets={workspaceSets}
            readiness={readiness}
            dueCardsCount={dueSummary.totalDueCount}
            cappedOverflow={dueSummary.cappedOverflow}
            todayProgress={state.todayProgress}
            weakestTopic={weakestTopic}
            countdownTrigger={countdownTrigger}
            onDismissCountdownTrigger={(kind) =>
              setState((prev) => ({
                ...prev,
                profile: {
                  ...prev.profile,
                  thirtyDayPromptShown:
                    kind === '30_days' ? true : prev.profile.thirtyDayPromptShown,
                  fourteenDayPromptShown:
                    kind === '14_days' ? true : prev.profile.fourteenDayPromptShown,
                },
              }))
            }
            onSelectWorkspace={(wsId) => {
              setState((prev) => ({ ...prev, activeWorkspaceId: wsId }));
              setSelectedSetId(null);
            }}
            onRequestNewWorkspace={handleCreateWorkspace}
            onNavigate={navigate}
            onLoadSampleSet={handleLoadSampleSet}
            onRecordExamResult={handleRecordExamResult}
          />
        )}

        {screen === 'new_set' && (
          <NewStudySetScreen
            workspaceId={activeWorkspace.id}
            plan={state.profile.plan}
            usage={state.usage}
            onCreated={handleStudySetCreated}
            onLoadSample={handleLoadSampleSet}
            onOpenUpgrade={() => navigate('upgrade')}
            onCancel={() => navigate('today')}
          />
        )}

        {(screen === 'library' || screen === 'notes') && (
          <LibraryNotesScreen
            sets={workspaceSets}
            selectedSetId={selectedSetId}
            onSelectSet={setSelectedSetId}
            onOpenSource={openSource}
            onUpdateNote={handleUpdateNote}
            onUpdateFlashcard={handleUpdateFlashcard}
            onDeleteFlashcard={handleDeleteFlashcard}
            onAddFlashcard={handleAddFlashcard}
            onDeleteQuestion={handleDeleteQuestion}
            onToggleCovered={handleToggleCovered}
            onDeleteSet={handleDeleteSet}
            onNavigate={navigate}
          />
        )}

        {screen === 'flashcards' && (
          <FlashcardsScreen
            sets={workspaceSets}
            filterSetId={selectedSetId}
            cardStyle={state.profile.selectedCardStyle}
            plan={state.profile.plan}
            age={state.profile.age}
            onRateCard={handleRateCard}
            onOpenSource={openSource}
            onNavigate={navigate}
          />
        )}

        {screen === 'quiz' && (
          <QuizScreen
            sets={workspaceSets}
            selectedSetId={selectedSetId}
            plan={state.profile.plan}
            age={state.profile.age}
            showFirstQuizUpgradePrompt={!state.profile.firstQuizPromptShown}
            onDismissFirstQuizPrompt={() =>
              setState((prev) => ({
                ...prev,
                profile: { ...prev.profile, firstQuizPromptShown: true },
              }))
            }
            onReportQuestion={handleReportQuestion}
            onCompleteQuiz={handleCompleteQuiz}
            onAskTutorAboutQuestion={(prompt) => {
              setTutorPrefill(prompt);
              navigate('tutor');
            }}
            onOpenSource={openSource}
            onNavigate={navigate}
          />
        )}

        {screen === 'practice_exam' && (
          <PracticeExamScreen
            subject={activeWorkspace.subject}
            sets={workspaceSets}
            plan={state.profile.plan}
            usage={state.usage}
            onConsumeExamQuota={handleConsumeExamQuota}
            onCompleteExam={handleCompleteExam}
            onReportQuestion={handleReportQuestion}
            onOpenSource={openSource}
            onNavigate={navigate}
          />
        )}

        {screen === 'tutor' && (
          <TutorScreen
            subject={activeWorkspace.subject}
            sets={workspaceSets}
            messages={state.tutorHistory[activeWorkspace.id] ?? []}
            plan={state.profile.plan}
            usage={state.usage}
            prefillPrompt={tutorPrefill}
            onClearPrefill={() => setTutorPrefill(null)}
            onAppendMessages={handleAppendTutorMessages}
            onReportReply={handleReportTutorReply}
            onClaimRewardedBonus={handleClaimRewardedBonus}
            onOpenSource={(set, pageNum) => openSource(set, pageNum)}
            onNavigate={navigate}
          />
        )}

        {screen === 'plan' && (
          <PlanScreen
            profile={state.profile}
            workspace={activeWorkspace}
            sets={workspaceSets}
            attempts={workspaceAttempts}
            examResults={state.examResults}
            readiness={readiness}
            badges={badges}
            onUpdateWorkspaceGoal={(examDate, dailyMinutes) =>
              setState((prev) => ({
                ...prev,
                workspaces: prev.workspaces.map((ws) =>
                  ws.id === activeWorkspace.id ? { ...ws, examDate, dailyMinutes } : ws
                ),
              }))
            }
            onApproveExtraMissedMinutes={(approved) =>
              setState((prev) => ({
                ...prev,
                profile: { ...prev.profile, missedDayExtraMinutesApproved: approved },
              }))
            }
            onNavigate={navigate}
          />
        )}

        {screen === 'upgrade' && (
          <UpgradeScreen
            currentPlan={state.profile.plan}
            onActivatePlan={handleActivatePlan}
            onBack={() => navigate('today')}
          />
        )}

        {screen === 'settings' && (
          <SettingsScreen
            state={state}
            onUpdateReminder={(reminderEnabled, reminderTime) =>
              setState((prev) => ({
                ...prev,
                profile: { ...prev.profile, reminderEnabled, reminderTime },
              }))
            }
            onUpdateAppearance={(selectedTheme: ThemeId, selectedCardStyle: CardStyleId) =>
              setState((prev) => ({
                ...prev,
                profile: { ...prev.profile, selectedTheme, selectedCardStyle },
              }))
            }
            onDowngradeToFree={() => handleActivatePlan('free')}
            onDeleteEverything={handleDeleteEverything}
            onNavigate={navigate}
          />
        )}
      </main>

      {/* Mobile Fixed Bottom Navigation Bar (58px + 52px top = 110px = 13.0% of 844px < 15% cap) */}
      <nav
        aria-label="Mobile navigation"
        className="md:hidden fixed bottom-0 left-0 right-0 z-40 h-[58px] border-t border-slate-200 bg-white/95 backdrop-blur-md grid grid-cols-5 items-center"
      >
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active =
            screen === item.id ||
            (item.id === 'library' && screen === 'notes') ||
            (item.id === 'today' &&
              (screen === 'flashcards' || screen === 'quiz' || screen === 'practice_exam'));
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => navigate(item.id)}
              className={`min-h-[44px] flex flex-col items-center justify-center gap-0.5 transition-colors ${
                active ? 'accent-text font-semibold' : 'text-slate-500'
              }`}
            >
              <Icon className="h-5 w-5" aria-hidden="true" />
              <span className="text-[10px] tracking-tight leading-none">{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Source Page Viewer Drawer */}
      <SourceDrawer
        open={sourceDrawer.open}
        studySet={sourceDrawer.set}
        pageNumber={sourceDrawer.pageNumber}
        highlightQuote={sourceDrawer.quote}
        onClose={() => setSourceDrawer({ open: false, set: null, pageNumber: null })}
      />
    </div>
  );
}
