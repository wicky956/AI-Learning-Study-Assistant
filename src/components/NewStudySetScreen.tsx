import { useState } from 'react';
import {
  AlertCircle,
  Camera,
  FileText,
  Loader2,
  NotebookPen,
  Sparkles,
  Upload,
} from 'lucide-react';
import type { Flashcard, NoteSection, QuizQuestion, SourcePage, StudySet, SubscriptionPlan, UsageCounters } from '../types/study';
import {
  extractPdfPagesOnDevice,
  splitTypedNotesIntoPages,
  type ExtractedPdfResult,
} from '../utils/pdfExtractor';
import { getPlanLimits, getNextMonthResetDate } from '../utils/studyRules';

interface NewStudySetScreenProps {
  workspaceId: string;
  plan: SubscriptionPlan;
  usage: UsageCounters;
  onCreated: (studySet: StudySet) => void;
  onLoadSample: () => void;
  onOpenUpgrade: () => void;
  onCancel: () => void;
}

type InputTab = 'pdf' | 'photo' | 'notes';

export function NewStudySetScreen({
  workspaceId,
  plan,
  usage,
  onCreated,
  onLoadSample,
  onOpenUpgrade,
  onCancel,
}: NewStudySetScreenProps) {
  const [tab, setTab] = useState<InputTab>('pdf');
  const [title, setTitle] = useState('');
  const [includeNotes, setIncludeNotes] = useState(true);
  const [includeFlashcards, setIncludeFlashcards] = useState(true);
  const [includeQuiz, setIncludeQuiz] = useState(true);

  // PDF state
  const [pdfResult, setPdfResult] = useState<ExtractedPdfResult | null>(null);
  const [selectedChapterIdx, setSelectedChapterIdx] = useState(0);
  const [extractingPdf, setExtractingPdf] = useState(false);

  // Photo state
  const [photoPreviewUrl, setPhotoPreviewUrl] = useState<string | null>(null);
  const [photoBase64, setPhotoBase64] = useState<string | null>(null);
  const [photoMimeType, setPhotoMimeType] = useState<string>('image/jpeg');
  const [photoFileName, setPhotoFileName] = useState<string>('');

  // Typed notes state
  const [typedNotes, setTypedNotes] = useState('');

  // Generation state
  const [generating, setGenerating] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const limits = getPlanLimits(plan);
  const limitReached = usage.studySetsCreated >= limits.studySetsPerMonth;

  const handlePdfUpload = async (file: File | undefined) => {
    if (!file) return;
    setError(null);
    setExtractingPdf(true);
    setPdfResult(null);
    setSelectedChapterIdx(0);
    try {
      const result = await extractPdfPagesOnDevice(file);
      setPdfResult(result);
      if (!title.trim()) {
        setTitle(file.name.replace(/\.pdf$/i, '').replace(/[_-]+/g, ' '));
      }
    } catch {
      setError('Could not read that PDF file. Try another PDF or take a photo of the page instead.');
    } finally {
      setExtractingPdf(false);
    }
  };

  const handlePhotoUpload = (file: File | undefined) => {
    if (!file) return;
    setError(null);
    if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
      setError('Please pick a JPEG, PNG, or WebP photo.');
      return;
    }
    if (file.size > 6 * 1024 * 1024) {
      setError('Please choose a photo smaller than 6 MB.');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = String(reader.result || '');
      const base64 = dataUrl.split(',')[1] || '';
      setPhotoPreviewUrl(dataUrl);
      setPhotoBase64(base64);
      setPhotoMimeType(file.type);
      setPhotoFileName(file.name);
      if (!title.trim()) {
        setTitle(file.name.replace(/\.(png|jpe?g|webp)$/i, '').replace(/[_-]+/g, ' '));
      }
    };
    reader.readAsDataURL(file);
  };

  const handleGenerate = async () => {
    setError(null);

    if (limitReached) {
      onOpenUpgrade();
      return;
    }

    if (!includeNotes && !includeFlashcards && !includeQuiz) {
      setError('Select at least one output (Short notes, Flashcards, or Quiz).');
      return;
    }

    let payload: Record<string, unknown> = {
      title: title.trim() || 'Study Set',
      sourceType: tab,
      includeNotes,
      includeFlashcards,
      includeQuiz,
    };
    let sourceName = 'Typed Notes';
    let pageRangeLabel = 'Page 1';

    if (tab === 'pdf') {
      if (!pdfResult) {
        setError('Please choose a PDF file first.');
        return;
      }
      if (pdfResult.isUnreadable) {
        setError('This PDF has no selectable text. Switch to Photo of a page instead.');
        return;
      }
      const chapter = pdfResult.chapters[selectedChapterIdx] ?? pdfResult.chapters[0];
      const selectedPages = pdfResult.pages.filter(
        (p) => p.pageNumber >= chapter.startPage && p.pageNumber <= chapter.endPage && p.text.length >= 15
      );
      if (selectedPages.length === 0) {
        setError('The chosen page range has no readable text. Try another part or take a photo.');
        return;
      }
      payload = { ...payload, pages: selectedPages };
      sourceName = pdfResult.fileName;
      pageRangeLabel = `Pages ${chapter.startPage}–${chapter.endPage}`;
    } else if (tab === 'photo') {
      if (!photoBase64) {
        setError('Please upload or take a photo of a textbook or notebook page.');
        return;
      }
      payload = {
        ...payload,
        imageBase64: photoBase64,
        imageMimeType: photoMimeType,
      };
      sourceName = photoFileName || 'Page Photo';
      pageRangeLabel = 'Page 1 (Photo)';
    } else {
      const pages = splitTypedNotesIntoPages(typedNotes);
      if (pages.length === 0 || typedNotes.trim().length < 40) {
        setError('Please paste or type at least a short paragraph of study notes (40+ characters).');
        return;
      }
      payload = { ...payload, pages };
      sourceName = 'Typed Notes';
      pageRangeLabel = pages.length === 1 ? 'Page 1' : `Pages 1–${pages.length}`;
    }

    setGenerating(true);
    try {
      const res = await fetch('/api/study-sets/generate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data?.error || 'Could not generate study set.');
      }

      const setId = `set_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      const nowIso = new Date().toISOString();
      const setTitle = String(data.title || title.trim() || 'Study Set');
      const pages: SourcePage[] = Array.isArray(data.pages) ? data.pages : [];

      const notes: NoteSection[] = (data.notes || []).map(
        (n: { heading: string; bullets: string[]; sourcePage: number }, idx: number) => ({
          id: `${setId}_n_${idx + 1}`,
          heading: n.heading,
          bullets: n.bullets,
          sourcePage: n.sourcePage,
        })
      );

      const flashcards: Flashcard[] = (data.flashcards || []).map(
        (
          fc: { front: string; back: string; sourcePage: number; supportingQuote: string },
          idx: number
        ) => ({
          id: `${setId}_fc_${idx + 1}`,
          setId,
          topic: setTitle,
          front: fc.front,
          back: fc.back,
          sourcePage: fc.sourcePage,
          supportingQuote: fc.supportingQuote,
          stability: 0.4,
          difficulty: 5,
          reps: 0,
          lapses: 0,
          lastReviewAt: null,
          dueAt: nowIso,
        })
      );

      const quizQuestions: QuizQuestion[] = (data.quizQuestions || []).map(
        (
          q: {
            question: string;
            choices: [string, string, string, string];
            correctIndex: number;
            explanation: string;
            sourcePage: number;
            supportingQuote: string;
          },
          idx: number
        ) => ({
          id: `${setId}_q_${idx + 1}`,
          setId,
          topic: setTitle,
          question: q.question,
          choices: q.choices,
          correctIndex: q.correctIndex,
          explanation: q.explanation,
          sourcePage: q.sourcePage,
          supportingQuote: q.supportingQuote,
        })
      );

      onCreated({
        id: setId,
        workspaceId,
        title: setTitle,
        sourceType: tab,
        sourceName,
        pageRangeLabel,
        createdAt: nowIso,
        pages,
        notes,
        flashcards,
        quizQuestions,
        covered: false,
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Something went wrong while creating the study set.');
    } finally {
      setGenerating(false);
    }
  };

  return (
    <div className="max-w-3xl mx-auto space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="text-xs text-slate-500 font-mono tabular-nums">
            Monthly sets used: {usage.studySetsCreated} / {limits.studySetsPerMonth} · Resets{' '}
            {getNextMonthResetDate()}
          </p>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
            New study set
          </h1>
        </div>
        <button
          type="button"
          onClick={onCancel}
          className="min-h-[44px] rounded-xl border border-slate-200 bg-white px-4 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          Back
        </button>
      </div>

      {limitReached ? (
        <div className="rounded-2xl border border-amber-200 bg-amber-50 p-6 space-y-3">
          <h2 className="text-lg font-bold text-slate-900">
            Monthly study set limit reached ({limits.studySetsPerMonth}/{limits.studySetsPerMonth})
          </h2>
          <p className="text-sm text-slate-700">
            Reviewing your existing cards and quizzes is always unlimited and offline. Upgrade to
            Exam Pass ($19.99 for 3 months) for 20 new study sets each month, or wait until{' '}
            {getNextMonthResetDate()}.
          </p>
          <div className="pt-1 flex flex-wrap gap-3">
            <button
              type="button"
              onClick={onOpenUpgrade}
              className="min-h-[44px] rounded-xl accent-bg px-5 text-sm font-semibold text-white"
            >
              Upgrade to Exam Pass
            </button>
            <button
              type="button"
              onClick={onLoadSample}
              className="min-h-[44px] rounded-xl border border-slate-300 bg-white px-4 text-sm font-medium text-slate-800"
            >
              Load offline sample chapter
            </button>
          </div>
        </div>
      ) : (
        <div className="rounded-2xl border border-slate-200 bg-white p-6 space-y-6">
          {/* Source Type Segmented Tabs */}
          <div
            className="grid grid-cols-3 gap-1 rounded-xl bg-slate-100 p-1"
            role="tablist"
            aria-label="Material source type"
          >
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'pdf'}
              onClick={() => {
                setTab('pdf');
                setError(null);
              }}
              className={`min-h-[44px] inline-flex items-center justify-center gap-2 rounded-lg px-3 text-xs sm:text-sm font-medium transition-colors whitespace-nowrap ${
                tab === 'pdf'
                  ? 'bg-white text-slate-900 shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <FileText className="h-4 w-4 shrink-0" aria-hidden="true" />
              PDF file
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'photo'}
              onClick={() => {
                setTab('photo');
                setError(null);
              }}
              className={`min-h-[44px] inline-flex items-center justify-center gap-2 rounded-lg px-3 text-xs sm:text-sm font-medium transition-colors whitespace-nowrap ${
                tab === 'photo'
                  ? 'bg-white text-slate-900 shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <Camera className="h-4 w-4 shrink-0" aria-hidden="true" />
              Photo
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={tab === 'notes'}
              onClick={() => {
                setTab('notes');
                setError(null);
              }}
              className={`min-h-[44px] inline-flex items-center justify-center gap-2 rounded-lg px-3 text-xs sm:text-sm font-medium transition-colors whitespace-nowrap ${
                tab === 'notes'
                  ? 'bg-white text-slate-900 shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <NotebookPen className="h-4 w-4 shrink-0" aria-hidden="true" />
              Typed notes
            </button>
          </div>

          {/* Topic Title */}
          <div>
            <label htmlFor="set-title-input" className="block text-sm font-medium text-slate-900">
              Topic or chapter title
            </label>
            <input
              id="set-title-input"
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g., Chapter 4 — Enzymes and Thermodynamics"
              className="mt-1.5 w-full min-h-[44px] rounded-xl border border-slate-300 px-3.5 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
          </div>

          {/* Tab 1: PDF Upload */}
          {tab === 'pdf' && (
            <div className="space-y-4">
              <label className="flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-300 bg-slate-50 px-6 py-8 text-center cursor-pointer hover:bg-slate-100/70 transition-colors">
                <Upload className="h-6 w-6 text-slate-500" aria-hidden="true" />
                <span className="mt-2 text-sm font-semibold text-slate-900">
                  {pdfResult ? pdfResult.fileName : 'Choose a PDF with selectable text'}
                </span>
                <span className="mt-1 text-xs text-slate-500">
                  Text and page numbers are read locally on your device. Original file is never uploaded.
                </span>
                <input
                  type="file"
                  accept="application/pdf"
                  className="sr-only"
                  onChange={(e) => handlePdfUpload(e.target.files?.[0])}
                />
              </label>

              {extractingPdf && (
                <div className="flex items-center gap-2 text-sm text-slate-600">
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                  Reading pages on device…
                </div>
              )}

              {pdfResult && pdfResult.isUnreadable && (
                <div
                  role="alert"
                  className="rounded-xl border border-amber-200 bg-amber-50 p-4 flex items-start justify-between gap-4"
                >
                  <div className="flex items-start gap-3">
                    <AlertCircle className="h-5 w-5 shrink-0 text-amber-700 mt-0.5" aria-hidden="true" />
                    <div className="text-sm text-amber-950">
                      <p className="font-semibold">Unreadable PDF detected</p>
                      <p className="mt-0.5 text-xs text-amber-900">
                        This PDF looks like scanned images without selectable text. Take or upload a
                        photo of the page instead.
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => setTab('photo')}
                    className="min-h-[40px] rounded-lg bg-amber-700 px-3 text-xs font-semibold text-white whitespace-nowrap shrink-0"
                  >
                    Use photo instead
                  </button>
                </div>
              )}

              {pdfResult && !pdfResult.isUnreadable && (
                <div className="space-y-3">
                  <div className="flex items-center justify-between text-xs text-slate-600">
                    <span>
                      Found <strong className="text-slate-900 font-mono tabular-nums">{pdfResult.readablePageCount}</strong> readable pages out of{' '}
                      <span className="font-mono tabular-nums">{pdfResult.totalPages}</span>
                    </span>
                    <span>Up to 20 pages per set</span>
                  </div>

                  {pdfResult.chapters.length > 1 && (
                    <div>
                      <label htmlFor="chapter-select" className="block text-sm font-medium text-slate-900">
                        Choose which part to convert (max 20 pages)
                      </label>
                      <select
                        id="chapter-select"
                        value={selectedChapterIdx}
                        onChange={(e) => setSelectedChapterIdx(Number(e.target.value))}
                        className="mt-1.5 w-full min-h-[44px] rounded-xl border border-slate-300 bg-white px-3.5 text-sm text-slate-900"
                      >
                        {pdfResult.chapters.map((ch, idx) => (
                          <option key={ch.label} value={idx}>
                            {ch.label}
                          </option>
                        ))}
                      </select>
                    </div>
                  )}
                </div>
              )}
            </div>
          )}

          {/* Tab 2: Photo of a Page */}
          {tab === 'photo' && (
            <div className="space-y-4">
              <label className="flex flex-col items-center justify-center rounded-xl border border-dashed border-slate-300 bg-slate-50 px-6 py-8 text-center cursor-pointer hover:bg-slate-100/70 transition-colors">
                <Camera className="h-6 w-6 text-slate-500" aria-hidden="true" />
                <span className="mt-2 text-sm font-semibold text-slate-900">
                  {photoFileName || 'Take or upload a photo of a textbook or notebook page'}
                </span>
                <span className="mt-1 text-xs text-slate-500">
                  PNG, JPG, or WebP up to 6 MB. Clear lighting improves accuracy.
                </span>
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  capture="environment"
                  className="sr-only"
                  onChange={(e) => handlePhotoUpload(e.target.files?.[0])}
                />
              </label>

              {photoPreviewUrl && (
                <div className="rounded-xl border border-slate-200 p-3 bg-slate-50">
                  <img
                    src={photoPreviewUrl}
                    alt="Uploaded study page preview"
                    className="max-h-60 mx-auto rounded-lg object-contain"
                  />
                </div>
              )}
            </div>
          )}

          {/* Tab 3: Typed Notes */}
          {tab === 'notes' && (
            <div>
              <label htmlFor="typed-notes-area" className="block text-sm font-medium text-slate-900">
                Paste or type your lecture notes
              </label>
              <textarea
                id="typed-notes-area"
                rows={8}
                value={typedNotes}
                onChange={(e) => setTypedNotes(e.target.value)}
                placeholder="Paste your lecture summary or textbook notes here. Optional: separate pages with --- Page 2 --- to keep exact page citations."
                className="mt-1.5 w-full rounded-xl border border-slate-300 p-3.5 text-sm leading-relaxed text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              <p className="mt-1 text-xs text-slate-500">
                The AI uses only the text you paste here. Any unsupported question is removed automatically.
              </p>
            </div>
          )}

          {/* Choose outputs */}
          <div>
            <p className="text-sm font-medium text-slate-900">Outputs to include</p>
            <div className="mt-2.5 flex flex-wrap gap-4">
              <label className="inline-flex items-center gap-2 text-sm text-slate-800 cursor-pointer min-h-[40px]">
                <input
                  type="checkbox"
                  checked={includeNotes}
                  onChange={(e) => setIncludeNotes(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-300"
                />
                Short notes
              </label>
              <label className="inline-flex items-center gap-2 text-sm text-slate-800 cursor-pointer min-h-[40px]">
                <input
                  type="checkbox"
                  checked={includeFlashcards}
                  onChange={(e) => setIncludeFlashcards(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-300"
                />
                Flashcards (up to 30)
              </label>
              <label className="inline-flex items-center gap-2 text-sm text-slate-800 cursor-pointer min-h-[40px]">
                <input
                  type="checkbox"
                  checked={includeQuiz}
                  onChange={(e) => setIncludeQuiz(e.target.checked)}
                  className="h-4 w-4 rounded border-slate-300"
                />
                Quiz questions (up to 20)
              </label>
            </div>
          </div>

          {error && (
            <div
              role="alert"
              className="rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800"
            >
              {error}
            </div>
          )}

          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pt-2 border-t border-slate-100">
            <button
              type="button"
              onClick={onLoadSample}
              disabled={generating}
              className="min-h-[44px] text-sm font-medium text-slate-600 hover:text-slate-900 text-left"
            >
              Or load sample Biology chapter (instant, 0 quota used)
            </button>

            <button
              type="button"
              onClick={handleGenerate}
              disabled={generating || extractingPdf}
              className="min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl accent-bg px-6 text-sm font-semibold text-white disabled:opacity-60 whitespace-nowrap"
            >
              {generating ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                  Building grounded set…
                </>
              ) : (
                <>
                  <Sparkles className="h-4 w-4" aria-hidden="true" />
                  Create study set
                </>
              )}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
