import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  Calendar,
  CheckCircle2,
  Clock,
  LogIn,
  MapPin,
  QrCode,
  Store,
  User,
} from 'lucide-react';
import { checkInApi } from '../../api/checkInApi';
import { resolveAssetUrl } from '../../api/axiosInstance';
import Button from '../../components/common/Button';
import Badge from '../../components/common/Badge';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import { useToast } from '../../components/common/ToastContext';
import { formatDate, formatDuration, formatTime } from '../../utils/dateTime';
import { formatCurrency } from '../../utils/currency';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function CheckInPage() {
  const { token } = useParams();
  const navigate = useNavigate();
  const toast = useToast();
  const { isAuthenticated, user, initializing } = useSelector((state) => state.auth);

  const [shop, setShop] = useState(null);
  const [appointments, setAppointments] = useState([]);
  const [shopLoading, setShopLoading] = useState(true);
  const [apptsLoading, setApptsLoading] = useState(false);
  const [confirmingId, setConfirmingId] = useState(null);
  const [error, setError] = useState(null);
  const [actionError, setActionError] = useState(null);
  const [justCheckedInRef, setJustCheckedInRef] = useState(null);

  useEffect(() => {
    let active = true;
    setShopLoading(true);
    setError(null);
    checkInApi
      .getShopInfo(token)
      .then((data) => {
        if (active) setShop(data);
      })
      .catch((err) => {
        if (active) setError(extractErrorMessage(err, 'This check-in QR code is invalid or unavailable.'));
      })
      .finally(() => {
        if (active) setShopLoading(false);
      });
    return () => {
      active = false;
    };
  }, [token]);

  const loadEligible = () => {
    if (!isAuthenticated || user?.role !== 'CUSTOMER' || !token) return;
    setApptsLoading(true);
    setActionError(null);
    checkInApi
      .listEligibleAppointments(token)
      .then((data) => setAppointments(Array.isArray(data) ? data : []))
      .catch((err) => setActionError(extractErrorMessage(err, 'Could not load your appointments.')))
      .finally(() => setApptsLoading(false));
  };

  useEffect(() => {
    if (!initializing && shop && isAuthenticated && user?.role === 'CUSTOMER') {
      loadEligible();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initializing, shop?.shopId, isAuthenticated, user?.role, token]);

  const handleConfirm = async (appt) => {
    setConfirmingId(appt.appointmentId);
    setActionError(null);
    try {
      const updated = await checkInApi.confirmCheckIn(token, appt.appointmentId);
      setAppointments((prev) =>
        prev.map((a) => (a.appointmentId === updated.appointmentId ? updated : a))
      );
      setJustCheckedInRef(updated.bookingReference);
      toast.success('Checked in! The shop has been notified.');
    } catch (err) {
      setActionError(extractErrorMessage(err, 'Could not complete check-in.'));
    } finally {
      setConfirmingId(null);
    }
  };

  if (shopLoading) return <Spinner fullPage label="Loading shop check-in..." />;

  if (error || !shop) {
    return (
      <div className="mx-auto max-w-lg px-4 py-12">
        <EmptyState
          icon={QrCode}
          title="Invalid Check-In QR"
          description={error || 'This QR code does not match any active shop.'}
          action={
            <Link to="/" className="btn-primary">
              Explore Shops
            </Link>
          }
        />
      </div>
    );
  }

  const imageUrl = resolveAssetUrl(shop.primaryImageUrl);

  return (
    <div className="mx-auto max-w-xl px-4 py-8 sm:px-6">
      {/* Shop Header Card */}
      <div className="card overflow-hidden">
        <div className="flex items-center gap-4 bg-gradient-to-r from-brand-indigo to-brand-violet p-5 text-white">
          <div className="flex h-16 w-16 shrink-0 items-center justify-center overflow-hidden rounded-2xl bg-white/15 backdrop-blur">
            {imageUrl ? (
              <img src={imageUrl} alt={shop.shopName} className="h-full w-full object-cover" />
            ) : (
              <Store className="h-8 w-8 text-white/90" />
            )}
          </div>
          <div className="min-w-0">
            <span className="inline-flex items-center gap-1 rounded-full bg-white/15 px-2.5 py-0.5 text-[11px] font-semibold text-indigo-100">
              <QrCode className="h-3 w-3" /> Self Check-In
            </span>
            <h1 className="mt-1 truncate text-xl font-extrabold">{shop.shopName}</h1>
            <p className="flex items-center gap-1 truncate text-xs text-indigo-100">
              <MapPin className="h-3 w-3 shrink-0" />
              {[shop.area, shop.city].filter(Boolean).join(', ') || shop.addressLine}
            </p>
          </div>
        </div>

        <div className="p-5">
          {!isAuthenticated ? (
            <div className="py-4 text-center">
              <p className="text-sm font-semibold text-slate-800">
                Sign in to view your appointment and check in
              </p>
              <p className="mt-1 text-xs text-slate-500">
                You&apos;ll return straight to this screen after signing in.
              </p>
              <Button
                className="mt-4 w-full sm:w-auto"
                icon={LogIn}
                onClick={() =>
                  navigate('/login', { state: { from: { pathname: `/check-in/${token}` } } })
                }
              >
                Sign in to Check In
              </Button>
            </div>
          ) : user?.role !== 'CUSTOMER' ? (
            <div className="py-4 text-center">
              <p className="text-sm font-semibold text-slate-800">
                QR Check-In is for customer accounts
              </p>
              <p className="mt-1 text-xs text-slate-500">
                You are currently signed in as <strong>{user?.role}</strong>. Sign in with a customer
                account to check in.
              </p>
              <Link to={user?.role === 'SHOP_OWNER' ? '/owner' : '/admin'} className="btn-secondary mt-4 inline-flex">
                Go to Dashboard
              </Link>
            </div>
          ) : (
            <div className="space-y-4">
              {justCheckedInRef && (
                <div className="flex items-start gap-3 rounded-xl border border-teal-200 bg-teal-50 p-3.5 text-sm text-teal-800 dark:border-teal-800/60 dark:bg-teal-950/35 dark:text-teal-200">
                  <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-brand-teal" />
                  <div>
                    <p className="font-bold">You&apos;re checked in!</p>
                    <p className="text-xs opacity-90">
                      Booking <span className="font-mono font-semibold">#{justCheckedInRef}</span>{' '}
                      has been confirmed on the shop&apos;s live dashboard. Please have a seat.
                    </p>
                  </div>
                </div>
              )}

              <ErrorBanner message={actionError} onRetry={loadEligible} />

              {apptsLoading ? (
                <Spinner label="Finding your eligible appointments..." />
              ) : appointments.length === 0 ? (
                <EmptyState
                  icon={Calendar}
                  title="No eligible appointments today"
                  description={`We couldn't find any confirmed appointment for you at ${shop.shopName} today.`}
                  action={
                    <Link to={`/shops/${shop.shopId}`} className="btn-primary">
                      Book a Slot
                    </Link>
                  }
                />
              ) : (
                <>
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Your eligible appointment{appointments.length > 1 ? 's' : ''} today
                  </p>
                  <div className="space-y-3">
                    {appointments.map((appt) => (
                      <div
                        key={appt.appointmentId}
                        className={`rounded-xl border p-4 transition ${
                          appt.alreadyCheckedIn
                            ? 'border-teal-200 bg-teal-50/40 dark:border-teal-800/60 dark:bg-teal-950/25'
                            : 'border-brand-border bg-white'
                        }`}
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div className="min-w-0">
                            <p className="text-sm font-bold text-slate-900">{appt.serviceName}</p>
                            <p className="mt-0.5 font-mono text-[11px] text-slate-400">
                              Ref #{appt.bookingReference}
                            </p>
                          </div>
                          {appt.alreadyCheckedIn ? (
                            <Badge className="shrink-0 border-teal-200 bg-teal-50 text-teal-700 dark:border-teal-700/60 dark:bg-teal-950/60 dark:text-teal-200">
                              Checked In
                            </Badge>
                          ) : (
                            <span className="shrink-0 text-sm font-extrabold text-brand-indigo">
                              {formatCurrency(appt.price)}
                            </span>
                          )}
                        </div>

                        <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-600">
                          <span className="inline-flex items-center gap-1">
                            <Clock className="h-3.5 w-3.5 text-brand-violet" />
                            {formatDate(appt.startTime)} · {formatTime(appt.startTime)} (
                            {formatDuration(appt.durationMinutes)})
                          </span>
                          <span className="inline-flex items-center gap-1">
                            <User className="h-3.5 w-3.5 text-brand-teal" />
                            {appt.employeeName}
                          </span>
                        </div>

                        <div className="mt-4">
                          {appt.alreadyCheckedIn ? (
                            <p className="inline-flex items-center gap-1.5 text-xs font-semibold text-brand-teal-dark">
                              <CheckCircle2 className="h-4 w-4" />
                              Checked in at {formatTime(appt.checkedInAt)}
                            </p>
                          ) : (
                            <Button
                              className="w-full"
                              icon={CheckCircle2}
                              loading={confirmingId === appt.appointmentId}
                              onClick={() => handleConfirm(appt)}
                            >
                              Confirm Check-In
                            </Button>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                </>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
