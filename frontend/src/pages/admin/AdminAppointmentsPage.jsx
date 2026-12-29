import React, { useEffect, useState } from 'react';
import { CalendarRange } from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import Badge from '../../components/common/Badge';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Pagination from '../../components/common/Pagination';
import Spinner from '../../components/common/Spinner';
import { getAppointmentStatus } from '../../utils/statusStyles';
import { formatDate, formatTime } from '../../utils/dateTime';
import { formatCurrency } from '../../utils/currency';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function AdminAppointmentsPage() {
  const [items, setItems] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const load = () => {
    setLoading(true);
    setError(null);
    adminApi
      .listAppointments({
        status: statusFilter || undefined,
        page,
        size: 15,
      })
      .then((data) => {
        if (Array.isArray(data)) {
          setItems(data);
          setTotalPages(1);
          setTotalElements(data.length);
        } else {
          setItems(data?.content || []);
          setTotalPages(data?.totalPages ?? 0);
          setTotalElements(data?.totalElements ?? 0);
        }
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load appointments.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [statusFilter, page]);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">All Appointments</h1>
          <p className="mt-1 text-sm text-slate-500">
            Platform-wide booking ledger across every shop.
          </p>
        </div>
        <select
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value);
            setPage(0);
          }}
          className="input-field w-44 py-2 text-sm"
        >
          <option value="">All Statuses</option>
          <option value="CONFIRMED">Confirmed</option>
          <option value="COMPLETED">Completed</option>
          <option value="CANCELLED">Cancelled</option>
          <option value="NO_SHOW">No Show</option>
        </select>
      </div>

      <ErrorBanner message={error} onRetry={load} />

      {loading ? (
        <Spinner label="Loading appointments..." />
      ) : items.length === 0 ? (
        <EmptyState icon={CalendarRange} title="No appointments found" />
      ) : (
        <>
          <div className="card overflow-hidden">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">Ref</th>
                    <th className="px-5 py-3.5">Shop</th>
                    <th className="px-5 py-3.5">Customer</th>
                    <th className="px-5 py-3.5">Service</th>
                    <th className="px-5 py-3.5">When</th>
                    <th className="px-5 py-3.5">Amount</th>
                    <th className="px-5 py-3.5">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {items.map((a) => {
                    const st = getAppointmentStatus(a.status);
                    return (
                      <tr key={a.id} className="hover:bg-slate-50/60">
                        <td className="px-5 py-3.5 font-mono text-xs text-slate-500">
                          #{a.bookingReference}
                        </td>
                        <td className="px-5 py-3.5 font-semibold text-slate-900">
                          {a.shopName}
                        </td>
                        <td className="px-5 py-3.5 text-slate-600">
                          {a.customerName || a.guestName || 'Guest'}
                        </td>
                        <td className="px-5 py-3.5 text-slate-600">{a.serviceName}</td>
                        <td className="px-5 py-3.5 text-slate-600">
                          {formatDate(a.startTime)}, {formatTime(a.startTime)}
                        </td>
                        <td className="px-5 py-3.5 font-semibold text-slate-900">
                          {formatCurrency(a.priceSnapshot ?? a.price)}
                        </td>
                        <td className="px-5 py-3.5">
                          <Badge className={st.className} dotClassName={st.dot}>
                            {st.label}
                          </Badge>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
          <Pagination
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setPage}
          />
        </>
      )}
    </div>
  );
}
