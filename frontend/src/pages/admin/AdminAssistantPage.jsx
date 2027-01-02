import React, { useRef, useState } from 'react';
import {
  BarChart3,
  Bot,
  CalendarRange,
  Send,
  ShieldCheck,
  Sparkles,
  Trash2,
  TrendingDown,
  Wallet,
  XCircle,
} from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import AdminAssistantChart, {
  AssistantMetricPills,
} from '../../components/admin/AdminAssistantChart';
import { extractErrorMessage } from '../../utils/errorUtils';

const STARTER_PROMPTS = [
  {
    text: 'Which shops received the most bookings this month?',
    icon: BarChart3,
    hint: 'Top shops ranked by appointments',
  },
  {
    text: 'Show shops with declining ratings.',
    icon: TrendingDown,
    hint: 'Last 30 days vs earlier reviews',
  },
  {
    text: 'How many bookings were cancelled this week?',
    icon: XCircle,
    hint: 'Cancellations, rate & shop breakdown',
  },
  {
    text: 'Which service category generates the most revenue?',
    icon: Wallet,
    hint: 'Billed & collected digital receipts',
  },
];

const RANGE_OPTIONS = [
  { key: 'TODAY', label: 'Today' },
  { key: 'WEEK', label: 'This Week' },
  { key: 'MONTH', label: 'This Month' },
  { key: 'ALL', label: 'All Time' },
];

function renderInlineMarkdown(text) {
  const tokens = String(text).split(/(\*\*[^*]+\*\*|\*[^*]+\*)/g);
  return tokens.map((part, idx) => {
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return (
        <strong key={idx} className="font-semibold text-slate-900 dark:text-white">
          {part.slice(2, -2)}
        </strong>
      );
    }
    if (part.startsWith('*') && part.endsWith('*') && part.length > 2) {
      return (
        <em key={idx} className="italic">
          {part.slice(1, -1)}
        </em>
      );
    }
    return <React.Fragment key={idx}>{part}</React.Fragment>;
  });
}

function AnswerMarkdown({ text }) {
  const lines = String(text || '').split('\n');
  return (
    <div className="space-y-1.5 text-sm leading-relaxed text-slate-700 dark:text-slate-200">
      {lines.map((raw, idx) => {
        const line = raw.trim();
        if (!line) return <div key={idx} className="h-1" />;
        if (/^[-*•]\s+/.test(line)) {
          return (
            <div key={idx} className="flex items-start gap-2 pl-1">
              <span className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-brand-violet" />
              <span>{renderInlineMarkdown(line.replace(/^[-*•]\s+/, ''))}</span>
            </div>
          );
        }
        return <p key={idx}>{renderInlineMarkdown(line)}</p>;
      })}
    </div>
  );
}

export default function AdminAssistantPage() {
  const [defaultRange, setDefaultRange] = useState('MONTH');
  const [question, setQuestion] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [thread, setThread] = useState([]);
  const endRef = useRef(null);

  const handleAsk = async (promptText) => {
    const q = (promptText ?? question).trim();
    if (!q || loading) return;
    setQuestion('');
    setError(null);
    setLoading(true);
    try {
      const res = await adminApi.askAssistant(q, defaultRange);
      setThread((prev) => [...prev, { id: Date.now() + Math.random(), question: q, ...res }]);
      setTimeout(() => endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }), 100);
    } catch (err) {
      setError(extractErrorMessage(err, 'Could not analyze platform data right now.'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <div className="inline-flex items-center gap-1.5 rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-0.5 text-[11px] font-bold uppercase tracking-wider text-brand-indigo dark:border-indigo-800/60 dark:bg-indigo-950/50 dark:text-indigo-200">
            <Sparkles className="h-3 w-3" /> AI Admin Assistant
          </div>
          <h1 className="mt-2 text-2xl font-extrabold text-slate-900 dark:text-white">
            Ask SmartSlot Data in Plain English
          </h1>
          <p className="mt-1 flex items-center gap-1.5 text-sm text-slate-500">
            <ShieldCheck className="h-4 w-4 shrink-0 text-brand-teal" />
            Retrieves live ADMIN-authorized PostgreSQL metrics with verified charts & summaries.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex items-center gap-1 rounded-xl border border-brand-border bg-white p-1 shadow-sm dark:bg-slate-900">
            <CalendarRange className="ml-2 mr-1 h-3.5 w-3.5 text-slate-400" />
            {RANGE_OPTIONS.map((opt) => (
              <button
                key={opt.key}
                type="button"
                onClick={() => setDefaultRange(opt.key)}
                className={`rounded-lg px-2.5 py-1 text-xs font-semibold transition ${
                  defaultRange === opt.key
                    ? 'bg-brand-violet text-white shadow-sm'
                    : 'text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>

          {thread.length > 0 && (
            <Button
              variant="secondary"
              size="sm"
              icon={Trash2}
              onClick={() => setThread([])}
            >
              Clear
            </Button>
          )}
        </div>
      </div>

      {/* Starter prompt cards */}
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {STARTER_PROMPTS.map(({ text, icon: Icon, hint }) => (
          <button
            key={text}
            type="button"
            disabled={loading}
            onClick={() => handleAsk(text)}
            className="card group flex flex-col items-start gap-2 p-4 text-left transition hover:-translate-y-0.5 hover:border-brand-violet/60 hover:shadow-card-hover disabled:opacity-50"
          >
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-50 text-brand-violet transition group-hover:bg-brand-violet group-hover:text-white dark:bg-indigo-950/60">
              <Icon className="h-4 w-4" />
            </div>
            <p className="text-xs font-bold leading-snug text-slate-900 dark:text-white">{text}</p>
            <p className="text-[11px] text-slate-500">{hint}</p>
          </button>
        ))}
      </div>

      {/* Input Bar */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          handleAsk();
        }}
        className="card flex flex-col gap-2 p-3 sm:flex-row sm:items-center"
      >
        <div className="flex flex-1 items-center gap-2.5 px-2">
          <Bot className="h-5 w-5 shrink-0 text-brand-violet" />
          <input
            type="text"
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            placeholder='Try: "Which service category generates the most revenue this month?"'
            className="w-full bg-transparent py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none dark:text-white"
            maxLength={500}
          />
        </div>
        <Button
          type="submit"
          size="md"
          icon={Send}
          loading={loading}
          disabled={!question.trim()}
          className="sm:shrink-0"
        >
          Ask Assistant
        </Button>
      </form>

      <ErrorBanner message={error} onDismiss={() => setError(null)} />

      {/* Conversation Results */}
      {thread.length === 0 && !loading ? (
        <div className="card flex flex-col items-center justify-center gap-3 px-6 py-14 text-center">
          <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-br from-brand-indigo to-brand-violet text-white shadow-md">
            <Sparkles className="h-7 w-7" />
          </div>
          <h2 className="text-base font-bold text-slate-900 dark:text-white">
            Ready to answer your platform questions
          </h2>
          <p className="max-w-md text-sm text-slate-500">
            Click one of the prompts above or ask your own question about bookings, cancellations,
            shop ratings, revenue by category, or pending approvals.
          </p>
        </div>
      ) : (
        <div className="space-y-5">
          {thread.map((item) => (
            <article key={item.id} className="card overflow-hidden">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-brand-border bg-slate-50/80 px-5 py-3 dark:bg-slate-800/50">
                <p className="text-sm font-bold text-slate-900 dark:text-white">{item.question}</p>
                <div className="flex items-center gap-1.5">
                  {item.detectedRangeLabel && (
                    <Badge className="border-slate-200 bg-white text-slate-600 dark:border-slate-600 dark:bg-slate-700 dark:text-slate-200">
                      {item.detectedRangeLabel}
                    </Badge>
                  )}
                  <Badge
                    className={
                      item.aiGenerated
                        ? 'border-indigo-200 bg-indigo-50 text-brand-indigo dark:border-indigo-700/60 dark:bg-indigo-950/70 dark:text-indigo-200'
                        : 'border-teal-200 bg-teal-50 text-teal-800 dark:border-teal-700/60 dark:bg-teal-950/60 dark:text-teal-200'
                    }
                  >
                    {item.aiGenerated ? 'AI + Live Data' : 'Live Data Summary'}
                  </Badge>
                </div>
              </div>

              <div className="space-y-4 p-5">
                <AssistantMetricPills metrics={item.metrics} />
                <div className="rounded-xl border border-indigo-100 bg-indigo-50/40 p-4 dark:border-indigo-900/50 dark:bg-indigo-950/20">
                  <AnswerMarkdown text={item.answer} />
                </div>
                <AdminAssistantChart chart={item.chart} />

                {item.followUps && item.followUps.length > 0 && (
                  <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3 dark:border-slate-800">
                    <span className="text-[11px] font-semibold text-slate-400">Follow-up:</span>
                    {item.followUps.map((f) => (
                      <button
                        key={f}
                        type="button"
                        disabled={loading}
                        onClick={() => handleAsk(f)}
                        className="rounded-full border border-indigo-200 bg-indigo-50/70 px-3 py-1 text-[11px] font-medium text-brand-indigo transition hover:bg-indigo-100 disabled:opacity-50 dark:border-indigo-800/60 dark:bg-indigo-950/40 dark:text-indigo-200"
                      >
                        {f}
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </article>
          ))}

          {loading && (
            <div className="card flex items-center gap-3 p-5 text-sm text-slate-600 dark:text-slate-300">
              <Sparkles className="h-5 w-5 animate-pulse text-brand-violet" />
              Querying authorized platform data & building chart...
            </div>
          )}
          <div ref={endRef} />
        </div>
      )}
    </div>
  );
}
