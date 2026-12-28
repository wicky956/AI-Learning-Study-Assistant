import { useState } from 'react';
import {
  BookOpen,
  CheckCircle2,
  ClipboardCheck,
  Edit3,
  Layers,
  Plus,
  Trash2,
} from 'lucide-react';
import type { Flashcard, NoteSection, QuizQuestion, ScreenId, StudySet } from '../types/study';

interface LibraryNotesScreenProps {
  sets: StudySet[];
  selectedSetId: string | null;
  onSelectSet: (setId: string) => void;
  onOpenSource: (set: StudySet, pageNumber: number, quote?: string) => void;
  onUpdateNote: (setId: string, note: NoteSection) => void;
  onUpdateFlashcard: (setId: string, card: Flashcard) => void;
  onDeleteFlashcard: (setId: string, cardId: string) => void;
  onAddFlashcard: (setId: string, front: string, back: string, sourcePage: number) => void;
  onDeleteQuestion: (setId: string, questionId: string) => void;
  onToggleCovered: (setId: string) => void;
  onDeleteSet: (setId: string) => void;
  onNavigate: (screen: ScreenId, setId?: string) => void;
}

type DetailTab = 'notes' | 'flashcards' | 'quiz';

export function LibraryNotesScreen({
  sets,
  selectedSetId,
  onSelectSet,
  onOpenSource,
  onUpdateNote,
  onUpdateFlashcard,
  onDeleteFlashcard,
  onAddFlashcard,
  onDeleteQuestion,
  onToggleCovered,
  onDeleteSet,
  onNavigate,
}: LibraryNotesScreenProps) {
  const activeSet = sets.find((s) => s.id === selectedSetId) ?? sets[0] ?? null;
  const [detailTab, setDetailTab] = useState<DetailTab>('notes');

  // Inline note editing
  const [editingNoteId, setEditingNoteId] = useState<string | null>(null);
  const [editNoteHeading, setEditNoteHeading] = useState('');
  const [editNoteBullets, setEditNoteBullets] = useState('');

  // Inline card editing
  const [editingCardId, setEditingCardId] = useState<string | null>(null);
  const [editCardFront, setEditCardFront] = useState('');
  const [editCardBack, setEditCardBack] = useState('');

  // Add own card
  const [showAddCard, setShowAddCard] = useState(false);
  const [newCardFront, setNewCardFront] = useState('');
  const [newCardBack, setNewCardBack] = useState('');
  const [newCardPage, setNewCardPage] = useState(1);

  if (sets.length === 0) {
    return (
      <div className="rounded-2xl border border-slate-200 bg-white p-10 text-center max-w-2xl mx-auto">
        <h1 className="text-xl font-bold text-slate-900">Your study library is empty</h1>
        <p className="mt-2 text-sm text-slate-600">
          Add a PDF, photo of a textbook page, or typed notes to generate short notes, flashcards, and quizzes.
        </p>
        <button
          type="button"
          onClick={() => onNavigate('new_set')}
          className="mt-6 min-h-[48px] inline-flex items-center gap-2 rounded-xl accent-bg px-5 text-sm font-semibold text-white"
        >
          <Plus className="h-4 w-4" aria-hidden="true" />
          Add study material
        </button>
      </div>
    );
  }

  const startEditNote = (note: NoteSection) => {
    setEditingNoteId(note.id);
    setEditNoteHeading(note.heading);
    setEditNoteBullets(note.bullets.join('\n'));
  };

  const saveNote = (note: NoteSection) => {
    if (!activeSet) return;
    const bullets = editNoteBullets
      .split('\n')
      .map((l) => l.trim())
      .filter(Boolean);
    onUpdateNote(activeSet.id, {
      ...note,
      heading: editNoteHeading.trim() || note.heading,
      bullets: bullets.length > 0 ? bullets : note.bullets,
    });
    setEditingNoteId(null);
  };

  const startEditCard = (card: Flashcard) => {
    setEditingCardId(card.id);
    setEditCardFront(card.front);
    setEditCardBack(card.back);
  };

  const saveCard = (card: Flashcard) => {
    if (!activeSet) return;
    onUpdateFlashcard(activeSet.id, {
      ...card,
      front: editCardFront.trim() || card.front,
      back: editCardBack.trim() || card.back,
    });
    setEditingCardId(null);
  };

  const handleCreateCard = (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeSet || !newCardFront.trim() || !newCardBack.trim()) return;
    onAddFlashcard(activeSet.id, newCardFront.trim(), newCardBack.trim(), newCardPage);
    setNewCardFront('');
    setNewCardBack('');
    setShowAddCard(false);
  };

  const visibleQuizQuestions: QuizQuestion[] = activeSet
    ? activeSet.quizQuestions.filter((q) => !q.reported)
    : [];

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      {/* Left Set Selector List (4 cols) */}
      <aside className="lg:col-span-4 space-y-4">
        <div className="flex items-center justify-between">
          <h1 className="text-xl font-bold text-slate-900">Study sets</h1>
          <button
            type="button"
            onClick={() => onNavigate('new_set')}
            className="min-h-[40px] inline-flex items-center gap-1.5 rounded-xl accent-bg px-3.5 text-xs font-semibold text-white whitespace-nowrap"
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            New set
          </button>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white divide-y divide-slate-100 overflow-hidden">
          {sets.map((set) => {
            const isSelected = activeSet?.id === set.id;
            const activeQCount = set.quizQuestions.filter((q) => !q.reported).length;
            return (
              <button
                key={set.id}
                type="button"
                onClick={() => onSelectSet(set.id)}
                className={`w-full text-left px-4 py-4 transition-colors ${
                  isSelected ? 'accent-soft' : 'hover:bg-slate-50'
                }`}
              >
                <div className="flex items-start justify-between gap-2">
                  <p className="text-sm font-semibold text-slate-900">{set.title}</p>
                  {set.covered && (
                    <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600 mt-0.5" aria-label="Topic covered" />
                  )}
                </div>
                <p className="mt-1 text-xs text-slate-500 font-mono tabular-nums">
                  {set.pageRangeLabel} · {set.flashcards.length} cards · {activeQCount} quiz
                </p>
              </button>
            );
          })}
        </div>
      </aside>

      {/* Right Active Set Reader & Editor (8 cols) */}
      {activeSet && (
        <section className="lg:col-span-8 space-y-5">
          <div className="rounded-2xl border border-slate-200 bg-white p-6">
            <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-4">
              <div>
                <p className="text-xs text-slate-500 font-mono tabular-nums">
                  {activeSet.sourceName} · {activeSet.pageRangeLabel} · Works offline
                </p>
                <h2 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
                  {activeSet.title}
                </h2>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => onToggleCovered(activeSet.id)}
                  className={`min-h-[40px] inline-flex items-center gap-1.5 rounded-xl border px-3 text-xs font-semibold transition-colors whitespace-nowrap ${
                    activeSet.covered
                      ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                      : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                  }`}
                >
                  <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                  {activeSet.covered ? 'Covered' : 'Mark covered'}
                </button>
                <button
                  type="button"
                  onClick={() => onDeleteSet(activeSet.id)}
                  aria-label={`Delete study set ${activeSet.title}`}
                  className="min-h-[40px] min-w-[40px] inline-flex items-center justify-center rounded-xl border border-slate-200 text-slate-500 hover:bg-red-50 hover:text-red-700 hover:border-red-200 transition-colors"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>

            {/* Quick launch practice */}
            <div className="mt-5 flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => onNavigate('flashcards', activeSet.id)}
                className="min-h-[44px] inline-flex items-center gap-2 rounded-xl accent-bg px-4 text-sm font-semibold text-white whitespace-nowrap"
              >
                <Layers className="h-4 w-4" aria-hidden="true" />
                Review cards ({activeSet.flashcards.length})
              </button>
              <button
                type="button"
                onClick={() => onNavigate('quiz', activeSet.id)}
                className="min-h-[44px] inline-flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 text-sm font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap"
              >
                <ClipboardCheck className="h-4 w-4" aria-hidden="true" />
                Take quiz ({visibleQuizQuestions.length})
              </button>
            </div>

            {/* Detail Tabs */}
            <div
              className="mt-6 grid grid-cols-3 gap-1 rounded-xl bg-slate-100 p-1"
              role="tablist"
              aria-label="Study set content"
            >
              <button
                type="button"
                role="tab"
                aria-selected={detailTab === 'notes'}
                onClick={() => setDetailTab('notes')}
                className={`min-h-[40px] rounded-lg text-xs sm:text-sm font-medium transition-colors whitespace-nowrap ${
                  detailTab === 'notes' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600'
                }`}
              >
                Short notes ({activeSet.notes.length})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={detailTab === 'flashcards'}
                onClick={() => setDetailTab('flashcards')}
                className={`min-h-[40px] rounded-lg text-xs sm:text-sm font-medium transition-colors whitespace-nowrap ${
                  detailTab === 'flashcards' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600'
                }`}
              >
                Flashcards ({activeSet.flashcards.length})
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={detailTab === 'quiz'}
                onClick={() => setDetailTab('quiz')}
                className={`min-h-[40px] rounded-lg text-xs sm:text-sm font-medium transition-colors whitespace-nowrap ${
                  detailTab === 'quiz' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600'
                }`}
              >
                Quiz ({visibleQuizQuestions.length})
              </button>
            </div>
          </div>

          {/* Short Notes Tab */}
          {detailTab === 'notes' && (
            <div className="space-y-4">
              {activeSet.notes.length === 0 ? (
                <div className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-600">
                  No short notes were included in this set.
                </div>
              ) : (
                activeSet.notes.map((note, idx) => (
                  <article
                    key={note.id}
                    className="rounded-2xl border border-slate-200 bg-white p-6"
                  >
                    {editingNoteId === note.id ? (
                      <div className="space-y-3">
                        <input
                          type="text"
                          value={editNoteHeading}
                          onChange={(e) => setEditNoteHeading(e.target.value)}
                          className="w-full min-h-[40px] rounded-lg border border-slate-300 px-3 text-sm font-semibold text-slate-900"
                        />
                        <textarea
                          rows={4}
                          value={editNoteBullets}
                          onChange={(e) => setEditNoteBullets(e.target.value)}
                          className="w-full rounded-lg border border-slate-300 p-3 text-sm text-slate-800"
                        />
                        <div className="flex gap-2">
                          <button
                            type="button"
                            onClick={() => saveNote(note)}
                            className="min-h-[40px] rounded-lg accent-bg px-4 text-xs font-semibold text-white"
                          >
                            Save note
                          </button>
                          <button
                            type="button"
                            onClick={() => setEditingNoteId(null)}
                            className="min-h-[40px] rounded-lg border border-slate-200 px-4 text-xs font-medium text-slate-700"
                          >
                            Cancel
                          </button>
                        </div>
                      </div>
                    ) : (
                      <>
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <h3 className="text-base font-bold text-slate-900">
                            {String(idx + 1).padStart(2, '0')}. {note.heading}
                          </h3>
                          <div className="flex items-center gap-3 text-xs">
                            <button
                              type="button"
                              onClick={() => onOpenSource(activeSet, note.sourcePage)}
                              className="inline-flex items-center gap-1 font-mono tabular-nums accent-text hover:underline"
                            >
                              <BookOpen className="h-3.5 w-3.5" aria-hidden="true" />
                              Page {note.sourcePage}
                            </button>
                            <button
                              type="button"
                              onClick={() => startEditNote(note)}
                              aria-label={`Edit note ${note.heading}`}
                              className="inline-flex items-center gap-1 text-slate-500 hover:text-slate-900"
                            >
                              <Edit3 className="h-3.5 w-3.5" aria-hidden="true" />
                              Edit
                            </button>
                          </div>
                        </div>
                        <ul className="mt-3 space-y-2 text-[15px] leading-relaxed text-slate-700 list-disc pl-5">
                          {note.bullets.map((bullet, bIdx) => (
                            <li key={bIdx}>{bullet}</li>
                          ))}
                        </ul>
                      </>
                    )}
                  </article>
                ))
              )}
            </div>
          )}

          {/* Flashcards Editor Tab */}
          {detailTab === 'flashcards' && (
            <div className="space-y-4">
              <div className="flex items-center justify-between">
                <p className="text-xs text-slate-500">
                  Correct or delete any card, or add your own custom card to this set.
                </p>
                <button
                  type="button"
                  onClick={() => setShowAddCard((v) => !v)}
                  className="min-h-[40px] inline-flex items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 text-xs font-semibold text-slate-800 hover:bg-slate-50 whitespace-nowrap"
                >
                  <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                  Add own card
                </button>
              </div>

              {showAddCard && (
                <form
                  onSubmit={handleCreateCard}
                  className="rounded-2xl border border-slate-200 bg-white p-5 space-y-3"
                >
                  <p className="text-sm font-semibold text-slate-900">New flashcard</p>
                  <input
                    type="text"
                    required
                    value={newCardFront}
                    onChange={(e) => setNewCardFront(e.target.value)}
                    placeholder="Front (prompt or question)"
                    className="w-full min-h-[44px] rounded-xl border border-slate-300 px-3.5 text-sm"
                  />
                  <textarea
                    rows={2}
                    required
                    value={newCardBack}
                    onChange={(e) => setNewCardBack(e.target.value)}
                    placeholder="Back (concise answer)"
                    className="w-full rounded-xl border border-slate-300 p-3 text-sm"
                  />
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <label className="inline-flex items-center gap-2 text-xs text-slate-600">
                      Source page
                      <input
                        type="number"
                        min={1}
                        value={newCardPage}
                        onChange={(e) => setNewCardPage(Math.max(1, Number(e.target.value) || 1))}
                        className="w-20 min-h-[36px] rounded-lg border border-slate-300 px-2.5 text-xs font-mono tabular-nums"
                      />
                    </label>
                    <div className="flex gap-2">
                      <button
                        type="submit"
                        className="min-h-[40px] rounded-xl accent-bg px-4 text-xs font-semibold text-white"
                      >
                        Save card
                      </button>
                      <button
                        type="button"
                        onClick={() => setShowAddCard(false)}
                        className="min-h-[40px] rounded-xl border border-slate-200 px-4 text-xs font-medium text-slate-700"
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                </form>
              )}

              <div className="rounded-2xl border border-slate-200 bg-white divide-y divide-slate-100">
                {activeSet.flashcards.map((card) => (
                  <div key={card.id} className="p-5">
                    {editingCardId === card.id ? (
                      <div className="space-y-3">
                        <input
                          type="text"
                          value={editCardFront}
                          onChange={(e) => setEditCardFront(e.target.value)}
                          className="w-full min-h-[40px] rounded-lg border border-slate-300 px-3 text-sm"
                        />
                        <textarea
                          rows={2}
                          value={editCardBack}
                          onChange={(e) => setEditCardBack(e.target.value)}
                          className="w-full rounded-lg border border-slate-300 p-3 text-sm"
                        />
                        <div className="flex gap-2">
                          <button
                            type="button"
                            onClick={() => saveCard(card)}
                            className="min-h-[40px] rounded-lg accent-bg px-4 text-xs font-semibold text-white"
                          >
                            Save changes
                          </button>
                          <button
                            type="button"
                            onClick={() => setEditingCardId(null)}
                            className="min-h-[40px] rounded-lg border border-slate-200 px-4 text-xs font-medium text-slate-700"
                          >
                            Cancel
                          </button>
                        </div>
                      </div>
                    ) : (
                      <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-4">
                        <div className="space-y-1.5 flex-1">
                          <p className="text-sm font-semibold text-slate-900">{card.front}</p>
                          <p className="text-sm text-slate-600">{card.back}</p>
                          <div className="pt-1 flex items-center gap-2 text-xs text-slate-500 font-mono tabular-nums">
                            <button
                              type="button"
                              onClick={() =>
                                onOpenSource(activeSet, card.sourcePage, card.supportingQuote)
                              }
                              className="accent-text hover:underline"
                            >
                              Page {card.sourcePage}
                            </button>
                            <span aria-hidden="true">·</span>
                            <span>{card.reps} reviews</span>
                          </div>
                        </div>
                        <div className="flex items-center gap-2 shrink-0">
                          <button
                            type="button"
                            onClick={() => startEditCard(card)}
                            aria-label={`Edit card ${card.front}`}
                            className="min-h-[40px] min-w-[40px] inline-flex items-center justify-center rounded-lg border border-slate-200 text-slate-600 hover:bg-slate-50"
                          >
                            <Edit3 className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => onDeleteFlashcard(activeSet.id, card.id)}
                            aria-label={`Delete card ${card.front}`}
                            className="min-h-[40px] min-w-[40px] inline-flex items-center justify-center rounded-lg border border-slate-200 text-slate-500 hover:bg-red-50 hover:text-red-700"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Quiz Questions Manager Tab */}
          {detailTab === 'quiz' && (
            <div className="rounded-2xl border border-slate-200 bg-white divide-y divide-slate-100">
              {visibleQuizQuestions.map((q, idx) => (
                <div key={q.id} className="p-5 flex flex-col sm:flex-row sm:items-start justify-between gap-4">
                  <div className="space-y-1.5 flex-1">
                    <p className="text-xs font-mono tabular-nums text-slate-500">
                      Question {idx + 1} ·{' '}
                      <button
                        type="button"
                        onClick={() => onOpenSource(activeSet, q.sourcePage, q.supportingQuote)}
                        className="accent-text hover:underline"
                      >
                        Page {q.sourcePage}
                      </button>
                    </p>
                    <p className="text-sm font-semibold text-slate-900">{q.question}</p>
                    <p className="text-xs text-emerald-700 font-medium">
                      Correct: {q.choices[q.correctIndex]}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => onDeleteQuestion(activeSet.id, q.id)}
                    aria-label={`Delete question ${idx + 1}`}
                    className="min-h-[40px] min-w-[40px] inline-flex items-center justify-center rounded-lg border border-slate-200 text-slate-500 hover:bg-red-50 hover:text-red-700 shrink-0"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>
      )}
    </div>
  );
}
