import React, { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowRight,
  Calendar,
  CalendarRange,
  CheckCircle2,
  Clock,
  Lightbulb,
  RefreshCw,
  Send,
  Sparkles,
  Star,
  Store,
  TrendingUp,
  Users,
} from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import AdminAssistantChart from '../../components/admin/AdminAssistantChart';
import { formatDate } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

const DATE_RANGES = [
  { key: 'TODAY', label: 'Today' },
  { key: 'WEEK', label: 'This Week' },
  { key: 'MONTH', label: 'This Month' },
];

const QUICK_PROMPTS = [
  'Which shops received the most bookings this month?',
  'Show shops with declining ratings.',
  'How many bookings were cancelled this week?',
  'Which service category generates the most revenue?',
];

const SEVERITY_STYLES = {
  high: 'border-rose-200 bg-rose-50/80 text-rose-800 dark:border-rose-800/60 dark:bg-rose-950/35 dark:text-rose-200',
  medium:
    'border-amber-200 bg-amber-50/80 text-amber-800 dark:border-amber-800/60 dark:bg-amber-950/35 dark:text-amber-200',
  low: 'border-teal-200 bg-teal-50/70 text-teal-800 dark:border-teal-800/60 dark:bg-teal-950/35 dark:text-teal-200',
};

function HealthRing({ score = 0 }) {
  const safe = Math.max(0, Math.min(100, Number(score) || 0));
  const radius = 34;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference - (safe / 100) * circumference;
  const strokeColor = safe >= 80 ? '#14B8A6' : safe >= 60 ? '#F59E0B' : '#F43F5E';

  return (
    <div className="relative flex h-24 w-24 shrink-0 items-center justify-center">
      <svg className="h-24 w-24 -rotate-90" viewBox="0 0 84 84">
        <circle
          cx="42"
          cy="42"
          r={radius}
          fill="none"
          stroke="rgba(255,255,255,0.22)"
          strokeWidth="7"
        />
        <circle
          cx="42"
          cy="42"
          r={radius}
          fill="none"
          stroke={strokeColor}
          strokeWidth="7"
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={offset}
          className="transition-all duration-700"
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">
        <span className="text-2xl font-extrabold leading-none text-white">{safe}</span>
        <span className="mt-0.5 text-[10px] font-medium uppercase tracking-wider text-indigo-100">
          Health
        </span>
      </div>
    </div>
  );
}

function formatShortDay(isoDate) {
  if (!isoDate) return '';
  try {
    const [y, m, d] = String(isoDate).split('-').map(Number);
    const dt = new Date(Date.UTC(y, m - 1, d));
    return dt.toLocaleDateString('en-US', { weekday: 'short', timeZone: 'UTC' });
  } catch {
    return String(isoDate).slice(5);
  }
}

function renderInlineMarkdown(text) {
  const tokens = String(text).split(/(\*\*[^*]+\*\*|\*[^*]+\*)/g);
  return tokens.map((part, idx) => {
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return (
        <strong key={idx} className="font-semibold text-slate-900 dark:text-slate-100">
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

function FormattedAiAnswer({ text }) {
  const lines = String(text || '').split('\n');
  const blocks = [];
  let bullets = [];

  const flushBullets = () => {
    if (bullets.length > 0) {
      blocks.push(
        <ul key={`ul-${blocks.length}`} className="ml-4 list-disc space-y-1">
          {bullets.map((b, i) => (
            <li key={i}>{renderInlineMarkdown(b)}</li>
          ))}
        </ul>
      );
      bullets = [];
    }
  };

  lines.forEach((rawLine, idx) => {
    const line = rawLine.trim();
    if (!line) {
      flushBullets();
      return;
    }
    if (line.startsWith('* ') || line.startsWith('- ')) {
      bullets.push(line.slice(2));
    } else {
      flushBullets();
      blocks.push(<p key={`p-${idx}`}>{renderInlineMarkdown(line)}</p>);
    }
  });
  flushBullets();

  return (
    <div className="mt-2 space-y-1.5 leading-relaxed text-slate-700 dark:text-slate-300">
      {blocks}
    </div>
  );
}

export default function AdminDashboardPage() {
  const [range, setRange] = useState('WEEK');
  const [aiEnabled, setAiEnabled] = useState(null);
  const [insights, setInsights] = useState(null);
  const [brief, setBrief] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [briefLoading, setBriefLoading] = useState(false);
  const [error, setError] = useState(null);

  const [question, setQuestion] = useState('');
  const [askLoading, setAskLoading] = useState(false);
  const [askError, setAskError] = useState(null);
  const [askHistory, setAskHistory] = useState([]);

  const insightsReqRef = useRef(0);
  const briefReqRef = useRef(0);

  const loadBrief = (targetRange = range) => {
    const reqId = ++briefReqRef.current;
    setBriefLoading(true);
    adminApi
      .getAiBrief(targetRange)
      .then((data) => {
        if (reqId === briefReqRef.current) setBrief(data);
      })
      .catch(() => {
        // Keep dashboard usable if AI brief call fails
      })
      .finally(() => {
        if (reqId === briefReqRef.current) setBriefLoading(false);
      });
  };

  const loadDashboard = (targetRange = range, refreshBrief = true, aiFlag = aiEnabled) => {
    const reqId = ++insightsReqRef.current;
    if (insights) setRefreshing(true);
    else setLoading(true);
    setError(null);

    const settingsPromise =
      aiFlag === null
        ? adminApi.getSettings().then((s) => Boolean(s?.aiDashboardEnabled)).catch(() => true)
        : Promise.resolve(aiFlag);

    Promise.all([adminApi.getDashboardInsights(targetRange), settingsPromise])
      .then(([data, resolvedAiEnabled]) => {
        if (reqId !== insightsReqRef.current) return;
        setInsights(data);
        setAiEnabled(resolvedAiEnabled);
        if (resolvedAiEnabled && refreshBrief) {
          loadBrief(targetRange);
        } else if (!resolvedAiEnabled) {
          setBrief(null);
          setBriefLoading(false);
        }
      })
      .catch((err) => {
        if (reqId !== insightsReqRef.current) return;
        setError(extractErrorMessage(err, 'Failed to load dashboard metrics.'));
      })
      .finally(() => {
        if (reqId !== insightsReqRef.current) return;
        setLoading(false);
        setRefreshing(false);
      });
  };

  useEffect(() => {
    loadDashboard(range, true, aiEnabled);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [range]);

  const handleAsk = async (promptText) => {
    const q = (promptText ?? question).trim();
    if (!q || askLoading) return;
    setQuestion('');
    setAskError(null);
    setAskLoading(true);
    try {
      const res = await adminApi.askDashboardAi(q, range);
      setAskHistory((prev) => [
        { question: q, ...res, rangeLabel: res.detectedRangeLabel || insights?.rangeLabel || range },
        ...prev.slice(0, 4),
      ]);
    } catch (err) {
      setAskError(extractErrorMessage(err, 'Could not get an answer right now.'));
    } finally {
      setAskLoading(false);
    }
  };

  if (loading && !insights) return <Spinner fullPage label="Loading AI dashboard analytics..." />;

  const stats = insights?.summary || {};
  const trend = insights?.dailyTrend || [];
  const maxTrendTotal = Math.max(1, ...trend.map((p) => Number(p.total) || 0));
  const periodAppts = Number(insights?.periodAppointments ?? stats.totalAppointments) || 0;
  const periodCompleted = Number(insights?.periodCompleted ?? stats.completedAppointments) || 0;
  const periodConfirmed = Number(insights?.periodConfirmed ?? stats.confirmedAppointments) || 0;
  const periodCancelled = Number(insights?.periodCancelled ?? stats.cancelledAppointments) || 0;
  const periodNoShow = Number(insights?.periodNoShow ?? insights?.noShowAppointments) || 0;
  const completedPct = periodAppts ? Math.round((periodCompleted / periodAppts) * 100) : 0;
  const confirmedPct = periodAppts ? Math.round((periodConfirmed / periodAppts) * 100) : 0;
  const cancelledPct = periodAppts ? Math.round((periodCancelled / periodAppts) * 100) : 0;
  const rangeLabelShort = DATE_RANGES.find((r) => r.key === range)?.label || 'This Week';
  const trendSubtitle =
    range === 'TODAY'
      ? '4-hour appointment activity for today'
      : range === 'MONTH'
      ? `Weekly booking activity for ${insights?.rangeLabel || 'this month'}`
      : 'Daily appointment volume over the last 7 days';

  const metrics = [
    {
      label: `New Users (${rangeLabelShort})`,
      value: insights?.periodUsers ?? 0,
      sub: `${stats.totalUsers ?? 0} total registered`,
      icon: Users,
      accent: 'text-brand-indigo bg-indigo-50 dark:bg-indigo-950/50 dark:text-indigo-300',
      to: '/admin/users',
    },
    {
      label: `New Shops (${rangeLabelShort})`,
      value: insights?.periodShops ?? 0,
      sub: `${stats.totalShops ?? 0} total submitted`,
      icon: Store,
      accent: 'text-brand-violet bg-violet-50 dark:bg-violet-950/50 dark:text-violet-300',
      to: '/admin/shops',
    },
    {
      label: 'Pending Approvals',
      value: stats.pendingShops ?? 0,
      sub: stats.pendingShops > 0 ? 'Needs review now' : 'Queue clear',
      icon: Clock,
      accent: 'text-amber-600 bg-amber-50 dark:bg-amber-950/50 dark:text-amber-300',
      to: '/admin/shops?status=PENDING',
    },
    {
      label: `Approved Shops (${rangeLabelShort})`,
      value: insights?.periodApprovedShops ?? 0,
      sub: `${stats.approvedShops ?? 0} total approved · ${stats.rejectedShops ?? 0} rejected`,
      icon: CheckCircle2,
      accent: 'text-brand-teal bg-teal-50 dark:bg-teal-950/50 dark:text-teal-300',
      to: '/admin/shops?status=APPROVED',
    },
    {
      label: `Appointments (${rangeLabelShort})`,
      value: periodAppts,
      sub: `${stats.totalAppointments ?? 0} all-time · ${insights?.completionRate ?? 0}% completed`,
      icon: CalendarRange,
      accent: 'text-brand-indigo bg-indigo-50 dark:bg-indigo-950/50 dark:text-indigo-300',
      to: '/admin/appointments',
    },
    {
      label: `Open Complaints (${rangeLabelShort})`,
      value: insights?.periodOpenComplaints ?? 0,
      sub: `${stats.openComplaints ?? 0} total open · ${insights?.cancellationRate ?? 0}% cancelled`,
      icon: AlertTriangle,
      accent: 'text-brand-coral bg-orange-50 dark:bg-orange-950/50 dark:text-orange-300',
      to: '/admin/complaints',
    },
  ];

  const topCategories = insights?.topCategories || [];
  const maxCatBookings = Math.max(1, ...topCategories.map((c) => Number(c.totalAppointments) || 0));
  const topShops = insights?.topShops || [];
  const pendingPreview = insights?.pendingShopsPreview || [];
  const complaintsPreview = insights?.openComplaintsPreview || [];

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
        <div>
          <h1 className="flex items-center gap-2 text-2xl font-extrabold text-slate-900">
            Admin Dashboard
            {aiEnabled && (
              <span className="inline-flex items-center gap-1 rounded-full bg-indigo-50 px-2.5 py-0.5 text-[11px] font-semibold text-brand-violet dark:bg-indigo-950/60 dark:text-indigo-300">
                <Sparkles className="h-3 w-3" /> AI Powered
              </span>
            )}
          </h1>
          <p className="mt-1 flex flex-wrap items-center gap-2 text-sm text-slate-500">
            <span>
              {aiEnabled
                ? 'Live platform health, trends, AI executive insights, and priority queues.'
                : 'Live overview of platform health, trends, approvals, and user activity.'}
            </span>
            {insights?.rangeStart && (
              <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                <Calendar className="h-3 w-3" />
                {insights.rangeStart === insights.rangeEnd
                  ? formatDate(insights.rangeStart)
                  : `${formatDate(insights.rangeStart)} – ${formatDate(insights.rangeEnd)}`}
              </span>
            )}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {/* Date Range Filter */}
          <div
            role="group"
            aria-label="Date range filter"
            className="inline-flex w-full rounded-xl border border-brand-border bg-white p-1 shadow-sm sm:w-auto"
          >
            {DATE_RANGES.map((opt) => (
              <button
                key={opt.key}
                type="button"
                onClick={() => setRange(opt.key)}
                className={`flex-1 rounded-lg px-2.5 py-1.5 text-center text-xs font-semibold transition sm:flex-initial sm:px-3 ${
                  range === opt.key
                    ? 'bg-brand-indigo text-white shadow-sm'
                    : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>
          <Button
            variant="secondary"
            size="sm"
            icon={RefreshCw}
            loading={refreshing}
            onClick={() => loadDashboard(range, true, null)}
          >
            Refresh
          </Button>
          {aiEnabled ? (
            <Button
              size="sm"
              icon={Sparkles}
              loading={briefLoading}
              onClick={() => loadBrief(range)}
            >
              Refresh AI Brief
            </Button>
          ) : (
            <Link
              to="/admin/settings"
              className="btn-secondary inline-flex items-center gap-1.5 py-2 text-xs"
            >
              <Sparkles className="h-3.5 w-3.5 text-brand-violet" /> Enable AI
            </Link>
          )}
        </div>
      </div>

      <ErrorBanner message={error} onRetry={() => loadDashboard(range, true, null)} />

      {/* AI Executive Briefing Card (controlled by Settings -> Enable AI Dashboard) */}
      {aiEnabled && (
      <section className="overflow-hidden rounded-2xl border border-indigo-200/70 bg-white shadow-card dark:border-indigo-800/50 dark:bg-slate-900">
        <div className="relative overflow-hidden bg-gradient-to-r from-brand-indigo via-brand-violet to-indigo-700 p-5 text-white sm:p-6">
          <div className="pointer-events-none absolute -right-12 -top-12 h-44 w-44 rounded-full bg-brand-teal/25 blur-2xl" />
          <div className="relative flex flex-col gap-5 sm:flex-row sm:items-center sm:justify-between">
            <div className="space-y-2">
              <div className="flex flex-wrap items-center gap-2">
                <span className="inline-flex items-center gap-1.5 rounded-full bg-white/15 px-3 py-0.5 text-[11px] font-semibold text-white backdrop-blur">
                  <Sparkles className="h-3 w-3 text-teal-200" />
                  Executive AI Briefing
                </span>
                {brief && (
                  <span className="rounded-full bg-black/20 px-2.5 py-0.5 text-[10px] font-medium text-indigo-100">
                    {brief.aiGenerated ? 'AI Analysis' : 'Live Metrics Summary'}
                  </span>
                )}
              </div>
              <h2 className="max-w-3xl text-lg font-bold leading-snug sm:text-xl">
                {briefLoading
                  ? 'Analyzing live platform metrics...'
                  : brief?.headline || 'Platform overview is ready.'}
              </h2>
            </div>
            <HealthRing score={brief?.healthScore ?? insights?.healthScore ?? 0} />
          </div>
        </div>

        <div className="grid grid-cols-1 gap-5 p-5 lg:grid-cols-3">
          {/* Highlights */}
          <div className="space-y-2.5">
            <h3 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-slate-500">
              <TrendingUp className="h-3.5 w-3.5 text-brand-teal" /> Key Highlights
            </h3>
            {briefLoading && !brief ? (
              <div className="space-y-2">
                <div className="h-4 w-full animate-pulse rounded bg-slate-100" />
                <div className="h-4 w-5/6 animate-pulse rounded bg-slate-100" />
                <div className="h-4 w-4/5 animate-pulse rounded bg-slate-100" />
              </div>
            ) : (
              <ul className="space-y-2 text-xs leading-relaxed text-slate-700 dark:text-slate-300">
                {(brief?.highlights || []).map((item, idx) => (
                  <li key={idx} className="flex items-start gap-2">
                    <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-brand-teal" />
                    <span>{item}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>

          {/* Alerts */}
          <div className="space-y-2.5">
            <h3 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-slate-500">
              <AlertTriangle className="h-3.5 w-3.5 text-amber-500" /> Needs Attention
            </h3>
            {briefLoading && !brief ? (
              <div className="space-y-2">
                <div className="h-14 w-full animate-pulse rounded-xl bg-slate-100" />
                <div className="h-14 w-full animate-pulse rounded-xl bg-slate-100" />
              </div>
            ) : (
              <div className="space-y-2">
                {(brief?.alerts || []).map((alert, idx) => (
                  <div
                    key={idx}
                    className={`rounded-xl border p-3 text-xs ${
                      SEVERITY_STYLES[alert.severity] || SEVERITY_STYLES.low
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <p className="font-bold">{alert.title}</p>
                      {alert.actionPath && (
                        <Link
                          to={alert.actionPath}
                          className="shrink-0 font-semibold underline hover:opacity-80"
                        >
                          {alert.actionLabel || 'Review'}
                        </Link>
                      )}
                    </div>
                    <p className="mt-1 opacity-90">{alert.detail}</p>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Recommendations */}
          <div className="space-y-2.5">
            <h3 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-slate-500">
              <Lightbulb className="h-3.5 w-3.5 text-brand-violet" /> Recommended Actions
            </h3>
            {briefLoading && !brief ? (
              <div className="space-y-2">
                <div className="h-4 w-full animate-pulse rounded bg-slate-100" />
                <div className="h-4 w-5/6 animate-pulse rounded bg-slate-100" />
              </div>
            ) : (
              <ul className="space-y-2 text-xs leading-relaxed text-slate-700 dark:text-slate-200">
                {(brief?.recommendations || []).map((rec, idx) => (
                  <li
                    key={idx}
                    className="flex items-start gap-2.5 rounded-xl border border-slate-200/80 bg-slate-50 p-3 dark:border-slate-700/70 dark:bg-slate-800/80"
                  >
                    <span className="flex h-4 w-4 shrink-0 items-center justify-center rounded-full bg-brand-violet text-[10px] font-bold text-white">
                      {idx + 1}
                    </span>
                    <span className="text-slate-700 dark:text-slate-200">{rec}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </section>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {metrics.map((m) => {
          const Icon = m.icon;
          return (
            <Link
              key={m.label}
              to={m.to}
              className="card flex items-center justify-between p-5 transition hover:-translate-y-0.5 hover:border-indigo-200 hover:shadow-card-hover"
            >
              <div>
                <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                  {m.label}
                </p>
                <p className="mt-1.5 text-3xl font-extrabold text-slate-900">{m.value}</p>
                <p className="mt-1 text-xs font-medium text-slate-500">{m.sub}</p>
              </div>
              <div className={`flex h-12 w-12 items-center justify-center rounded-xl ${m.accent}`}>
                <Icon className="h-6 w-6" />
              </div>
            </Link>
          );
        })}
      </div>

      {/* Trends + Ask AI Analyst */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* 7-day booking trend */}
        <div className={`card p-5 ${aiEnabled ? 'lg:col-span-7' : 'lg:col-span-12'}`}>
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-base font-bold text-slate-900">
                Booking Activity · {rangeLabelShort}
              </h2>
              <p className="text-xs text-slate-500">{trendSubtitle}</p>
            </div>
            <div className="flex items-center gap-3 text-[11px] font-medium text-slate-500">
              <span className="inline-flex items-center gap-1">
                <span className="h-2.5 w-2.5 rounded-sm bg-brand-teal" /> Completed
              </span>
              <span className="inline-flex items-center gap-1">
                <span className="h-2.5 w-2.5 rounded-sm bg-brand-violet" /> Confirmed
              </span>
              <span className="inline-flex items-center gap-1">
                <span className="h-2.5 w-2.5 rounded-sm bg-rose-400" /> Cancelled
              </span>
            </div>
          </div>

          <div className="mt-6 overflow-x-auto pb-1">
            <div className="flex h-44 min-w-[340px] items-end gap-2 sm:gap-3">
            {trend.map((point) => {
              const total = Number(point.total) || 0;
              const heightPct = total === 0 ? 4 : Math.max(12, Math.round((total / maxTrendTotal) * 100));
              const compH = total ? Math.round(((point.completed || 0) / total) * 100) : 0;
              const cancH = total ? Math.round(((point.cancelled || 0) / total) * 100) : 0;
              const confH = Math.max(0, 100 - compH - cancH);

              const barLabel = point.label || formatShortDay(point.date);
              return (
                <div
                  key={`${point.date}-${barLabel}`}
                  className="group relative flex flex-1 flex-col items-center gap-2"
                >
                  <div className="pointer-events-none absolute -top-11 z-10 hidden whitespace-nowrap rounded-lg bg-slate-900 px-2.5 py-1 text-[10px] font-medium text-white shadow-lg group-hover:block">
                    {barLabel}: {total} total · {point.completed || 0} done ·{' '}
                    {point.cancelled || 0} cancel
                  </div>
                  <span className="text-[11px] font-bold text-slate-600 dark:text-slate-300">{total}</span>
                  <div className="flex h-32 w-full items-end justify-center rounded-lg bg-slate-50 px-1 pb-1 dark:bg-slate-800/70">
                    <div
                      className={`flex w-full max-w-[38px] flex-col-reverse overflow-hidden rounded-md transition-all ${
                        total === 0 ? 'bg-slate-200 dark:bg-slate-700' : ''
                      }`}
                      style={{ height: `${heightPct}%` }}
                    >
                      {total > 0 && (
                        <>
                          {compH > 0 && (
                            <div className="w-full bg-brand-teal" style={{ height: `${compH}%` }} />
                          )}
                          {confH > 0 && (
                            <div className="w-full bg-brand-violet" style={{ height: `${confH}%` }} />
                          )}
                          {cancH > 0 && (
                            <div className="w-full bg-rose-400" style={{ height: `${cancH}%` }} />
                          )}
                        </>
                      )}
                    </div>
                  </div>
                  <span className="whitespace-nowrap text-[10px] font-semibold text-slate-500 sm:text-[11px]">
                    {barLabel}
                  </span>
                </div>
              );
            })}
            </div>
          </div>

          {/* Status breakdown bar */}
          <div className="mt-5 border-t border-slate-100 pt-4">
            <div className="mb-2 flex items-center justify-between text-xs font-semibold text-slate-600">
              <span>Status Mix ({rangeLabelShort})</span>
              <span>Completion rate: {insights?.completionRate ?? 0}%</span>
            </div>
            <div className="flex h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
              <div className="bg-brand-teal transition-all" style={{ width: `${completedPct}%` }} />
              <div className="bg-brand-violet transition-all" style={{ width: `${confirmedPct}%` }} />
              <div className="bg-rose-400 transition-all" style={{ width: `${cancelledPct}%` }} />
            </div>
            <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-[11px] text-slate-500">
              <span>Completed: {periodCompleted}</span>
              <span>Confirmed: {periodConfirmed}</span>
              <span>Cancelled: {periodCancelled}</span>
              <span>No-show: {periodNoShow}</span>
            </div>
          </div>
        </div>

        {/* Ask AI Analyst (shown only when AI Dashboard is enabled in Settings) */}
        {aiEnabled && (
        <div className="card flex flex-col p-5 lg:col-span-5">
          <div className="flex items-center justify-between gap-2">
            <div>
              <h2 className="flex items-center gap-1.5 text-base font-bold text-slate-900">
                <Sparkles className="h-4 w-4 text-brand-violet" /> Ask AI Analyst
              </h2>
              <p className="text-xs text-slate-500">
                Ask questions grounded in your live platform data
              </p>
            </div>
            <Link
              to="/admin/assistant"
              className="shrink-0 text-[11px] font-semibold text-brand-violet hover:underline"
            >
              Full view →
            </Link>
          </div>

          <div className="mt-3 flex flex-wrap gap-1.5">
            {QUICK_PROMPTS.map((prompt) => (
              <button
                key={prompt}
                type="button"
                disabled={askLoading}
                onClick={() => handleAsk(prompt)}
                className="rounded-full border border-indigo-200 bg-indigo-50/70 px-2.5 py-1 text-[11px] font-medium text-brand-indigo transition hover:bg-indigo-100 disabled:opacity-50 dark:border-indigo-800/60 dark:bg-indigo-950/40 dark:text-indigo-200"
              >
                {prompt}
              </button>
            ))}
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              handleAsk();
            }}
            className="mt-3 flex gap-2"
          >
            <input
              type="text"
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              placeholder="e.g. Which shop has the most bookings?"
              className="input-field py-2 text-xs"
            />
            <Button
              type="submit"
              size="sm"
              loading={askLoading}
              disabled={!question.trim()}
              icon={Send}
            >
              Ask
            </Button>
          </form>

          {askError && <ErrorBanner message={askError} className="mt-3" />}

          <div className="mt-4 max-h-96 flex-1 space-y-3 overflow-y-auto pr-1">
            {askHistory.length === 0 ? (
              <div className="flex h-full min-h-[120px] items-center justify-center rounded-xl border border-dashed border-slate-200 bg-slate-50 p-4 text-center text-xs text-slate-500 dark:border-slate-700 dark:bg-slate-800/50 dark:text-slate-400">
                Click a starter prompt or type a question above to analyze live bookings, approvals,
                categories, and complaints.
              </div>
            ) : (
              askHistory.map((item, idx) => (
                <div
                  key={idx}
                  className="rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-xs dark:border-slate-700/80 dark:bg-slate-800/85"
                >
                  <div className="flex items-start justify-between gap-2">
                    <p className="font-bold text-slate-900 dark:text-slate-100">{item.question}</p>
                    <div className="flex shrink-0 items-center gap-1">
                      {item.rangeLabel && (
                        <span className="rounded bg-slate-200 px-1.5 py-0.5 text-[10px] font-medium text-slate-700 dark:bg-slate-700 dark:text-slate-200">
                          {item.rangeLabel}
                        </span>
                      )}
                      <Badge
                        className={
                          item.aiGenerated
                            ? 'border-indigo-200 bg-indigo-50 text-brand-indigo dark:border-indigo-700/60 dark:bg-indigo-950/70 dark:text-indigo-200'
                            : 'border-slate-200 bg-white text-slate-500 dark:border-slate-600 dark:bg-slate-700 dark:text-slate-200'
                        }
                      >
                        {item.aiGenerated ? 'AI' : 'Live'}
                      </Badge>
                    </div>
                  </div>
                  <FormattedAiAnswer text={item.answer} />
                  {item.chart && (
                    <div className="mt-2.5">
                      <AdminAssistantChart chart={item.chart} compact />
                    </div>
                  )}
                </div>
              ))
            )}
          </div>
        </div>
        )}
      </div>

      {/* Categories, Top Shops & Action Queues */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        {/* Top Categories */}
        <div className="card p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-bold text-slate-900">Top Categories</h2>
            <Link
              to="/admin/categories"
              className="text-xs font-semibold text-brand-violet hover:underline"
            >
              Manage
            </Link>
          </div>
          {topCategories.length === 0 ? (
            <p className="mt-4 text-xs text-slate-500">No category insights yet.</p>
          ) : (
            <div className="mt-4 space-y-3.5">
              {topCategories.map((cat) => {
                const widthPct = Math.max(
                  6,
                  Math.round(((Number(cat.totalAppointments) || 0) / maxCatBookings) * 100)
                );
                return (
                  <div key={cat.categoryId || cat.categoryName}>
                    <div className="flex items-center justify-between text-xs">
                      <span className="font-semibold text-slate-800">{cat.categoryName}</span>
                      <span className="text-slate-500">
                        {cat.approvedShops} shops · {cat.totalAppointments} bookings
                      </span>
                    </div>
                    <div className="mt-1.5 h-2 overflow-hidden rounded-full bg-slate-100">
                      <div
                        className="h-full rounded-full bg-gradient-to-r from-brand-indigo to-brand-teal"
                        style={{ width: `${widthPct}%` }}
                      />
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Top Performing Shops */}
        <div className="card p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-bold text-slate-900">Top Shops</h2>
            <Link
              to="/admin/shops"
              className="text-xs font-semibold text-brand-violet hover:underline"
            >
              View all
            </Link>
          </div>
          {topShops.length === 0 ? (
            <p className="mt-4 text-xs text-slate-500">No approved shops yet.</p>
          ) : (
            <div className="mt-4 space-y-2.5">
              {topShops.map((shop) => (
                <Link
                  key={shop.shopId}
                  to={`/admin/shops/${shop.shopId}`}
                  className="flex items-center justify-between rounded-xl border border-slate-100 p-2.5 transition hover:border-indigo-200 hover:bg-slate-50"
                >
                  <div className="min-w-0 pr-2">
                    <p className="truncate text-xs font-bold text-slate-900">{shop.shopName}</p>
                    <p className="truncate text-[11px] text-slate-500">{shop.categoryName}</p>
                  </div>
                  <div className="shrink-0 text-right">
                    <p className="inline-flex items-center gap-0.5 text-xs font-bold text-slate-800">
                      <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
                      {Number(shop.avgRating || 0).toFixed(1)}
                    </p>
                    <p className="text-[11px] text-slate-500">
                      {shop.totalAppointments} bookings
                      {shop.openComplaints > 0 ? ` · ${shop.openComplaints} alert` : ''}
                    </p>
                  </div>
                </Link>
              ))}
            </div>
          )}
        </div>

        {/* Priority Queue */}
        <div className="card p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-bold text-slate-900">Priority Queue</h2>
            <Link
              to="/admin/shops?status=PENDING"
              className="text-xs font-semibold text-brand-violet hover:underline"
            >
              Review
            </Link>
          </div>

          <div className="mt-4 space-y-4">
            <div>
              <p className="mb-2 text-[11px] font-bold uppercase tracking-wide text-slate-400">
                Pending Shops ({pendingPreview.length})
              </p>
              {pendingPreview.length === 0 ? (
                <p className="text-xs text-slate-500">All submissions reviewed.</p>
              ) : (
                <div className="space-y-2">
                  {pendingPreview.slice(0, 3).map((s) => (
                  <Link
                    key={s.shopId}
                    to={`/admin/shops/${s.shopId}`}
                    className="flex items-center justify-between rounded-lg border border-amber-200/60 bg-amber-50 px-3 py-2 text-xs transition hover:bg-amber-100 dark:border-amber-800/50 dark:bg-amber-950/35 dark:hover:bg-amber-950/55"
                  >
                    <div className="min-w-0 pr-2">
                      <p className="truncate font-semibold text-slate-900 dark:text-slate-100">
                        {s.shopName}
                      </p>
                      <p className="truncate text-[11px] text-slate-500 dark:text-slate-400">
                        {s.ownerName} · {s.location}
                      </p>
                    </div>
                    <ArrowRight className="h-3.5 w-3.5 shrink-0 text-amber-600 dark:text-amber-400" />
                  </Link>
                  ))}
                </div>
              )}
            </div>

            <div>
              <div className="mb-2 flex items-center justify-between">
                <p className="text-[11px] font-bold uppercase tracking-wide text-slate-400">
                  Open Complaints ({complaintsPreview.length})
                </p>
                {complaintsPreview.length > 0 && (
                  <Link
                    to="/admin/complaints"
                    className="text-[11px] font-semibold text-brand-coral hover:underline"
                  >
                    Open all
                  </Link>
                )}
              </div>
              {complaintsPreview.length === 0 ? (
                <p className="text-xs text-slate-500">No open complaints right now.</p>
              ) : (
                <div className="space-y-2">
                  {complaintsPreview.slice(0, 2).map((c) => (
                    <Link
                      key={c.complaintId}
                      to="/admin/complaints"
                      className="block rounded-lg border border-rose-200/60 bg-rose-50 px-3 py-2 text-xs transition hover:bg-rose-100 dark:border-rose-800/50 dark:bg-rose-950/35 dark:hover:bg-rose-950/55"
                    >
                      <p className="font-semibold text-slate-900 dark:text-slate-100">{c.shopName}</p>
                      <p className="mt-0.5 line-clamp-1 text-[11px] text-slate-600 dark:text-slate-300">
                        {c.description}
                      </p>
                    </Link>
                  ))}
                </div>
              )}
            </div>
          </div>
        </div>
      </div>

      {/* Quick Actions */}
      <div className="card flex flex-wrap items-center justify-between gap-3 p-5">
        <div>
          <h2 className="text-sm font-bold text-slate-900">Quick Actions</h2>
          <p className="text-xs text-slate-500">Jump straight to core administration workflows.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link to="/admin/shops" className="btn-primary text-xs">
            Review Shops
          </Link>
          <Link to="/admin/complaints" className="btn-secondary text-xs">
            Handle Complaints
          </Link>
          <Link to="/admin/categories" className="btn-secondary text-xs">
            Manage Categories
          </Link>
          <Link to="/admin/users" className="btn-secondary text-xs">
            Manage Users
          </Link>
        </div>
      </div>
    </div>
  );
}
