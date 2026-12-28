import { X, BookOpen } from 'lucide-react';
import type { StudySet } from '../types/study';

interface SourceDrawerProps {
  open: boolean;
  studySet: StudySet | null;
  pageNumber: number | null;
  highlightQuote?: string;
  onClose: () => void;
}

export function SourceDrawer({
  open,
  studySet,
  pageNumber,
  highlightQuote,
  onClose,
}: SourceDrawerProps) {
  if (!open || !studySet || pageNumber === null) return null;

  const page = studySet.pages.find((p) => p.pageNumber === pageNumber) ?? studySet.pages[0];

  return (
    <div
      className="fixed inset-0 z-50 flex justify-end bg-slate-900/40 backdrop-blur-[2px]"
      role="dialog"
      aria-modal="true"
      aria-label={`Source material Page ${pageNumber}`}
    >
      <button
        type="button"
        aria-label="Close source viewer backdrop"
        className="flex-1 cursor-default"
        onClick={onClose}
      />
      <div className="relative flex h-full w-full max-w-lg flex-col bg-white shadow-xl border-l border-slate-200">
        <div className="flex items-center justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="min-w-0">
            <div className="flex items-center gap-2 text-xs text-slate-500">
              <BookOpen className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{studySet.sourceName}</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono tabular-nums text-slate-700">Page {pageNumber}</span>
            </div>
            <h2 className="mt-0.5 truncate text-base font-semibold text-slate-900">
              {studySet.title}
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close source viewer"
            className="flex min-h-[44px] min-w-[44px] items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 hover:text-slate-900 transition-colors"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto px-6 py-6 space-y-6">
          {highlightQuote && (
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-4">
              <p className="text-xs font-medium text-slate-500">Supporting passage</p>
              <p className="mt-1.5 text-sm leading-relaxed text-slate-900">
                &ldquo;{highlightQuote}&rdquo;
              </p>
            </div>
          )}

          <div>
            <p className="text-xs font-medium text-slate-500 font-mono tabular-nums">
              Extracted text · Page {page?.pageNumber ?? pageNumber}
            </p>
            <p className="mt-3 whitespace-pre-wrap text-[15px] leading-relaxed text-slate-800">
              {page?.text || 'Source page text is not available for this page.'}
            </p>
          </div>
        </div>

        <div className="border-t border-slate-200 px-6 py-4">
          <p className="text-xs text-slate-500">
            Stored privately on your device. Original files are never shared publicly.
          </p>
        </div>
      </div>
    </div>
  );
}
