import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import {
  CalendarCheck2,
  CheckCircle2,
  Clock,
  Plus,
  QrCode,
  Briefcase,
  Star,
  Store,
  Users,
} from 'lucide-react';
import { selectSelectedOwnerShop } from '../../features/shops/shopsSlice';
import { ownerApi } from '../../api/ownerApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import ShopQrModal from '../../components/shop/ShopQrModal';
import { getAppointmentStatus, getApprovalStatus } from '../../utils/statusStyles';
import { formatDate, formatTime } from '../../utils/dateTime';
import { formatCurrency } from '../../utils/currency';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function OwnerDashboardPage() {
  const activeShop = useSelector(selectSelectedOwnerShop);
  const { ownerShops, ownerShopsLoading } = useSelector((state) => state.shops);
  const latestNotificationId = useSelector((state) => state.notifications.items[0]?.id || null);

  const [services, setServices] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [appointments, setAppointments] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [qrOpen, setQrOpen] = useState(false);

  useEffect(() => {
    if (!activeShop?.id) return;
    let active = true;
    setLoading(true);
    setError(null);

    Promise.all([
      ownerApi.listServices(activeShop.id).catch(() => []),
      ownerApi.listEmployees(activeShop.id).catch(() => []),
      ownerApi
        .listAppointments({ shopId: activeShop.id, page: 0, size: 20 })
        .catch(() => ({ content: [] })),
    ])
      .then(([svcData, empData, apptData]) => {
        if (!active) return;
        setServices(Array.isArray(svcData) ? svcData : svcData?.content || []);
        setEmployees(Array.isArray(empData) ? empData : empData?.content || []);
        setAppointments(Array.isArray(apptData) ? apptData : apptData?.content || []);
      })
      .catch((err) => {
        if (active) setError(extractErrorMessage(err));
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [activeShop?.id, latestNotificationId]);

  if (ownerShopsLoading) return <Spinner fullPage label="Loading your shops..." />;

  if (ownerShops.length === 0) {
    return (
      <EmptyState
        icon={Store}
        title="Welcome to SmartSlot Owner Portal"
        description="Create your first shop listing to add services, manage staff schedules, and accept online & walk-in bookings."
        action={
          <Link to="/owner/shops" className="btn-primary">
            <Plus className="h-4 w-4" /> Create Your First Shop
          </Link>
        }
      />
    );
  }

  const confirmedCount = appointments.filter((a) => a.status === 'CONFIRMED').length;
  const checkedInCount = appointments.filter((a) => a.status === 'CONFIRMED' && a.checkedInAt).length;
  const activeServicesCount = services.filter((s) => s.active !== false).length;
  const activeEmployeesCount = employees.filter((e) => e.active !== false).length;
  const approval = getApprovalStatus(activeShop.approvalStatus);

  const isApproved = activeShop.approvalStatus === 'APPROVED';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-extrabold text-slate-900">{activeShop.name}</h1>
            <Badge className={approval.className}>{approval.label}</Badge>
          </div>
          <p className="mt-1 text-sm text-slate-500">
            {[activeShop.area, activeShop.city].filter(Boolean).join(', ')}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {isApproved && (
            <Button variant="secondary" icon={QrCode} onClick={() => setQrOpen(true)}>
              Check-In QR
            </Button>
          )}
          <Link to="/owner/availability" className="btn-secondary">
            <Clock className="h-4 w-4" /> Hours &amp; Breaks
          </Link>
          <Link to="/owner/appointments" className="btn-primary">
            <CalendarCheck2 className="h-4 w-4" /> Manage Bookings
          </Link>
        </div>
      </div>

      {activeShop.approvalStatus === 'REJECTED' && activeShop.rejectionReason && (
        <ErrorBanner message={`Shop rejected: ${activeShop.rejectionReason}`} />
      )}
      <ErrorBanner message={error} onDismiss={() => setError(null)} />

      {/* Stats */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <div className="card p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Upcoming Confirmed
            </span>
            <CalendarCheck2 className="h-5 w-5 text-brand-teal" />
          </div>
          <p className="mt-2 text-3xl font-extrabold text-slate-900">
            {loading ? '—' : confirmedCount}
          </p>
        </div>
        <div className={`card p-5 ${checkedInCount > 0 ? 'border-teal-300 dark:border-teal-700/70' : ''}`}>
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Checked In
            </span>
            <CheckCircle2 className="h-5 w-5 text-emerald-500" />
          </div>
          <p className="mt-2 text-3xl font-extrabold text-emerald-600 dark:text-emerald-400">
            {loading ? '—' : checkedInCount}
          </p>
          <p className="text-xs text-slate-400">waiting / arrived</p>
        </div>
        <div className="card p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Active Services
            </span>
            <Briefcase className="h-5 w-5 text-brand-violet" />
          </div>
          <p className="mt-2 text-3xl font-extrabold text-slate-900">
            {loading ? '—' : activeServicesCount}
          </p>
        </div>
        <div className="card p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Active Staff
            </span>
            <Users className="h-5 w-5 text-brand-indigo" />
          </div>
          <p className="mt-2 text-3xl font-extrabold text-slate-900">
            {loading ? '—' : activeEmployeesCount}
          </p>
        </div>
        <div className="card p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Average Rating
            </span>
            <Star className="h-5 w-5 text-amber-400" />
          </div>
          <p className="mt-2 text-3xl font-extrabold text-slate-900">
            {Number(activeShop.avgRating) > 0 ? Number(activeShop.avgRating).toFixed(1) : 'New'}
          </p>
          <p className="text-xs text-slate-400">{activeShop.reviewCount || 0} reviews</p>
        </div>
      </div>

      {/* Recent appointments */}
      <div className="card overflow-hidden">
        <div className="flex items-center justify-between border-b border-brand-border px-5 py-4">
          <h2 className="text-base font-bold text-slate-900">Recent Appointments</h2>
          <Link
            to="/owner/appointments"
            className="text-xs font-semibold text-brand-violet hover:text-brand-indigo"
          >
            View all →
          </Link>
        </div>
        {loading ? (
          <Spinner label="Loading appointments..." />
        ) : appointments.length === 0 ? (
          <div className="px-5 py-10 text-center text-sm text-slate-500">
            No appointments yet for this shop.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                <tr>
                  <th className="px-5 py-3">Customer</th>
                  <th className="px-5 py-3">Service</th>
                  <th className="px-5 py-3">Staff</th>
                  <th className="px-5 py-3">Date &amp; Time</th>
                  <th className="px-5 py-3">Price</th>
                  <th className="px-5 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 bg-white">
                {appointments.slice(0, 6).map((a) => {
                  const st = getAppointmentStatus(a.status);
                  return (
                    <tr key={a.id} className="hover:bg-slate-50/60">
                      <td className="px-5 py-3 font-medium text-slate-900">
                        {a.customerName || a.guestName || 'Guest'}
                        {a.bookingSource === 'WALK_IN' && (
                          <span className="ml-1.5 rounded bg-orange-50 px-1.5 py-0.5 text-[10px] font-semibold text-brand-coral-dark">
                            Walk-in
                          </span>
                        )}
                      </td>
                      <td className="px-5 py-3 text-slate-600">{a.serviceName}</td>
                      <td className="px-5 py-3 text-slate-600">{a.employeeName}</td>
                      <td className="px-5 py-3 text-slate-600">
                        {formatDate(a.startTime)}, {formatTime(a.startTime)}
                      </td>
                      <td className="px-5 py-3 font-semibold text-slate-800">
                        {formatCurrency(a.priceSnapshot ?? a.price)}
                      </td>
                      <td className="px-5 py-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <Badge className={st.className} dotClassName={st.dot}>
                            {st.label}
                          </Badge>
                          {a.checkedInAt && (
                            <Badge className="border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-700/60 dark:bg-emerald-950/60 dark:text-emerald-200">
                              Checked In · {formatTime(a.checkedInAt)}
                            </Badge>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {isApproved && (
        <ShopQrModal
          isOpen={qrOpen}
          onClose={() => setQrOpen(false)}
          shop={activeShop}
        />
      )}
    </div>
  );
}
