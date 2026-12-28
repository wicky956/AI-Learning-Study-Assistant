import { useState } from 'react';
import { Calendar, Clock, BookOpen, ShieldAlert, ArrowRight } from 'lucide-react';
import { evaluateAgePolicy, toDateKey } from '../utils/studyRules';

interface WelcomeScreenProps {
  onComplete: (config: {
    subject: string;
    examDate: string | null;
    dailyMinutes: number;
    age: number;
    loadSample: boolean;
  }) => void;
}

const PRESET_SUBJECTS = [
  'Biology 101',
  'Organic Chemistry',
  'Microeconomics',
  'World History',
  'Computer Science',
  'Psychology',
];

const MINUTE_OPTIONS = [10, 15, 20, 25, 30];

export function WelcomeScreen({ onComplete }: WelcomeScreenProps) {
  const defaultExam = new Date(Date.now() + 21 * 86400000);
  const [subject, setSubject] = useState('Biology 101');
  const [noExamDate, setNoExamDate] = useState(false);
  const [examDate, setExamDate] = useState(toDateKey(defaultExam));
  const [dailyMinutes, setDailyMinutes] = useState(20);
  const [ageInput, setAgeInput] = useState('');
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [underAgeBlocked, setUnderAgeBlocked] = useState(false);

  const handleSubmit = (loadSample: boolean) => {
    setErrorMessage(null);
    setUnderAgeBlocked(false);

    const trimmedSubject = subject.trim();
    if (!trimmedSubject) {
      setErrorMessage('Please enter or pick a subject you are studying.');
      return;
    }

    const parsedAge = Number(ageInput);
    if (!ageInput.trim() || !Number.isInteger(parsedAge) || parsedAge < 1 || parsedAge > 110) {
      setErrorMessage('Please enter your age in years to continue.');
      return;
    }

    const agePolicy = evaluateAgePolicy(parsedAge);
    if (!agePolicy.allowed) {
      setUnderAgeBlocked(true);
      return;
    }

    if (!noExamDate && !examDate) {
      setErrorMessage('Choose an exam date, or select "Study without a fixed exam date".');
      return;
    }

    onComplete({
      subject: trimmedSubject,
      examDate: noExamDate ? null : examDate,
      dailyMinutes,
      age: parsedAge,
      loadSample,
    });
  };

  return (
    <div className="min-h-screen bg-slate-50 px-4 py-8 sm:px-6 lg:px-8 flex items-center justify-center">
      <div className="w-full max-w-5xl grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 items-start">
        {/* Left editorial intro */}
        <div className="lg:col-span-5 space-y-6 lg:pt-6">
          <div>
            <p className="text-sm font-semibold tracking-tight accent-text">ExamPace</p>
            <h1 className="mt-3 text-3xl sm:text-4xl font-bold tracking-tight text-slate-900 leading-[1.12]">
              Add your material and know what to study today.
            </h1>
            <p className="mt-4 text-[15px] leading-relaxed text-slate-600">
              Turn your own lecture PDFs, textbook photos, and notes into one focused daily plan of
              spaced-repetition flashcards, source-cited quizzes, and step-by-step tutoring up to exam day.
            </p>
          </div>

          <div className="border-t border-slate-200 pt-6 space-y-4">
            <div>
              <p className="text-sm font-semibold text-slate-900">Built around your exam date</p>
              <p className="mt-1 text-sm text-slate-600">
                New topics spread evenly across your calendar, with the final 20% of days reserved for review.
              </p>
            </div>
            <div>
              <p className="text-sm font-semibold text-slate-900">Grounded in your exact pages</p>
              <p className="mt-1 text-sm text-slate-600">
                Every card, quiz explanation, and tutor hint names the source page so you can verify answers fast.
              </p>
            </div>
            <div>
              <p className="text-sm font-semibold text-slate-900">Private and offline-ready</p>
              <p className="mt-1 text-sm text-slate-600">
                No account needed. Once a study set is created, unlimited card and quiz review works offline.
              </p>
            </div>
          </div>
        </div>

        {/* Right setup card */}
        <div className="lg:col-span-7 rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
          <h2 className="text-xl font-bold text-slate-900">Set your study goal</h2>
          <p className="mt-1 text-sm text-slate-600">
            Takes 30 seconds. You can adjust dates or minutes any time.
          </p>

          <div className="mt-6 space-y-6">
            {/* Subject */}
            <div>
              <label htmlFor="welcome-subject" className="block text-sm font-medium text-slate-900">
                What subject are you studying?
              </label>
              <div className="relative mt-2">
                <BookOpen
                  className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                  aria-hidden="true"
                />
                <input
                  id="welcome-subject"
                  type="text"
                  value={subject}
                  onChange={(e) => setSubject(e.target.value)}
                  placeholder="e.g., Biology 101, Macroeconomics"
                  className="w-full min-h-[44px] rounded-xl border border-slate-300 bg-white pl-10 pr-4 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
              <div className="mt-2.5 flex flex-wrap gap-2">
                {PRESET_SUBJECTS.map((preset) => (
                  <button
                    key={preset}
                    type="button"
                    onClick={() => setSubject(preset)}
                    className={`min-h-[36px] rounded-lg px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                      subject === preset
                        ? 'bg-slate-900 text-white'
                        : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
                    }`}
                  >
                    {preset}
                  </button>
                ))}
              </div>
            </div>

            {/* Exam Date */}
            <div>
              <div className="flex flex-wrap items-center justify-between gap-2">
                <label htmlFor="welcome-exam-date" className="text-sm font-medium text-slate-900">
                  Target exam date
                </label>
                <label className="inline-flex items-center gap-2 text-xs text-slate-600 cursor-pointer min-h-[36px]">
                  <input
                    type="checkbox"
                    checked={noExamDate}
                    onChange={(e) => setNoExamDate(e.target.checked)}
                    className="h-4 w-4 rounded border-slate-300"
                  />
                  No exam: study without a date
                </label>
              </div>
              {!noExamDate ? (
                <div className="relative mt-2">
                  <Calendar
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    id="welcome-exam-date"
                    type="date"
                    min={toDateKey()}
                    value={examDate}
                    onChange={(e) => setExamDate(e.target.value)}
                    className="w-full min-h-[44px] rounded-xl border border-slate-300 bg-white pl-10 pr-4 text-sm text-slate-900 font-mono tabular-nums focus:border-blue-600 focus:outline-none"
                  />
                </div>
              ) : (
                <p className="mt-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs text-slate-600">
                  Steady learning mode: we will pace flashcards and short quizzes without an exam countdown.
                </p>
              )}
            </div>

            {/* Daily Minutes */}
            <div>
              <div className="flex items-center justify-between">
                <span className="text-sm font-medium text-slate-900">Daily study limit</span>
                <span className="inline-flex items-center gap-1.5 text-xs text-slate-500 font-mono tabular-nums">
                  <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                  {dailyMinutes} min / day
                </span>
              </div>
              <div
                className="mt-2 grid grid-cols-5 gap-2"
                role="group"
                aria-label="Daily study minutes"
              >
                {MINUTE_OPTIONS.map((mins) => (
                  <button
                    key={mins}
                    type="button"
                    onClick={() => setDailyMinutes(mins)}
                    className={`min-h-[44px] rounded-xl border text-sm font-medium font-mono tabular-nums transition-colors ${
                      dailyMinutes === mins
                        ? 'accent-bg text-white border-transparent'
                        : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                    }`}
                  >
                    {mins}m
                  </button>
                ))}
              </div>
            </div>

            {/* Neutral Age Question (Section 11) */}
            <div>
              <label htmlFor="welcome-age" className="block text-sm font-medium text-slate-900">
                Your age
              </label>
              <input
                id="welcome-age"
                type="number"
                inputMode="numeric"
                min={5}
                max={110}
                value={ageInput}
                onChange={(e) => {
                  setAgeInput(e.target.value);
                  setUnderAgeBlocked(false);
                  setErrorMessage(null);
                }}
                placeholder="Age in years"
                className="mt-2 w-full sm:w-52 min-h-[44px] rounded-xl border border-slate-300 bg-white px-4 text-sm text-slate-900 font-mono tabular-nums focus:border-blue-600 focus:outline-none"
              />
              <p className="mt-1.5 text-xs text-slate-500">
                Used to apply age-appropriate privacy and ad settings.
              </p>
            </div>

            {underAgeBlocked && (
              <div
                role="alert"
                className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3.5 text-sm text-red-900"
              >
                <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-red-600" aria-hidden="true" />
                <div>
                  <p className="font-semibold">Ages 13 and older only</p>
                  <p className="mt-0.5 text-xs leading-relaxed text-red-800">
                    ExamPace is built for secondary school, university, and lifelong learners aged
                    13 and older. Please ask a parent or teacher for an age-appropriate study tool.
                  </p>
                </div>
              </div>
            )}

            {errorMessage && (
              <p role="alert" className="text-sm font-medium text-red-600">
                {errorMessage}
              </p>
            )}

            {/* Primary & Secondary Actions */}
            <div className="pt-2 flex flex-col sm:flex-row gap-3">
              <button
                type="button"
                onClick={() => handleSubmit(true)}
                className="flex-1 min-h-[48px] inline-flex items-center justify-center gap-2 rounded-xl accent-bg px-5 py-3 text-sm font-semibold text-white transition-colors whitespace-nowrap"
              >
                Start with sample chapter
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>
              <button
                type="button"
                onClick={() => handleSubmit(false)}
                className="min-h-[48px] inline-flex items-center justify-center rounded-xl border border-slate-300 bg-white px-5 py-3 text-sm font-semibold text-slate-800 hover:bg-slate-50 transition-colors whitespace-nowrap"
              >
                Add my own notes
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
