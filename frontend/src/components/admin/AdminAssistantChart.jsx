import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowUpRight, TrendingDown } from 'lucide-react';

const TONE_STYLES = {
  violet: 'border-violet-200 bg-violet-50/70 text-violet-900 dark:border-violet-800/50 dark:bg-violet-950/35 dark:text-violet-100',
  indigo: 'border-indigo-200 bg-indigo-50/70 text-indigo-900 dark:border-indigo-800/50 dark:bg-indigo-950/35 dark:text-indigo-100',
  teal: 'border-teal-200 bg-teal-50/70 text-teal-900 dark:border-teal-800/50 dark:bg-teal-950/35 dark:text-teal-100',
  rose: 'border-rose-200 bg-rose-50/70 text-rose-900 dark:border-rose-800/50 dark:bg-rose-950/35 dark:text-rose-100',
  amber: 'border-amber-200 bg-amber-50/70 text-amber-900 dark:border-amber-800/50 dark:bg-amber-950/35 dark:text-amber-100',
  slate: 'border-slate-200 bg-slate-50 text-slate-900 dark:border-slate-700 dark:bg-slate-800/70 dark:text-slate-100',
};

export function formatChartValue(value, prefix = '', suffix = '') {
  const num = Number(value) || 0;
  if (prefix === '₹') {
    return `₹${Math.round(num).toLocaleString('en-IN')}${suffix}`;
  }
  const formatted = Number.isInteger(num) ? num.toLocaleString('en-IN') : num.toFixed(2).replace(/\.?0+$/, '');
  return `${prefix}${formatted}${suffix}`;
}

export function AssistantMetricPills({ metrics = [], compact = false }) {
  if (!metrics || metrics.length === 0) return null;
  return (
    <div className={`grid gap-2.5 ${compact ? 'grid-cols-2' : 'grid-cols-2 sm:grid-cols-4'}`}>
      {metrics.map((m, idx) => (
        <div
          key={`${m.label}-${idx}`}
          className={`rounded-xl border p-3 ${TONE_STYLES[m.tone] || TONE_STYLES.slate}`}
        >
          <p className="text-[10px] font-bold uppercase tracking-wider opacity-75">{m.label}</p>
          <p className={`mt-1 truncate font-extrabold ${compact ? 'text-sm' : 'text-lg'}`}>
            {m.value}
          </p>
          {m.sub && <p className="mt-0.5 truncate text-[11px] opacity-80">{m.sub}</p>}
        </div>
      ))}
    </div>
  );
}

export default function AdminAssistantChart({ chart, compact = false }) {
  if (!chart || !chart.points || chart.points.length === 0 || chart.type === 'NONE') {
    return null;
  }

  const points = compact ? chart.points.slice(0, 5) : chart.points;
  const prefix = chart.valuePrefix || '';
  const suffix = chart.valueSuffix || '';

  if (chart.type === 'STACKED_BAR') {
    const maxTotal = Math.max(
      1,
      ...points.map((p) => (Number(p.value) || 0) + (Number(p.secondaryValue) || 0) + (Number(p.tertiaryValue) || 0))
    );
    const [l1 = 'Completed', l2 = 'Confirmed', l3 = 'Cancelled'] = chart.seriesLabels || [];

    return (
      <div className="rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-700/80 dark:bg-slate-900/60">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <h4 className="text-sm font-bold text-slate-900 dark:text-white">{chart.title}</h4>
            {chart.subtitle && <p className="text-[11px] text-slate-500">{chart.subtitle}</p>}
          </div>
          <div className="flex flex-wrap items-center gap-3 text-[11px] font-medium text-slate-500">
            <span className="inline-flex items-center gap-1">
              <span className="h-2.5 w-2.5 rounded-sm bg-brand-teal" /> {l1}
            </span>
            <span className="inline-flex items-center gap-1">
              <span className="h-2.5 w-2.5 rounded-sm bg-brand-violet" /> {l2}
            </span>
            <span className="inline-flex items-center gap-1">
              <span className="h-2.5 w-2.5 rounded-sm bg-rose-400" /> {l3}
            </span>
          </div>
        </div>
        <div className="mt-4 overflow-x-auto pb-1">
          <div className={`flex ${compact ? 'h-32' : 'h-44'} min-w-[280px] items-end gap-2`}>
            {points.map((p, idx) => {
              const v1 = Number(p.value) || 0;
              const v2 = Number(p.secondaryValue) || 0;
              const v3 = Number(p.tertiaryValue) || 0;
              const total = v1 + v2 + v3;
              const heightPct = total === 0 ? 4 : Math.max(12, Math.round((total / maxTotal) * 100));
              const h1 = total ? Math.round((v1 / total) * 100) : 0;
              const h3 = total ? Math.round((v3 / total) * 100) : 0;
              const h2 = Math.max(0, 100 - h1 - h3);

              return (
                <div key={`${p.label}-${idx}`} className="group relative flex flex-1 flex-col items-center gap-1.5">
                  <div className="pointer-events-none absolute -top-9 z-10 hidden whitespace-nowrap rounded-lg bg-slate-900 px-2 py-1 text-[10px] font-medium text-white shadow-lg group-hover:block">
                    {p.label}: {v1} {l1.toLowerCase()}, {v2} {l2.toLowerCase()}, {v3} {l3.toLowerCase()}
                  </div>
                  <span className="text-[11px] font-bold text-slate-600 dark:text-slate-300">{total}</span>
                  <div className={`flex ${compact ? 'h-20' : 'h-32'} w-full items-end justify-center rounded-lg bg-slate-50 px-1 pb-1 dark:bg-slate-800/60`}>
                    <div
                      className={`flex w-full max-w-[36px] flex-col-reverse overflow-hidden rounded-md ${
                        total === 0 ? 'bg-slate-200 dark:bg-slate-700' : ''
                      }`}
                      style={{ height: `${heightPct}%` }}
                    >
                      {total > 0 && (
                        <>
                          {h1 > 0 && <div className="w-full bg-brand-teal" style={{ height: `${h1}%` }} />}
                          {h2 > 0 && <div className="w-full bg-brand-violet" style={{ height: `${h2}%` }} />}
                          {h3 > 0 && <div className="w-full bg-rose-400" style={{ height: `${h3}%` }} />}
                        </>
                      )}
                    </div>
                  </div>
                  <span className="whitespace-nowrap text-[10px] font-semibold text-slate-500">{p.label}</span>
                </div>
              );
            })}
          </div>
        </div>
      </div>
    );
  }

  if (chart.type === 'COMPARISON') {
    const maxVal = Math.max(
      5,
      ...points.flatMap((p) => [Number(p.value) || 0, Number(p.secondaryValue) || 0])
    );
    const [recentLabel = 'Recent', priorLabel = 'Prior'] = chart.seriesLabels || [];

    return (
      <div className="rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-700/80 dark:bg-slate-900/60">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <h4 className="text-sm font-bold text-slate-900 dark:text-white">{chart.title}</h4>
            {chart.subtitle && <p className="text-[11px] text-slate-500">{chart.subtitle}</p>}
          </div>
          <div className="flex items-center gap-3 text-[11px] font-medium text-slate-500">
            <span className="inline-flex items-center gap-1">
              <span className="h-2.5 w-2.5 rounded-sm bg-slate-400" /> {priorLabel}
            </span>
            <span className="inline-flex items-center gap-1">
              <span className="h-2.5 w-2.5 rounded-sm bg-rose-500" /> {recentLabel}
            </span>
          </div>
        </div>

        <div className="mt-4 space-y-3.5">
          {points.map((p, idx) => {
            const recentPct = Math.max(4, Math.round(((Number(p.value) || 0) / maxVal) * 100));
            const priorPct = Math.max(4, Math.round(((Number(p.secondaryValue) || 0) / maxVal) * 100));
            return (
              <div key={`${p.label}-${idx}`} className="space-y-1.5">
                <div className="flex items-center justify-between gap-2 text-xs">
                  <div className="min-w-0">
                    {p.linkPath ? (
                      <Link
                        to={p.linkPath}
                        className="inline-flex items-center gap-1 font-bold text-slate-900 hover:text-brand-violet dark:text-white"
                      >
                        <span className="truncate">{p.label}</span>
                        <ArrowUpRight className="h-3 w-3 shrink-0" />
                      </Link>
                    ) : (
                      <span className="truncate font-bold text-slate-900 dark:text-white">{p.label}</span>
                    )}
                    {p.sublabel && <p className="truncate text-[11px] text-slate-500">{p.sublabel}</p>}
                  </div>
                  {p.delta && (
                    <span className="inline-flex shrink-0 items-center gap-0.5 rounded-full bg-rose-50 px-2 py-0.5 text-[11px] font-bold text-rose-700 dark:bg-rose-950/50 dark:text-rose-300">
                      <TrendingDown className="h-3 w-3" /> {p.delta}
                    </span>
                  )}
                </div>
                <div className="space-y-1">
                  <div className="flex items-center gap-2 text-[10px]">
                    <span className="w-16 shrink-0 text-slate-500">{priorLabel}</span>
                    <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
                      <div className="h-full rounded-full bg-slate-400" style={{ width: `${priorPct}%` }} />
                    </div>
                    <span className="w-12 shrink-0 text-right font-semibold text-slate-600 dark:text-slate-300">
                      {formatChartValue(p.secondaryValue, prefix, suffix)}
                    </span>
                  </div>
                  <div className="flex items-center gap-2 text-[10px]">
                    <span className="w-16 shrink-0 text-rose-600 dark:text-rose-400">{recentLabel}</span>
                    <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
                      <div className="h-full rounded-full bg-rose-500" style={{ width: `${recentPct}%` }} />
                    </div>
                    <span className="w-12 shrink-0 text-right font-bold text-rose-600 dark:text-rose-400">
                      {formatChartValue(p.value, prefix, suffix)}
                    </span>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      </div>
    );
  }

  // Default: ranked horizontal BAR chart
  const maxVal = Math.max(1, ...points.map((p) => Number(p.value) || 0));

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-700/80 dark:bg-slate-900/60">
      <div className="mb-3">
        <h4 className="text-sm font-bold text-slate-900 dark:text-white">{chart.title}</h4>
        {chart.subtitle && <p className="text-[11px] text-slate-500">{chart.subtitle}</p>}
      </div>
      <div className="space-y-3">
        {points.map((p, idx) => {
          const val = Number(p.value) || 0;
          const pct = val === 0 ? 2 : Math.max(6, Math.round((val / maxVal) * 100));
          const isTop = idx === 0 && val > 0;
          return (
            <div key={`${p.label}-${idx}`} className="space-y-1">
              <div className="flex items-baseline justify-between gap-2 text-xs">
                <div className="min-w-0">
                  {p.linkPath ? (
                    <Link
                      to={p.linkPath}
                      className="inline-flex items-center gap-1 font-semibold text-slate-800 hover:text-brand-violet dark:text-slate-100"
                    >
                      <span className="truncate">{p.label}</span>
                      <ArrowUpRight className="h-3 w-3 shrink-0 opacity-60" />
                    </Link>
                  ) : (
                    <span className="truncate font-semibold text-slate-800 dark:text-slate-100">
                      {p.label}
                    </span>
                  )}
                  {p.sublabel && (
                    <p className="truncate text-[10px] text-slate-500">{p.sublabel}</p>
                  )}
                </div>
                <div className="flex shrink-0 items-center gap-2">
                  {p.delta && (
                    <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-medium text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                      {p.delta}
                    </span>
                  )}
                  <span className="font-extrabold text-slate-900 dark:text-white">
                    {formatChartValue(val, prefix, suffix)}
                  </span>
                </div>
              </div>
              <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-100 dark:bg-slate-800">
                <div
                  className={`h-full rounded-full transition-all duration-500 ${
                    isTop
                      ? 'bg-gradient-to-r from-brand-indigo to-brand-violet'
                      : 'bg-brand-violet/70'
                  }`}
                  style={{ width: `${pct}%` }}
                />
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
