import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import {
  CalendarCheck2,
  Clock,
  KeyRound,
  LogOut,
  Mail,
  MapPin,
  Receipt,
  RefreshCw,
  Send,
  ShieldCheck,
  User,
  XCircle,
} from 'lucide-react';
import { staffPortalApi } from '../../api/staffPortalApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import DevOtpBanner from '../../components/common/DevOtpBanner';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import ThemeToggle from '../../components/layout/ThemeToggle';
import BillGeneratorModal from '../../components/receipt/BillGeneratorModal';
import ReceiptViewModal from '../../components/receipt/ReceiptViewModal';
import { useToast } from '../../components/common/ToastContext';
import { getAppointmentStatus } from '../../utils/statusStyles';
import { formatDate, formatDuration, formatTime } from '../../utils/dateTime';
import { formatCurrency } from '../../utils/currency';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function StaffPortalPage() {
  const { token } = useParams();
  const toast = useToast();

  const [info, setInfo] = useState(null);
  const [infoLoading, setInfoLoading] = useState(true);
  const [infoError, setInfoError] = useState(null);

  // OTP state
  const [otpSent, setOtpSent] = useState(false);
  const [otpRecipients, setOtpRecipients] = useState([]);
  const [devOtp, setDevOtp] = useState(null);
  const [otpCode, setOtpCode] = useState('');
  const [otpSending, setOtpSending] = useState(false);
  const [otpVerifying, setOtpVerifying] = useState(false);
  const [otpError, setOtpError] = useState(null);

  // Queue state
  const [activeTab, setActiveTab] = useState('upcoming');
  const [upcoming, setUpcoming] = useState([]);
  const [history, setHistory] = useState([]);
  const [queueLoading, setQueueLoading] = useState(false);
  const [queueError, setQueueError] = useState(null);
  const [actingId, setActingId] = useState(null);
  const [cancelTarget, setCancelTarget] = useState(null);
  const [billTarget, setBillTarget] = useState(null);
  const [billSaving, setBillSaving] = useState(false);
  const [viewReceipt, setViewReceipt] = useState(null);
  const [viewReceiptApptId, setViewReceiptApptId] = useState(null);

  const loadInfo = () => {
    setInfoLoading(true);
    setInfoError(null);
    staffPortalApi
      .getInfo(token)
      .then((data) => setInfo(data))
      .catch((err) =>
        setInfoError(extractErrorMessage(err, 'This staff portal link is invalid or inactive.'))
      )
      .finally(() => setInfoLoading(false));
  };

  useEffect(() => {
    loadInfo();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [token]);

  const loadQueue = (silent = false) => {
    if (!silent) setQueueLoading(true);
    setQueueError(null);
    staffPortalApi
      .listAppointments(token)
      .then((data) => {
        setUpcoming(data?.upcoming || []);
        setHistory(data?.history || []);
      })
      .catch((err) => {
        if (err?.response?.status === 401) {
          setInfo((prev) => (prev ? { ...prev, authenticated: false } : prev));
          return;
        }
        if (!silent) setQueueError(extractErrorMessage(err, 'Could not load your customers.'));
      })
      .finally(() => {
        if (!silent) setQueueLoading(false);
      });
  };

  useEffect(() => {
    if (!info?.authenticated) return undefined;
    loadQueue(false);
    // Keep queue live so QR check-ins and new bookings surface automatically
    const timer = setInterval(() => loadQueue(true), 15000);
    return () => clearInterval(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [info?.authenticated, token]);

  const handleSendOtp = async () => {
    setOtpSending(true);
    setOtpError(null);
    try {
      const res = await staffPortalApi.sendOtp(token);
      setOtpSent(true);
      setOtpRecipients(res?.sentToMasked || []);
      setDevOtp(res?.devOtp || null);
      toast.success(res?.message || 'OTP sent!');
    } catch (err) {
      setOtpError(extractErrorMessage(err, 'Could not send OTP right now.'));
    } finally {
      setOtpSending(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    const clean = otpCode.replace(/\D/g, '');
    if (clean.length !== 6) {
      setOtpError('Enter the 6-digit OTP.');
      return;
    }
    setOtpVerifying(true);
    setOtpError(null);
    try {
      await staffPortalApi.verifyOtp(token, clean);
      setOtpCode('');
      setInfo((prev) => (prev ? { ...prev, authenticated: true } : prev));
      toast.success('Verified! Showing your assigned customers.');
    } catch (err) {
      setOtpError(extractErrorMessage(err, 'Invalid or expired OTP.'));
    } finally {
      setOtpVerifying(false);
    }
  };

  const handleLogout = async () => {
    try {
      await staffPortalApi.logout(token);
    } catch {
      // ignore
    }
    setUpcoming([]);
    setHistory([]);
    setOtpSent(false);
    setDevOtp(null);
    setOtpCode('');
    setInfo((prev) => (prev ? { ...prev, authenticated: false } : prev));
    toast.info('Signed out.');
  };

  const handleCompleteAndForward = async (appt) => {
    setActingId(appt.id);
    try {
      await staffPortalApi.completeAppointment(token, appt.id, 'Forwarded to owner for billing');
      toast.success(`Completed ${appt.customerName || appt.guestName || 'appointment'} and sent to owner for billing!`);
      loadQueue(true);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not mark appointment as completed.'));
    } finally {
      setActingId(null);
    }
  };

  const handleCompleteAndBill = async (payload) => {
    if (!billTarget) return;
    setBillSaving(true);
    try {
      const res = await staffPortalApi.completeAndBillAppointment(token, billTarget.id, payload);
      toast.success(`Completed & receipt ${res.receipt?.receiptNumber || ''} generated!`);
      setViewReceiptApptId(billTarget.id);
      setViewReceipt(res.receipt);
      setBillTarget(null);
      loadQueue(true);
    } finally {
      setBillSaving(false);
    }
  };

  const handleViewStaffReceipt = async (appt) => {
    try {
      const r = await staffPortalApi.getAppointmentReceipt(token, appt.id);
      if (r.paymentStatus === 'PENDING_BILL') {
        toast.info('Forwarded to the shop owner to finalize the bill.');
        return;
      }
      setViewReceiptApptId(appt.id);
      setViewReceipt(r);
    } catch {
      toast.info('No receipt generated for this appointment yet.');
    }
  };

  const handleCancel = async (reason) => {
    if (!cancelTarget) return;
    setActingId(cancelTarget.id);
    try {
      await staffPortalApi.cancelAppointment(
        token,
        cancelTarget.id,
        reason || 'Customer did not arrive'
      );
      toast.info('Appointment cancelled. Moving to next customer.');
      setCancelTarget(null);
      loadQueue(true);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not cancel appointment.'));
    } finally {
      setActingId(null);
    }
  };

  if (infoLoading) return <Spinner fullPage label="Loading staff portal..." />;

  if (infoError || !info) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-brand-canvas p-4">
        <div className="w-full max-w-md">
          <EmptyState
            icon={ShieldCheck}
            title="Staff Portal Unavailable"
            description={infoError || 'This staff link is invalid or has been replaced.'}
          />
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-brand-canvas">
      {/* Top Bar */}
      <header className="sticky top-0 z-20 border-b border-brand-border bg-white/95 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-4xl items-center justify-between gap-3 px-4 sm:px-6">
          <div className="flex min-w-0 items-center gap-2.5">
            <img src="/brand/smartslot-icon.svg" alt="SmartSlot" className="h-8 w-8 shrink-0" />
            <div className="min-w-0">
              <p className="truncate text-sm font-extrabold text-slate-900">{info.employeeName}</p>
              <p className="truncate text-[11px] text-slate-500">
                {info.shopName}
                {info.title ? ` · ${info.title}` : ''}
              </p>
            </div>
          </div>
          <div className="flex shrink-0 items-center gap-1.5">
            <ThemeToggle />
            {info.authenticated && (
              <>
                <Button
                  variant="secondary"
                  size="sm"
                  icon={RefreshCw}
                  loading={queueLoading}
                  onClick={() => loadQueue(false)}
                >
                  <span className="hidden sm:inline">Refresh</span>
                </Button>
                <Button variant="ghost" size="sm" icon={LogOut} onClick={handleLogout}>
                  <span className="hidden sm:inline">Sign Out</span>
                </Button>
              </>
            )}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-4xl px-4 py-6 sm:px-6">
        {!info.authenticated ? (
          /* OTP Login Card */
          <div className="mx-auto mt-6 max-w-md">
            <div className="card overflow-hidden">
              <div className="bg-gradient-to-r from-brand-indigo to-brand-violet p-6 text-white">
                <span className="inline-flex items-center gap-1 rounded-full bg-white/15 px-2.5 py-0.5 text-[11px] font-semibold">
                  <KeyRound className="h-3 w-3" /> Staff OTP Access
                </span>
                <h1 className="mt-2 text-2xl font-extrabold">Hi, {info.employeeName}</h1>
                <p className="mt-1 flex items-center gap-1 text-xs text-indigo-100">
                  <MapPin className="h-3.5 w-3.5" />
                  {info.shopName}
                  {[info.area, info.city].filter(Boolean).length > 0
                    ? ` · ${[info.area, info.city].filter(Boolean).join(', ')}`
                    : ''}
                </p>
              </div>

              <div className="space-y-4 p-6">
                <div className="flex items-start gap-2.5 rounded-xl border border-indigo-100 bg-indigo-50/60 p-3 text-xs text-slate-700 dark:border-indigo-900/50 dark:bg-indigo-950/35 dark:text-slate-200">
                  <Mail className="mt-0.5 h-4 w-4 shrink-0 text-brand-violet" />
                  <div>
                    <p className="font-semibold">No password required</p>
                    <p className="mt-0.5 text-slate-600 dark:text-slate-300">
                      Your 6-digit login code is sent to{' '}
                      {info.hasEmployeeEmail ? (
                        <>both your registered email and your shop owner&apos;s email.</>
                      ) : (
                        <>your shop owner&apos;s email. Ask them for the code.</>
                      )}
                    </p>
                  </div>
                </div>

                <ErrorBanner message={otpError} onDismiss={() => setOtpError(null)} />

                {!otpSent ? (
                  <Button
                    className="w-full"
                    size="lg"
                    icon={Mail}
                    loading={otpSending}
                    onClick={handleSendOtp}
                  >
                    Send 6-Digit OTP
                  </Button>
                ) : (
                  <form onSubmit={handleVerifyOtp} className="space-y-4">
                    {otpRecipients.length > 0 && (
                      <p className="text-center text-xs text-teal-700 dark:text-teal-300">
                        OTP sent to <strong>{otpRecipients.join(' & ')}</strong> (valid 10 min)
                      </p>
                    )}
                    <DevOtpBanner
                      otp={devOtp}
                      label="Staff Login OTP"
                      onUse={(code) => setOtpCode(code)}
                    />
                    <div>
                      <label className="mb-1.5 block text-xs font-semibold text-slate-600">
                        Enter 6-digit OTP
                      </label>
                      <input
                        type="text"
                        inputMode="numeric"
                        maxLength={6}
                        autoFocus
                        value={otpCode}
                        onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                        placeholder="000000"
                        className="input-field py-3 text-center font-mono text-2xl font-bold tracking-[0.4em]"
                      />
                    </div>
                    <Button
                      type="submit"
                      className="w-full"
                      size="lg"
                      icon={ShieldCheck}
                      loading={otpVerifying}
                      disabled={otpCode.length !== 6}
                    >
                      Verify &amp; Open My Queue
                    </Button>
                    <button
                      type="button"
                      disabled={otpSending}
                      onClick={handleSendOtp}
                      className="w-full text-center text-xs font-semibold text-brand-violet hover:underline disabled:opacity-50"
                    >
                      {otpSending ? 'Sending...' : 'Resend OTP'}
                    </button>
                  </form>
                )}
              </div>
            </div>
          </div>
        ) : (
          /* Authenticated Employee Queue View */
          <div className="space-y-5">
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
              <div className="card p-4">
                <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">
                  Upcoming
                </p>
                <p className="mt-1 text-2xl font-extrabold text-brand-indigo">{upcoming.length}</p>
              </div>
              <div className="card p-4">
                <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">
                  Checked In
                </p>
                <p className="mt-1 text-2xl font-extrabold text-emerald-600 dark:text-emerald-400">
                  {upcoming.filter((a) => a.checkedInAt).length}
                </p>
              </div>
              <div className="card col-span-2 p-4 sm:col-span-1">
                <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">
                  Completed / Cancelled
                </p>
                <p className="mt-1 text-2xl font-extrabold text-slate-700 dark:text-slate-200">
                  {history.length}
                </p>
              </div>
            </div>

            {/* Tabs */}
            <div className="flex gap-1 border-b border-brand-border">
              <button
                type="button"
                onClick={() => setActiveTab('upcoming')}
                className={`border-b-2 px-4 py-2.5 text-sm font-semibold transition ${
                  activeTab === 'upcoming'
                    ? 'border-brand-violet text-brand-violet'
                    : 'border-transparent text-slate-500 hover:text-slate-800'
                }`}
              >
                Upcoming Customers ({upcoming.length})
              </button>
              <button
                type="button"
                onClick={() => setActiveTab('history')}
                className={`border-b-2 px-4 py-2.5 text-sm font-semibold transition ${
                  activeTab === 'history'
                    ? 'border-brand-violet text-brand-violet'
                    : 'border-transparent text-slate-500 hover:text-slate-800'
                }`}
              >
                Completed &amp; Cancelled ({history.length})
              </button>
            </div>

            <ErrorBanner message={queueError} onRetry={() => loadQueue(false)} />

            {queueLoading && upcoming.length === 0 && history.length === 0 ? (
              <Spinner label="Loading your customers..." />
            ) : activeTab === 'upcoming' ? (
              upcoming.length === 0 ? (
                <EmptyState
                  icon={CalendarCheck2}
                  title="No upcoming customers"
                  description="You're all caught up! New bookings assigned to you will appear here automatically."
                />
              ) : (
                <div className="space-y-3">
                  {upcoming.map((appt, idx) => {
                    const isNext = idx === 0;
                    const customerLabel = appt.customerName || appt.guestName || 'Guest';
                    return (
                      <div
                        key={appt.id}
                        className={`card p-5 transition ${
                          isNext
                            ? 'border-2 border-brand-teal ring-2 ring-brand-teal/15'
                            : ''
                        }`}
                      >
                        <div className="flex flex-wrap items-start justify-between gap-2">
                          <div className="min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              {isNext && (
                                <Badge className="border-brand-teal bg-brand-teal text-white">
                                  NEXT CUSTOMER
                                </Badge>
                              )}
                              {appt.checkedInAt && (
                                <Badge className="border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-700/60 dark:bg-emerald-950/60 dark:text-emerald-200">
                                  Checked In · {formatTime(appt.checkedInAt)}
                                </Badge>
                              )}
                              {appt.bookingSource === 'WALK_IN' && (
                                <Badge className="border-orange-200 bg-orange-50 text-orange-700">
                                  Walk-in
                                </Badge>
                              )}
                            </div>
                            <h3 className="mt-2 flex items-center gap-1.5 text-lg font-extrabold text-slate-900">
                              <User className="h-4 w-4 text-brand-indigo" />
                              {customerLabel}
                            </h3>
                            <p className="text-sm font-medium text-brand-violet">
                              {appt.serviceName}
                            </p>
                          </div>
                          <div className="text-right">
                            <p className="text-base font-extrabold text-slate-900">
                              {formatCurrency(appt.priceSnapshot)}
                            </p>
                            <p className="font-mono text-[11px] text-slate-400">
                              #{appt.bookingReference}
                            </p>
                          </div>
                        </div>

                        <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-600">
                          <span className="inline-flex items-center gap-1">
                            <Clock className="h-3.5 w-3.5 text-brand-teal" />
                            {formatDate(appt.startTime)} · {formatTime(appt.startTime)} (
                            {formatDuration(appt.durationMinutesSnapshot)})
                          </span>
                        </div>

                        {appt.customerNotes && (
                          <p className="mt-2.5 rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-600">
                            <strong>Note:</strong> {appt.customerNotes}
                          </p>
                        )}

                        <div className="mt-4 flex flex-col gap-2 sm:flex-row sm:flex-wrap">
                          <Button
                            variant="teal"
                            className="flex-1"
                            icon={Receipt}
                            disabled={actingId === appt.id}
                            onClick={() => setBillTarget(appt)}
                          >
                            Complete &amp; Generate Bill
                          </Button>
                          <Button
                            variant="secondary"
                            className="flex-1"
                            icon={Send}
                            loading={actingId === appt.id}
                            onClick={() => handleCompleteAndForward(appt)}
                          >
                            Complete &amp; Send to Owner
                          </Button>
                          <Button
                            variant="danger"
                            className="sm:w-auto"
                            icon={XCircle}
                            disabled={actingId === appt.id}
                            onClick={() => setCancelTarget(appt)}
                          >
                            Didn&apos;t Come / Cancel
                          </Button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )
            ) : history.length === 0 ? (
              <EmptyState
                icon={Clock}
                title="No past appointments yet"
                description="Completed and cancelled appointments will appear here."
              />
            ) : (
              <div className="space-y-2.5">
                {history.map((appt) => {
                  const st = getAppointmentStatus(appt.status);
                  return (
                    <div key={appt.id} className="card flex flex-wrap items-center justify-between gap-3 p-4">
                      <div className="min-w-0">
                        <div className="flex flex-wrap items-center gap-2">
                          <p className="text-sm font-bold text-slate-900">
                            {appt.customerName || appt.guestName || 'Guest'}
                          </p>
                          <Badge className={st.className} dotClassName={st.dot}>
                            {st.label}
                          </Badge>
                        </div>
                        <p className="mt-0.5 text-xs text-slate-600">
                          {appt.serviceName} · {formatDate(appt.startTime)},{' '}
                          {formatTime(appt.startTime)}
                        </p>
                        {appt.cancellationReason && (
                          <p className="mt-1 text-xs text-rose-600 dark:text-rose-400">
                            Reason: {appt.cancellationReason}
                          </p>
                        )}
                      </div>
                      <div className="flex shrink-0 flex-col items-end gap-1.5 text-right">
                        <p className="text-sm font-bold text-slate-800">
                          {formatCurrency(appt.priceSnapshot)}
                        </p>
                        <p className="font-mono text-[10px] text-slate-400">
                          #{appt.bookingReference}
                        </p>
                        {appt.status === 'COMPLETED' && (
                          <Button
                            size="sm"
                            variant="secondary"
                            icon={Receipt}
                            onClick={() => handleViewStaffReceipt(appt)}
                          >
                            Receipt
                          </Button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        )}
      </main>

      <ConfirmDialog
        isOpen={Boolean(cancelTarget)}
        onClose={() => setCancelTarget(null)}
        onConfirm={handleCancel}
        title={`Cancel ${cancelTarget?.customerName || cancelTarget?.guestName || 'appointment'}?`}
        message="This frees the time slot, notifies the customer and shop owner, and moves your queue to the next customer."
        confirmLabel="Cancel & Next"
        loading={Boolean(cancelTarget && actingId === cancelTarget.id)}
        inputLabel="Reason (optional)"
        inputPlaceholder="e.g. Customer did not arrive"
      />

      <BillGeneratorModal
        isOpen={Boolean(billTarget)}
        onClose={() => setBillTarget(null)}
        appointment={billTarget}
        onSubmit={handleCompleteAndBill}
        submitting={billSaving}
        title="Complete & Generate Bill"
        submitLabel="Complete & Issue Receipt"
      />

      <ReceiptViewModal
        isOpen={Boolean(viewReceipt)}
        onClose={() => {
          setViewReceipt(null);
          setViewReceiptApptId(null);
        }}
        receipt={viewReceipt}
        onDownloadPdf={(r) =>
          staffPortalApi.downloadAppointmentReceiptPdf(
            token,
            viewReceiptApptId || r.appointmentId,
            r.receiptNumber
          )
        }
      />
    </div>
  );
}
