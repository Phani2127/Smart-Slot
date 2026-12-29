import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, LayoutDashboard, Settings, Sparkles } from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import Badge from '../../components/common/Badge';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import { useToast } from '../../components/common/ToastContext';
import { formatDate } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function AdminSettingsPage() {
  const toast = useToast();
  const [aiDashboardEnabled, setAiDashboardEnabled] = useState(true);
  const [updatedAt, setUpdatedAt] = useState(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  const loadSettings = () => {
    setLoading(true);
    setError(null);
    adminApi
      .getSettings()
      .then((data) => {
        setAiDashboardEnabled(Boolean(data?.aiDashboardEnabled));
        setUpdatedAt(data?.updatedAt || null);
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load settings.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadSettings();
  }, []);

  const handleToggleAiDashboard = async () => {
    if (saving) return;
    const nextValue = !aiDashboardEnabled;
    setSaving(true);
    setError(null);
    try {
      const updated = await adminApi.updateSettings({ aiDashboardEnabled: nextValue });
      setAiDashboardEnabled(Boolean(updated?.aiDashboardEnabled));
      setUpdatedAt(updated?.updatedAt || null);
      toast.success(
        nextValue
          ? 'AI Dashboard enabled. Your dashboard now shows AI insights & analyst.'
          : 'AI Dashboard disabled. Your dashboard now shows the standard view.'
      );
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to save setting.'));
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <Spinner fullPage label="Loading settings..." />;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-2 text-2xl font-extrabold text-slate-900">
            <Settings className="h-6 w-6 text-brand-violet" />
            Settings
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage platform administration preferences.
          </p>
        </div>
        <Link to="/admin" className="btn-secondary inline-flex items-center gap-1.5 text-xs">
          <ArrowLeft className="h-3.5 w-3.5" /> Back to Dashboard
        </Link>
      </div>

      <ErrorBanner message={error} onRetry={loadSettings} />

      <div className="card p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="max-w-2xl space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <Sparkles className="h-5 w-5 text-brand-violet" />
              <h2 className="text-base font-bold text-slate-900">Enable AI Dashboard</h2>
              <Badge
                className={
                  aiDashboardEnabled
                    ? 'border-teal-200 bg-teal-50 text-teal-700 dark:border-teal-700/60 dark:bg-teal-950/60 dark:text-teal-200'
                    : 'border-slate-200 bg-slate-100 text-slate-600 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
                }
              >
                {aiDashboardEnabled ? 'Enabled' : 'Disabled'}
              </Badge>
            </div>
            <p className="text-sm leading-relaxed text-slate-600">
              When turned on, the Admin Dashboard shows the <strong>Executive AI Briefing</strong>,
              platform health score ring, priority alerts, recommendations, and the interactive{' '}
              <strong>Ask AI Analyst</strong> panel. Turn it off anytime to switch to the standard
              metrics dashboard without AI calls.
            </p>
            {updatedAt && (
              <p className="text-xs text-slate-400">
                Last updated: {formatDate(updatedAt)}
              </p>
            )}
          </div>

          <button
            type="button"
            role="switch"
            aria-checked={aiDashboardEnabled}
            aria-label="Enable AI Dashboard"
            disabled={saving}
            onClick={handleToggleAiDashboard}
            className={`relative inline-flex h-7 w-[52px] shrink-0 cursor-pointer items-center rounded-full border-2 border-transparent transition-colors focus:outline-none focus:ring-2 focus:ring-brand-violet/40 disabled:cursor-not-allowed disabled:opacity-60 ${
              aiDashboardEnabled ? 'bg-brand-violet' : 'bg-slate-300 dark:bg-slate-700'
            }`}
          >
            <span
              className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition-transform ${
                aiDashboardEnabled ? 'translate-x-6' : 'translate-x-0.5'
              }`}
            />
          </button>
        </div>

        <div className="mt-5 grid grid-cols-1 gap-3 border-t border-slate-100 pt-5 sm:grid-cols-2">
          <div
            className={`rounded-xl border p-4 text-xs transition ${
              aiDashboardEnabled
                ? 'border-brand-violet bg-indigo-50/60 dark:border-indigo-700/70 dark:bg-indigo-950/35'
                : 'border-slate-200 bg-slate-50 opacity-75 dark:border-slate-700 dark:bg-slate-800/50'
            }`}
          >
            <p className="flex items-center gap-1.5 font-bold text-slate-900 dark:text-slate-100">
              <Sparkles className="h-3.5 w-3.5 text-brand-violet" /> AI-Powered Dashboard (ON)
            </p>
            <p className="mt-1 text-slate-600 dark:text-slate-300">
              Executive AI Briefing, Health Score ring, smart alerts, recommendations, Ask AI
              Analyst, plus all KPIs and charts.
            </p>
          </div>
          <div
            className={`rounded-xl border p-4 text-xs transition ${
              !aiDashboardEnabled
                ? 'border-brand-indigo bg-indigo-50/60 dark:border-indigo-700/70 dark:bg-indigo-950/35'
                : 'border-slate-200 bg-slate-50 opacity-75 dark:border-slate-700 dark:bg-slate-800/50'
            }`}
          >
            <p className="flex items-center gap-1.5 font-bold text-slate-900 dark:text-slate-100">
              <LayoutDashboard className="h-3.5 w-3.5 text-brand-indigo" /> Standard Dashboard (OFF)
            </p>
            <p className="mt-1 text-slate-600 dark:text-slate-300">
              Fast, classic view with KPIs, Today / This Week / This Month filters, booking chart,
              top categories, top shops, and priority queue. Zero AI calls.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
