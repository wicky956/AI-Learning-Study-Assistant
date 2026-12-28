import 'dotenv/config';
import express from 'express';
import path from 'path';
import { fileURLToPath } from 'url';
import { GoogleGenAI } from '@google/genai';
import {
  CRISIS_SUPPORT_RESPONSE,
  detectCrisisIntent,
  filterGroundedItems,
} from './src/utils/passageSearch.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT) || 3000;
const MODEL_NAME = 'gemini-helium';

function getAiClient(): GoogleGenAI {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) {
    throw new Error('GEMINI_API_KEY is not configured on the server.');
  }
  return new GoogleGenAI({
    apiKey,
    httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
  });
}

interface IncomingPage {
  pageNumber: number;
  text: string;
}

interface GroundedQuizCandidate {
  topic?: string;
  question?: string;
  choices?: string[];
  correctIndex?: number;
  explanation?: string;
  sourcePage?: number;
  supportingQuote?: string;
}

interface AnonymizedReport {
  id: string;
  kind: 'quiz_question' | 'tutor_reply';
  reason: string;
  excerpt: string;
  sourcePage?: number;
  createdAt: string;
}

const anonymizedReports: AnonymizedReport[] = [];

const ALLOWED_IMAGE_MIMES = new Set(['image/jpeg', 'image/png', 'image/webp']);

async function runWithRetry<T>(fn: () => Promise<T>, retries = 2): Promise<T> {
  let lastError: unknown;
  for (let attempt = 0; attempt <= retries; attempt++) {
    try {
      return await fn();
    } catch (err) {
      lastError = err;
      const msg = err instanceof Error ? err.message : String(err);
      // Do not retry non-transient client/auth errors
      if (/400|401|403|404|INVALID_ARGUMENT|PERMISSION_DENIED|API_KEY_INVALID/i.test(msg)) {
        throw err;
      }
      if (attempt < retries) {
        await new Promise((r) => setTimeout(r, 400 * (attempt + 1)));
      }
    }
  }
  throw lastError;
}

function formatApiError(err: unknown): { status: number; message: string } {
  const raw = err instanceof Error ? err.message : String(err);
  if (/GEMINI_API_KEY is not configured/i.test(raw)) {
    return {
      status: 503,
      message: 'AI generation is temporarily unavailable because the server API key is not configured.',
    };
  }
  if (/429|RESOURCE_EXHAUSTED/i.test(raw)) {
    return {
      status: 429,
      message: 'The AI service is busy right now. Please wait a moment and try again.',
    };
  }
  if (/403|PERMISSION_DENIED|API_KEY_INVALID/i.test(raw)) {
    return {
      status: 502,
      message: 'AI service authentication failed. Please check the API key in Settings > Secrets.',
    };
  }
  return {
    status: 500,
    message: 'Could not complete the AI request. Please try again.',
  };
}

async function createServer() {
  const app = express();
  app.use(express.json({ limit: '10mb' }));

  app.get('/api/health', (_req, res) => {
    res.json({ ok: true });
  });

  // 1. Generate grounded Study Set from PDF text, typed notes, or photo of a page
  app.post('/api/study-sets/generate', async (req, res) => {
    try {
      const {
        title,
        sourceType,
        pages,
        imageBase64,
        imageMimeType,
        includeNotes = true,
        includeFlashcards = true,
        includeQuiz = true,
      } = req.body ?? {};

      const cleanTitle =
        typeof title === 'string' && title.trim().length > 0
          ? title.trim().slice(0, 120)
          : 'Untitled Study Set';

      if (sourceType === 'photo') {
        if (
          typeof imageBase64 !== 'string' ||
          imageBase64.length < 20 ||
          imageBase64.length > 8_000_000 ||
          !ALLOWED_IMAGE_MIMES.has(String(imageMimeType))
        ) {
          return res.status(400).json({ error: 'Please upload a valid PNG, JPEG, or WebP photo under 6 MB.' });
        }

        const ai = getAiClient();
        const schema = {
          type: 'object',
          properties: {
            extractedPageText: {
              type: 'string',
              description: 'Accurate plain-text transcription of the study page in the photo.',
            },
            topicTitle: { type: 'string' },
            notes: {
              type: 'array',
              items: {
                type: 'object',
                properties: {
                  heading: { type: 'string' },
                  bullets: { type: 'array', items: { type: 'string' } },
                  sourcePage: { type: 'integer' },
                },
                required: ['heading', 'bullets', 'sourcePage'],
              },
            },
            flashcards: {
              type: 'array',
              items: {
                type: 'object',
                properties: {
                  front: { type: 'string' },
                  back: { type: 'string' },
                  sourcePage: { type: 'integer' },
                  supportingQuote: { type: 'string' },
                },
                required: ['front', 'back', 'sourcePage', 'supportingQuote'],
              },
            },
            quizQuestions: {
              type: 'array',
              items: {
                type: 'object',
                properties: {
                  question: { type: 'string' },
                  choices: { type: 'array', items: { type: 'string' } },
                  correctIndex: { type: 'integer' },
                  explanation: { type: 'string' },
                  sourcePage: { type: 'integer' },
                  supportingQuote: { type: 'string' },
                },
                required: [
                  'question',
                  'choices',
                  'correctIndex',
                  'explanation',
                  'sourcePage',
                  'supportingQuote',
                ],
              },
            },
          },
          required: ['extractedPageText', 'topicTitle', 'notes', 'flashcards', 'quizQuestions'],
        };

        const promptText =
          `Read this photo of a study page carefully as Page 1. ` +
          `Use ONLY facts visible in this image. Do NOT add outside facts. ` +
          `1) Transcribe the readable text into extractedPageText. ` +
          `2) ${includeNotes ? 'Create 2–4 concise short note sections with bullet points (sourcePage: 1).' : 'Return empty notes array.'} ` +
          `3) ${includeFlashcards ? 'Create 8–12 high-value flashcards with sourcePage: 1 and a verbatim supportingQuote from the page.' : 'Return empty flashcards array.'} ` +
          `4) ${includeQuiz ? 'Create 6–10 multiple-choice quiz questions (exactly 4 choices each, correctIndex 0-3, concise explanation, sourcePage: 1, verbatim supportingQuote).' : 'Return empty quizQuestions array.'}`;

        const interaction = await runWithRetry(() =>
          ai.interactions.create({
            model: MODEL_NAME,
            system_instruction:
              'You are a strict, accurate study set generator. Only use information present in the provided student photo. Never invent facts not shown on the page.',
            input: [
              {
                type: 'image',
                mime_type: String(imageMimeType),
                data: imageBase64,
              },
              {
                type: 'text',
                text: promptText,
              },
            ],
            response_format: {
              type: 'text',
              mime_type: 'application/json',
              schema,
            },
            generation_config: { thinking_level: 'low' },
            store: false,
          })
        );

        const parsed = JSON.parse(interaction.output_text?.trim() || '{}');
        const extractedText = String(parsed.extractedPageText || '').trim();
        if (extractedText.length < 15) {
          return res.status(422).json({
            error: 'Could not read enough study text from that photo. Try a clearer, well-lit photo.',
          });
        }

        const validPages = [1];
        const filteredCards = filterGroundedItems(parsed.flashcards || [], validPages);
        const filteredQuiz = filterGroundedItems(
          (parsed.quizQuestions || []) as GroundedQuizCandidate[],
          validPages
        ).filter(
          (q) =>
            Array.isArray(q.choices) &&
            q.choices.length === 4 &&
            typeof q.correctIndex === 'number' &&
            q.correctIndex >= 0 &&
            q.correctIndex <= 3
        );

        return res.json({
          title: parsed.topicTitle?.trim() || cleanTitle,
          pages: [{ pageNumber: 1, text: extractedText }],
          notes: Array.isArray(parsed.notes) ? parsed.notes : [],
          flashcards: filteredCards,
          quizQuestions: filteredQuiz,
        });
      }

      // PDF text or typed notes path
      if (!Array.isArray(pages) || pages.length === 0) {
        return res.status(400).json({ error: 'Please supply at least one page of study material.' });
      }
      if (pages.length > 20) {
        return res.status(400).json({
          error: 'Each study set covers up to 20 pages. Please pick a chapter or page range of 20 pages or fewer.',
        });
      }

      const sanitizedPages: IncomingPage[] = pages
        .map((p: unknown, idx: number) => {
          const obj = p as { pageNumber?: unknown; text?: unknown };
          const pageNum = Number(obj?.pageNumber) || idx + 1;
          const text = typeof obj?.text === 'string' ? obj.text.trim().slice(0, 4500) : '';
          return { pageNumber: pageNum, text };
        })
        .filter((p) => p.text.length >= 15);

      if (sanitizedPages.length === 0) {
        return res.status(422).json({
          error: 'No readable study text was found in the selected pages.',
        });
      }

      const validPageNumbers = sanitizedPages.map((p) => p.pageNumber);
      const targetCards = Math.min(30, Math.max(8, sanitizedPages.length * 4));
      const targetQuestions = Math.min(20, Math.max(8, sanitizedPages.length * 3));

      const corpus = sanitizedPages
        .map((p) => `--- PAGE ${p.pageNumber} ---\n${p.text}`)
        .join('\n\n');

      const schema = {
        type: 'object',
        properties: {
          topicTitle: { type: 'string' },
          notes: {
            type: 'array',
            items: {
              type: 'object',
              properties: {
                heading: { type: 'string' },
                bullets: { type: 'array', items: { type: 'string' } },
                sourcePage: { type: 'integer' },
              },
              required: ['heading', 'bullets', 'sourcePage'],
            },
          },
          flashcards: {
            type: 'array',
            items: {
              type: 'object',
              properties: {
                front: { type: 'string' },
                back: { type: 'string' },
                sourcePage: { type: 'integer' },
                supportingQuote: { type: 'string' },
              },
              required: ['front', 'back', 'sourcePage', 'supportingQuote'],
            },
          },
          quizQuestions: {
            type: 'array',
            items: {
              type: 'object',
              properties: {
                question: { type: 'string' },
                choices: { type: 'array', items: { type: 'string' } },
                correctIndex: { type: 'integer' },
                explanation: { type: 'string' },
                sourcePage: { type: 'integer' },
                supportingQuote: { type: 'string' },
              },
              required: [
                'question',
                'choices',
                'correctIndex',
                'explanation',
                'sourcePage',
                'supportingQuote',
              ],
            },
          },
        },
        required: ['topicTitle', 'notes', 'flashcards', 'quizQuestions'],
      };

      const ai = getAiClient();
      const interaction = await runWithRetry(() =>
        ai.interactions.create({
          model: MODEL_NAME,
          system_instruction:
            'You create study sets strictly grounded in the student material provided. ' +
            'Rules: (1) Use ONLY facts stated in the provided pages. Never add outside knowledge. ' +
            '(2) Every note section, flashcard, and quiz question MUST cite the exact integer sourcePage from the provided page headers. ' +
            '(3) Every flashcard and quiz question MUST include a short supportingQuote copied directly from that page. ' +
            '(4) Quiz questions must have exactly 4 plausible choices and a clear explanation referencing the source page.',
          input:
            `Study Set Title: ${cleanTitle}\n` +
            `Available page numbers: ${validPageNumbers.join(', ')}\n` +
            `Generate:\n` +
            `- ${includeNotes ? '3 to 6 concise Short Notes sections with bullet summaries' : 'empty notes array'}\n` +
            `- ${includeFlashcards ? `about ${targetCards} flashcards (up to 30)` : 'empty flashcards array'}\n` +
            `- ${includeQuiz ? `about ${targetQuestions} multiple-choice quiz questions (up to 20, exactly 4 choices each)` : 'empty quizQuestions array'}\n\n` +
            `STUDENT MATERIAL:\n${corpus}`,
          response_format: {
            type: 'text',
            mime_type: 'application/json',
            schema,
          },
          generation_config: { thinking_level: 'low' },
          store: false,
        })
      );

      const parsed = JSON.parse(interaction.output_text?.trim() || '{}');
      const filteredCards = filterGroundedItems(parsed.flashcards || [], validPageNumbers);
      const filteredQuiz = filterGroundedItems(
        (parsed.quizQuestions || []) as GroundedQuizCandidate[],
        validPageNumbers
      ).filter(
        (q) =>
          Array.isArray(q.choices) &&
          q.choices.length === 4 &&
          typeof q.correctIndex === 'number' &&
          q.correctIndex >= 0 &&
          q.correctIndex <= 3
      );

      const validPageSet = new Set(validPageNumbers);
      const filteredNotes = Array.isArray(parsed.notes)
        ? parsed.notes.filter(
            (n: { heading?: string; bullets?: string[]; sourcePage?: number }) =>
              n &&
              typeof n.heading === 'string' &&
              Array.isArray(n.bullets) &&
              n.bullets.length > 0 &&
              typeof n.sourcePage === 'number' &&
              validPageSet.has(n.sourcePage)
          )
        : [];

      return res.json({
        title: cleanTitle !== 'Untitled Study Set' ? cleanTitle : parsed.topicTitle?.trim() || cleanTitle,
        pages: sanitizedPages,
        notes: filteredNotes,
        flashcards: filteredCards,
        quizQuestions: filteredQuiz,
      });
    } catch (err) {
      const formatted = formatApiError(err);
      return res.status(formatted.status).json({ error: formatted.message });
    }
  });

  // 2. Generate additional grounded Practice Exam questions (up to 40 total)
  app.post('/api/practice-exams/generate', async (req, res) => {
    try {
      const { subject, pages, neededCount = 20 } = req.body ?? {};
      if (!Array.isArray(pages) || pages.length === 0) {
        return res.status(400).json({ error: 'Add study material before creating a practice exam.' });
      }
      const sanitizedPages: IncomingPage[] = pages
        .slice(0, 20)
        .map((p: { pageNumber?: number; text?: string }, i: number) => ({
          pageNumber: Number(p?.pageNumber) || i + 1,
          text: String(p?.text || '').trim().slice(0, 3200),
        }))
        .filter((p) => p.text.length >= 15);

      const validPageNumbers = sanitizedPages.map((p) => p.pageNumber);
      const count = Math.max(5, Math.min(40, Number(neededCount) || 20));
      const corpus = sanitizedPages.map((p) => `--- PAGE ${p.pageNumber} ---\n${p.text}`).join('\n\n');

      const schema = {
        type: 'object',
        properties: {
          questions: {
            type: 'array',
            items: {
              type: 'object',
              properties: {
                topic: { type: 'string' },
                question: { type: 'string' },
                choices: { type: 'array', items: { type: 'string' } },
                correctIndex: { type: 'integer' },
                explanation: { type: 'string' },
                sourcePage: { type: 'integer' },
                supportingQuote: { type: 'string' },
              },
              required: [
                'topic',
                'question',
                'choices',
                'correctIndex',
                'explanation',
                'sourcePage',
                'supportingQuote',
              ],
            },
          },
        },
        required: ['questions'],
      };

      const ai = getAiClient();
      const interaction = await runWithRetry(() =>
        ai.interactions.create({
          model: MODEL_NAME,
          system_instruction:
            'You write rigorous university-level multiple-choice practice exam questions grounded strictly in the provided student notes. ' +
            'Every question MUST have exactly 4 choices, a valid sourcePage from the provided pages, and a short supportingQuote from that page.',
          input:
            `Subject: ${String(subject || 'Study Material').slice(0, 80)}\n` +
            `Create ${count} distinct, exam-ready multiple-choice questions covering key concepts across these pages:\n\n${corpus}`,
          response_format: {
            type: 'text',
            mime_type: 'application/json',
            schema,
          },
          generation_config: { thinking_level: 'low' },
          store: false,
        })
      );

      const parsed = JSON.parse(interaction.output_text?.trim() || '{}');
      const filtered = filterGroundedItems(
        (parsed.questions || []) as GroundedQuizCandidate[],
        validPageNumbers
      ).filter(
        (q) =>
          Array.isArray(q.choices) &&
          q.choices.length === 4 &&
          typeof q.correctIndex === 'number' &&
          q.correctIndex >= 0 &&
          q.correctIndex <= 3
      );

      return res.json({ questions: filtered });
    } catch (err) {
      const formatted = formatApiError(err);
      return res.status(formatted.status).json({ error: formatted.message });
    }
  });

  // 3. Grounded Step-by-Step AI Tutor (last 8 messages only + crisis safety guardrail)
  app.post('/api/tutor/chat', async (req, res) => {
    try {
      const { question, mode = 'default', history = [], passages = [], subject = 'Study' } =
        req.body ?? {};

      if (typeof question !== 'string' || question.trim().length === 0) {
        return res.status(400).json({ error: 'Please type a question for your tutor.' });
      }
      const cleanQuestion = question.trim().slice(0, 1000);

      // Section 5 Safety Rule: fixed caring reply for self-harm or danger, never an AI call
      if (detectCrisisIntent(cleanQuestion)) {
        return res.json({
          reply: CRISIS_SUPPORT_RESPONSE,
          citedPages: [],
          isSafetyResponse: true,
        });
      }

      // Cost control: send only last 8 messages
      const recentHistory = Array.isArray(history)
        ? history
            .slice(-8)
            .filter(
              (m: { role?: string; text?: string }) =>
                (m?.role === 'user' || m?.role === 'assistant') && typeof m?.text === 'string'
            )
            .map((m: { role: string; text: string }) => ({
              role: m.role,
              text: m.text.slice(0, 800),
            }))
        : [];

      const safePassages = Array.isArray(passages)
        ? passages.slice(0, 4).map((p: { pageNumber?: number; setTitle?: string; text?: string }) => ({
            pageNumber: Number(p?.pageNumber) || 1,
            setTitle: String(p?.setTitle || '').slice(0, 80),
            text: String(p?.text || '').slice(0, 1400),
          }))
        : [];

      if (safePassages.length === 0) {
        return res.json({
          reply:
            "I don't see any study material loaded for this topic yet. Add a PDF, photo, or typed notes first so I can guide you using your own pages.",
          citedPages: [],
          isSafetyResponse: false,
        });
      }

      const modeDirective =
        mode === 'simpler'
          ? 'Explain in much simpler, everyday words with short sentences.'
          : mode === 'example'
          ? 'Give a concrete step-by-step example grounded directly in the supplied pages.'
          : mode === 'quiz_me'
          ? 'Ask the student one focused check-understanding question from their supplied material and wait for their answer before revealing the solution.'
          : 'Guide the student step-by-step with a brief hint or question before giving the full answer.';

      const passageContext = safePassages
        .map((p) => `[${p.setTitle} — Page ${p.pageNumber}]\n${p.text}`)
        .join('\n\n');

      const historyText =
        recentHistory.length > 0
          ? recentHistory
              .map((m) => `${m.role === 'user' ? 'Student' : 'Tutor'}: ${m.text}`)
              .join('\n')
          : 'No prior messages.';

      const ai = getAiClient();
      const interaction = await runWithRetry(() =>
        ai.interactions.create({
          model: MODEL_NAME,
          system_instruction:
            `You are ExamPace Tutor for ${String(subject).slice(0, 80)}. ` +
            'STRICT RULES:\n' +
            '1. Base your answer ONLY on the provided student passages. Always cite the page number in the form (Page X).\n' +
            '2. If the supplied passages do not cover the student question, say clearly: "Your current study material does not cover this yet." Do not invent outside facts.\n' +
            '3. Never complete graded homework directly; guide the student step-by-step.\n' +
            '4. Keep responses concise (under 180 words), clear, and encouraging.\n' +
            `5. Mode instruction: ${modeDirective}`,
          input:
            `SUPPLIED STUDENT PASSAGES:\n${passageContext}\n\n` +
            `RECENT CONVERSATION (max 8 messages):\n${historyText}\n\n` +
            `STUDENT QUESTION:\n${cleanQuestion}`,
          generation_config: { thinking_level: 'low' },
          store: false,
        })
      );

      const replyText =
        interaction.output_text?.trim() ||
        'Your current study material does not cover this clearly. Try adding the relevant pages.';

      // Extract cited page numbers from reply
      const citedMatches = Array.from(replyText.matchAll(/\bPage\s+(\d+)\b/gi)).map((m) =>
        Number(m[1])
      );
      const validSet = new Set(safePassages.map((p) => p.pageNumber));
      const citedPages = Array.from(new Set(citedMatches.filter((n) => validSet.has(n))));

      return res.json({
        reply: replyText,
        citedPages,
        isSafetyResponse: false,
      });
    } catch (err) {
      const formatted = formatApiError(err);
      return res.status(formatted.status).json({ error: formatted.message });
    }
  });

  // 4. Anonymized question / AI reply report (no student name stored, Section 8)
  app.post('/api/reports', (req, res) => {
    const { kind, reason, excerpt, sourcePage } = req.body ?? {};
    if (kind !== 'quiz_question' && kind !== 'tutor_reply') {
      return res.status(400).json({ error: 'Invalid report type.' });
    }
    const report: AnonymizedReport = {
      id: `rep_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      kind,
      reason: typeof reason === 'string' ? reason.trim().slice(0, 240) : 'Reported by student',
      excerpt: typeof excerpt === 'string' ? excerpt.trim().slice(0, 400) : '',
      sourcePage: typeof sourcePage === 'number' ? sourcePage : undefined,
      createdAt: new Date().toISOString(),
    };
    anonymizedReports.push(report);
    if (anonymizedReports.length > 500) {
      anonymizedReports.shift();
    }
    return res.json({ ok: true, id: report.id });
  });

  if (process.env.NODE_ENV !== 'production') {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`ExamPace server running on http://localhost:${PORT}`);
  });
}

createServer().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
