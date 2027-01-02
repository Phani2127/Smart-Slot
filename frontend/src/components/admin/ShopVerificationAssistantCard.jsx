import React, { useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  ClipboardCopy,
  Info,
  RefreshCw,
  ShieldCheck,
  Sparkles,
  XCircle,
} from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import Badge from '../common/Badge';
import Button from '../common/Button';
import ErrorBanner from '../common/ErrorBanner';
import { useToast } from '../common/ToastContext';
import { formatDate, formatTime } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

const REC_STYLES = {
  READY_TO_APPROVE: {
    label: 'Ready to Approve',
    className:
      'border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-700/60 dark:bg-emerald-950/60 dark:text-emerald-200',
    ringColor: 'text-emerald-600 dark:text-emerald-400',
  },
  REVIEW_CAREFULLY: {
    label: 'Review Carefully',
    className:
      'border-amber-200 bg-amber-50 text-amber-700 dark:border-amber-700/60 dark:bg-amber-950/60 dark:text-amber-200',
    ringColor: 'text-amber-600 dark:text-amber-400',
  },
  NEEDS_CORRECTION: {
    label: 'Needs Correction',
    className:
      'border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-700/60 dark:bg-rose-950/60 dark:text-rose-200',
    ringColor: 'text-rose-600 dark:text-rose-400',
  },
};

const SEV_STYLES = {
  HIGH: 'border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-800/60 dark:bg-rose-950/50 dark:text-rose-200',
  MEDIUM:
    'border-amber-200 bg-amber-50 text-amber-700 dark:border-amber-800/60 dark:bg-amber-950/50 dark:text-amber-200',
  LOW: 'border-slate-200 bg-slate-100 text-slate-600 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300',
};

export default function ShopVerificationAssistantCard({ shopId, onUseFeedback }) {
  const toast = useToast();
  const [report, setReport] = useState(null);
  const [running, setRunning] = useState(false);
  const [error, setError] = useState(null);

  const runVerification = async () => {
    setRunning(true);
    setError(null);
    try {
      const data = await adminApi.verifyShopWithAi(shopId);
      setReport(data);
      toast.success('Verification report ready.');
    } catch (err) {
      setError(extractErrorMessage(err, 'Could not run AI verification assistant.'));
    } finally {
      setRunning(false);
    }
  };

  const handleCopyQuestions = async () => {
    if (!report?.suggestedQuestionsForOwner?.length) return;
    const text = report.suggestedQuestionsForOwner.map((q, i) => `${i + 1}. ${q}`).join('\n');
    try {
      await navigator.clipboard.writeText(text);
      toast.success('Follow-up questions copied!');
    } catch {
      toast.error('Could not copy text.');
    }
  };

  const rec = REC_STYLES[report?.recommendation] || REC_STYLES.REVIEW_CAREFULLY;

  return (
    <div className="card overflow-hidden border-indigo-200/80 dark:border-indigo-900/60">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3 bg-gradient-to-r from-brand-indigo via-indigo-900 to-brand-violet px-5 py-4 text-white">
        <div className="flex items-start gap-3">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-white/15">
            <Sparkles className="h-5 w-5 text-white" />
          </div>
          <div>
            <h2 className="text-sm font-extrabold sm:text-base">
              AI Shop Verification Assistant
            </h2>
            <p className="text-xs text-indigo-100">
              Extracts application details, flags missing fields &amp; inconsistencies, and
              summarizes for you. Final approval always stays with the admin.
            </p>
          </div>
        </div>
        <Button
          size="sm"
          variant="secondary"
          icon={report ? RefreshCw : Sparkles}
          loading={running}
          onClick={runVerification}
          className="border-white/25 bg-white text-brand-indigo hover:bg-indigo-50"
        >
          {report ? 'Re-run Check' : 'Run AI Verification'}
        </Button>
      </div>

      <div className="space-y-5 p-5">
        <ErrorBanner message={error} onDismiss={() => setError(null)} />

        {!report ? (
          <div className="flex flex-wrap items-center gap-3 rounded-xl border border-dashed border-indigo-200 bg-indigo-50/40 px-4 py-4 text-xs text-slate-600 dark:border-indigo-900/60 dark:bg-indigo-950/25 dark:text-slate-300">
            <Info className="h-4 w-4 shrink-0 text-brand-violet" />
            <span>
              Click <strong>Run AI Verification</strong> to extract business details, check
              completeness, detect conflicting information (duplicate names, missing staff
              assignments, invalid hours, placeholder coordinates, or category mismatches), and
              generate a concise summary.
            </span>
          </div>
        ) : (
          <>
            {/* Score + Recommendation + Summary */}
            <div className="flex flex-col gap-4 rounded-xl border border-brand-border bg-slate-50/70 p-4 dark:border-slate-800 dark:bg-slate-900/60 sm:flex-row sm:items-center">
              <div className="flex shrink-0 items-center gap-3">
                <div className="flex h-16 w-16 flex-col items-center justify-center rounded-2xl border-2 border-current bg-white shadow-sm dark:bg-slate-950">
                  <span className={`text-xl font-extrabold leading-none ${rec.ringColor}`}>
                    {report.readinessScore}
                  </span>
                  <span className="mt-0.5 text-[10px] font-semibold uppercase text-slate-400">
                    / 100
                  </span>
                </div>
                <div>
                  <Badge className={rec.className}>{rec.label}</Badge>
                  <p className="mt-1 text-[11px] text-slate-400">
                    {report.modelLabel} · {formatDate(report.analyzedAt)},{' '}
                    {formatTime(report.analyzedAt)}
                  </p>
                </div>
              </div>
              <div className="min-w-0 flex-1 border-t border-slate-200 pt-3 text-sm leading-relaxed text-slate-700 dark:border-slate-800 dark:text-slate-200 sm:border-l sm:border-t-0 sm:pl-4 sm:pt-0">
                {report.summary}
              </div>
            </div>

            {/* Extracted Information */}
            {report.extracted && (
              <div>
                <p className="mb-2 text-[11px] font-bold uppercase tracking-wide text-slate-500">
                  Extracted Application Info
                </p>
                <div className="grid grid-cols-2 gap-2.5 text-xs sm:grid-cols-3 lg:grid-cols-5">
                  {[
                    ['Business', report.extracted.businessName],
                    ['Category', report.extracted.category],
                    ['Phone', report.extracted.contactPhone],
                    ['Owner', report.extracted.ownerName],
                    ['Price Range', report.extracted.priceRange],
                    ['Photos', `${report.extracted.photoCount} uploaded`],
                    [
                      'Services',
                      `${report.extracted.activeServiceCount}/${report.extracted.serviceCount} active`,
                    ],
                    [
                      'Staff',
                      `${report.extracted.activeEmployeeCount}/${report.extracted.employeeCount} active`,
                    ],
                    ['Open Days', `${report.extracted.openDaysCount} / 7 days`],
                    ['Timezone', report.extracted.timezone],
                  ].map(([label, val]) => (
                    <div
                      key={label}
                      className="rounded-lg border border-brand-border bg-white px-3 py-2 dark:border-slate-800 dark:bg-slate-900"
                    >
                      <p className="text-[10px] font-semibold uppercase text-slate-400">{label}</p>
                      <p className="mt-0.5 truncate font-semibold text-slate-800 dark:text-slate-100">
                        {val || '—'}
                      </p>
                    </div>
                  ))}
                </div>
              </div>
            )}

            {/* Missing Fields & Inconsistencies */}
            <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
              {/* Missing Required / Recommended Fields */}
              <div className="rounded-xl border border-brand-border bg-white p-4 dark:border-slate-800 dark:bg-slate-900">
                <p className="mb-2.5 flex items-center gap-1.5 text-xs font-bold text-slate-800 dark:text-slate-100">
                  {report.missingFields?.length ? (
                    <AlertTriangle className="h-4 w-4 text-amber-500" />
                  ) : (
                    <CheckCircle2 className="h-4 w-4 text-emerald-500" />
                  )}
                  Missing Fields ({report.missingFields?.length || 0})
                </p>
                {report.missingFields?.length ? (
                  <ul className="space-y-1.5 text-xs text-slate-700 dark:text-slate-300">
                    {report.missingFields.map((f) => (
                      <li
                        key={f}
                        className="flex items-center gap-2 rounded-lg bg-amber-50/80 px-2.5 py-1.5 text-amber-800 dark:bg-amber-950/35 dark:text-amber-200"
                      >
                        <XCircle className="h-3.5 w-3.5 shrink-0" /> {f}
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="text-xs text-emerald-700 dark:text-emerald-300">
                    All required and recommended application fields are filled.
                  </p>
                )}
              </div>

              {/* Inconsistencies */}
              <div className="rounded-xl border border-brand-border bg-white p-4 dark:border-slate-800 dark:bg-slate-900">
                <p className="mb-2.5 flex items-center gap-1.5 text-xs font-bold text-slate-800 dark:text-slate-100">
                  {report.inconsistencies?.length ? (
                    <AlertTriangle className="h-4 w-4 text-rose-500" />
                  ) : (
                    <ShieldCheck className="h-4 w-4 text-emerald-500" />
                  )}
                  Inconsistencies Found ({report.inconsistencies?.length || 0})
                </p>
                {report.inconsistencies?.length ? (
                  <div className="space-y-2">
                    {report.inconsistencies.map((item, idx) => (
                      <div
                        key={`${item.title}-${idx}`}
                        className="rounded-lg border border-slate-100 bg-slate-50/70 p-2.5 text-xs dark:border-slate-800 dark:bg-slate-950/50"
                      >
                        <div className="flex flex-wrap items-center gap-2">
                          <Badge className={SEV_STYLES[item.severity] || SEV_STYLES.MEDIUM}>
                            {item.severity}
                          </Badge>
                          <span className="font-bold text-slate-800 dark:text-slate-100">
                            {item.title}
                          </span>
                        </div>
                        <p className="mt-1 text-slate-600 dark:text-slate-300">{item.detail}</p>
                      </div>
                    ))}
                  </div>
                ) : (
                  <p className="text-xs text-emerald-700 dark:text-emerald-300">
                    No business inconsistencies detected.
                  </p>
                )}
              </div>
            </div>

            {/* Highlights & Suggested Questions */}
            <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
              {report.highlights?.length > 0 && (
                <div className="rounded-xl border border-emerald-100 bg-emerald-50/40 p-3.5 dark:border-emerald-900/40 dark:bg-emerald-950/20">
                  <p className="mb-2 text-[11px] font-bold uppercase tracking-wide text-emerald-700 dark:text-emerald-300">
                    Verified Highlights
                  </p>
                  <div className="flex flex-wrap gap-1.5">
                    {report.highlights.map((h) => (
                      <span
                        key={h}
                        className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-white px-2.5 py-0.5 text-[11px] font-medium text-emerald-700 dark:border-emerald-800/60 dark:bg-slate-900 dark:text-emerald-300"
                      >
                        <CheckCircle2 className="h-3 w-3" /> {h}
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {report.suggestedQuestionsForOwner?.length > 0 && (
                <div className="rounded-xl border border-indigo-100 bg-indigo-50/40 p-3.5 dark:border-indigo-900/50 dark:bg-indigo-950/25">
                  <div className="mb-2 flex items-center justify-between gap-2">
                    <p className="text-[11px] font-bold uppercase tracking-wide text-brand-indigo dark:text-indigo-300">
                      Suggested Follow-up for Owner
                    </p>
                    <div className="flex gap-1.5">
                      <button
                        type="button"
                        onClick={handleCopyQuestions}
                        className="inline-flex items-center gap-1 rounded-md bg-white px-2 py-0.5 text-[10px] font-semibold text-brand-violet shadow-sm hover:bg-indigo-50 dark:bg-slate-900"
                      >
                        <ClipboardCopy className="h-3 w-3" /> Copy
                      </button>
                      {onUseFeedback && (
                        <button
                          type="button"
                          onClick={() =>
                            onUseFeedback(report.suggestedQuestionsForOwner.join(' '))
                          }
                          className="inline-flex items-center gap-1 rounded-md bg-brand-violet px-2 py-0.5 text-[10px] font-semibold text-white hover:bg-brand-violet-hover"
                        >
                          Reject with Notes
                        </button>
                      )}
                    </div>
                  </div>
                  <ul className="space-y-1 text-xs text-slate-700 dark:text-slate-200">
                    {report.suggestedQuestionsForOwner.map((q) => (
                      <li key={q}>• {q}</li>
                    ))}
                  </ul>
                </div>
              )}
            </div>

            <p className="text-center text-[11px] text-slate-400">
              Advisory summary only — please review the details below before making the final
              Approve or Reject decision.
            </p>
          </>
        )}
      </div>
    </div>
  );
}
