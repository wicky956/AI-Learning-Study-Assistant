import type { SourcePage } from '../types/study';

export interface RankedPassage {
  pageNumber: number;
  setTitle: string;
  text: string;
  score: number;
}

const STOP_WORDS = new Set([
  'the', 'is', 'at', 'which', 'on', 'and', 'a', 'an', 'to', 'of', 'in', 'for',
  'with', 'by', 'as', 'it', 'that', 'this', 'from', 'or', 'be', 'are', 'was',
  'were', 'what', 'how', 'why', 'when', 'where', 'can', 'you', 'explain', 'me',
  'about', 'does', 'do', 'did', 'into', 'than', 'then', 'their', 'they', 'have',
  'has', 'had', 'not', 'but', 'if', 'so', 'more', 'most', 'very', 'just',
]);

function tokenize(text: string): string[] {
  return text
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter((word) => word.length >= 2 && !STOP_WORDS.has(word));
}

/**
 * On-device word search over the student's pages so the AI Tutor only receives
 * the top relevant passages (controls token cost & grounds answers in student material).
 */
export function searchRelevantPassages(
  query: string,
  sources: Array<{ setTitle: string; pages: SourcePage[] }>,
  maxPassages = 4
): RankedPassage[] {
  const queryTokens = tokenize(query);
  const candidates: RankedPassage[] = [];

  for (const source of sources) {
    for (const page of source.pages) {
      const pageTokens = tokenize(page.text);
      if (pageTokens.length === 0) continue;

      const freq = new Map<string, number>();
      for (const token of pageTokens) {
        freq.set(token, (freq.get(token) ?? 0) + 1);
      }

      let score = 0;
      for (const qToken of queryTokens) {
        const exact = freq.get(qToken) ?? 0;
        if (exact > 0) {
          score += 2 + Math.min(exact, 4) * 0.5;
        } else {
          // Prefix match for plurals/stemming (e.g. "enzyme" vs "enzymes")
          for (const [token, count] of freq.entries()) {
            if (token.startsWith(qToken) || qToken.startsWith(token)) {
              score += 1 + Math.min(count, 3) * 0.25;
              break;
            }
          }
        }
      }

      if (score > 0 || queryTokens.length === 0) {
        candidates.push({
          pageNumber: page.pageNumber,
          setTitle: source.setTitle,
          text: page.text.slice(0, 1400),
          score: score || 0.1,
        });
      }
    }
  }

  return candidates.sort((a, b) => b.score - a.score).slice(0, maxPassages);
}

const CRISIS_PATTERNS: RegExp[] = [
  /\b(kill\s+myself|end\s+my\s+life|want\s+to\s+die|wanna\s+die|suicid(e|al)|hurt\s+myself|self[\s-]?harm|cut\s+myself|overdose)\b/i,
  /\b(no\s+reason\s+to\s+live|better\s+off\s+dead|ending\s+it\s+all)\b/i,
];

export const CRISIS_SUPPORT_RESPONSE =
  "It sounds like you're going through a really hard time right now, and your safety matters more than any exam or study session. I'm an automated study tool and can't give you the support you deserve, so please reach out to someone who can help right away:\n\n" +
  "• United States & Canada: Call or text 988 (Suicide & Crisis Lifeline, free and 24/7)\n" +
  "• United Kingdom: Call 111 (NHS mental health) or 116 123 (Samaritans)\n" +
  "• Australia: Call 13 11 14 (Lifeline)\n" +
  "• Immediate danger: Call your local emergency number (911, 999, or 000) or reach out to a trusted friend, family member, or campus counselor.";

/**
 * Checks messages for self-harm or immediate danger before calling the AI model.
 */
export function detectCrisisIntent(message: string): boolean {
  return CRISIS_PATTERNS.some((pattern) => pattern.test(message));
}

/**
 * Removes any AI-generated card or question that lacks a valid source page
 * or a supporting quote grounded in the supplied material (Section 5 rule).
 */
export function filterGroundedItems<T extends { sourcePage?: number; supportingQuote?: string }>(
  items: T[],
  validPageNumbers: number[]
): T[] {
  const validPages = new Set(validPageNumbers);
  return items.filter((item) => {
    if (typeof item.sourcePage !== 'number' || !validPages.has(item.sourcePage)) {
      return false;
    }
    if (!item.supportingQuote || item.supportingQuote.trim().length < 8) {
      return false;
    }
    return true;
  });
}
