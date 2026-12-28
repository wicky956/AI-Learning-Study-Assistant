import * as pdfjsLib from 'pdfjs-dist';
import pdfWorkerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';
import type { SourcePage } from '../types/study';

pdfjsLib.GlobalWorkerOptions.workerSrc = pdfWorkerUrl;

export interface ExtractedPdfResult {
  fileName: string;
  totalPages: number;
  pages: SourcePage[];
  readablePageCount: number;
  isUnreadable: boolean;
  chapters: Array<{ label: string; startPage: number; endPage: number }>;
}

/**
 * Extracts text and exact page numbers from a PDF directly on the student's device.
 * The original PDF file never leaves the browser.
 */
export async function extractPdfPagesOnDevice(file: File): Promise<ExtractedPdfResult> {
  const arrayBuffer = await file.arrayBuffer();
  const loadingTask = pdfjsLib.getDocument({ data: arrayBuffer });
  const pdf = await loadingTask.promise;
  const totalPages = pdf.numPages;

  const pages: SourcePage[] = [];
  let readablePageCount = 0;

  for (let i = 1; i <= totalPages; i++) {
    const page = await pdf.getPage(i);
    const content = await page.getTextContent();
    const strings = content.items
      .map((item) => ('str' in item ? item.str : ''))
      .filter(Boolean);
    const text = strings.join(' ').replace(/\s+/g, ' ').trim();
    if (text.length >= 20) {
      readablePageCount += 1;
    }
    pages.push({ pageNumber: i, text });
  }

  // Split long PDFs into chapters of up to 20 pages each (Section 5 rule)
  const chapters: Array<{ label: string; startPage: number; endPage: number }> = [];
  const chunkSize = 20;
  for (let start = 1; start <= totalPages; start += chunkSize) {
    const end = Math.min(totalPages, start + chunkSize - 1);
    const partIndex = Math.floor((start - 1) / chunkSize) + 1;
    chapters.push({
      label:
        totalPages <= chunkSize
          ? `Full document (Pages 1–${totalPages})`
          : `Part ${partIndex} (Pages ${start}–${end})`,
      startPage: start,
      endPage: end,
    });
  }

  return {
    fileName: file.name,
    totalPages,
    pages,
    readablePageCount,
    isUnreadable: readablePageCount === 0,
    chapters,
  };
}

/**
 * Splits pasted/typed notes into logical source pages (either by explicit
 * "--- Page N ---" markers or roughly 1,600 characters per page).
 */
export function splitTypedNotesIntoPages(rawText: string): SourcePage[] {
  const trimmed = rawText.trim();
  if (!trimmed) return [];

  const explicitSplit = trimmed.split(/\n?\s*---+\s*page\s+(\d+)\s*---+\s*\n?/i);
  if (explicitSplit.length > 2) {
    const pages: SourcePage[] = [];
    for (let i = 1; i < explicitSplit.length; i += 2) {
      const pageNumber = Number(explicitSplit[i]) || pages.length + 1;
      const text = (explicitSplit[i + 1] || '').trim();
      if (text.length > 0) {
        pages.push({ pageNumber, text });
      }
    }
    if (pages.length > 0) return pages.slice(0, 20);
  }

  const paragraphs = trimmed.split(/\n{2,}/);
  const pages: SourcePage[] = [];
  let buffer = '';
  for (const para of paragraphs) {
    if (buffer.length + para.length > 1600 && buffer.length > 0) {
      pages.push({ pageNumber: pages.length + 1, text: buffer.trim() });
      buffer = para;
    } else {
      buffer = buffer ? `${buffer}\n\n${para}` : para;
    }
  }
  if (buffer.trim()) {
    pages.push({ pageNumber: pages.length + 1, text: buffer.trim() });
  }
  return pages.slice(0, 20);
}
