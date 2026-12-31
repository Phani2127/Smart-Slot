import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { CalendarCheck2, Plus, Receipt, Store } from 'lucide-react';
import { selectSelectedOwnerShop } from '../../features/shops/shopsSlice';
import { ownerApi } from '../../api/ownerApi';
import { receiptApi } from '../../api/receiptApi';
import Button from '../../components/common/Button';
import Badge from '../../components/common/Badge';
import Modal from '../../components/common/Modal';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Pagination from '../../components/common/Pagination';
import Spinner from '../../components/common/Spinner';
import FormInput from '../../components/forms/FormInput';
import FormSelect from '../../components/forms/FormSelect';
import BillGeneratorModal from '../../components/receipt/BillGeneratorModal';
import ReceiptViewModal from '../../components/receipt/ReceiptViewModal';
import { useToast } from '../../components/common/ToastContext';
import { getAppointmentStatus } from '../../utils/statusStyles';
import { formatDate, formatTime } from '../../utils/dateTime';
import { formatCurrency } from '../../utils/currency';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function OwnerAppointmentsPage() {
  const activeShop = useSelector(selectSelectedOwnerShop);
  const latestNotificationId = useSelector((state) => state.notifications.items[0]?.id || null);
  const toast = useToast();

  const [appointments, setAppointments] = useState([]);
  const [services, setServices] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [statusFilter, setStatusFilter] = useState('');
  const [dateFilter, setDateFilter] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const [walkInOpen, setWalkInOpen] = useState(false);
  const [walkInSaving, setWalkInSaving] = useState(false);
  const [walkInError, setWalkInError] = useState(null);

  const [billAppt, setBillAppt] = useState(null);
  const [billDraft, setBillDraft] = useState(null);
  const [billSaving, setBillSaving] = useState(false);
  const [viewReceipt, setViewReceipt] = useState(null);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm();

  const loadAppointments = () => {
    if (!activeShop?.id) return;
    setLoading(true);
    setError(null);
    ownerApi
      .listAppointments({
        shopId: activeShop.id,
        status: statusFilter || undefined,
        date: dateFilter || undefined,
        page,
        size: 12,
      })
      .then((data) => {
        if (Array.isArray(data)) {
          setAppointments(data);
          setTotalPages(1);
          setTotalElements(data.length);
        } else {
          setAppointments(data?.content || []);
          setTotalPages(data?.totalPages ?? 0);
          setTotalElements(data?.totalElements ?? 0);
        }
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load appointments.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadAppointments();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeShop?.id, statusFilter, dateFilter, page, latestNotificationId]);

  useEffect(() => {
    if (!activeShop?.id) return;
    Promise.all([
      ownerApi.listServices(activeShop.id).catch(() => []),
      ownerApi.listEmployees(activeShop.id).catch(() => []),
    ]).then(([s, e]) => {
      setServices(Array.isArray(s) ? s : []);
      setEmployees(Array.isArray(e) ? e : []);
    });
  }, [activeShop?.id]);

  const handleStatusChange = async (id, status) => {
    try {
      await ownerApi.updateAppointmentStatus(id, { status });
      toast.success(`Marked as ${status.replace('_', ' ').toLowerCase()}.`);
      loadAppointments();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to update status.'));
    }
  };

  const openReceiptOrBill = async (appt) => {
    try {
      const existing = await receiptApi.getOwnerReceiptByAppointment(appt.id);
      if (existing && existing.paymentStatus !== 'PENDING_BILL') {
        setViewReceipt(existing);
      } else {
        setBillDraft(existing || null);
        setBillAppt(appt);
      }
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not load receipt details.'));
    }
  };

  const handleIssueBill = async (payload) => {
    if (!billAppt) return;
    setBillSaving(true);
    try {
      const issued = await receiptApi.issueOwnerReceipt(billAppt.id, payload);
      toast.success(`Receipt ${issued.receiptNumber} generated!`);
      setBillAppt(null);
      setBillDraft(null);
      setViewReceipt(issued);
    } finally {
      setBillSaving(false);
    }
  };

  const handleRecordPayment = async (receiptId, payload) => {
    const updated = await receiptApi.recordPayment(receiptId, payload);
    setViewReceipt(updated);
  };

  const handleShareReceipt = async (receipt) => {
    const updated = await receiptApi.shareReceipt(receipt.id);
    setViewReceipt(updated);
  };

  const onCreateWalkIn = async (values) => {
    setWalkInSaving(true);
    setWalkInError(null);
    try {
      const created = await ownerApi.createWalkIn({
        shopId: activeShop.id,
        serviceId: values.serviceId,
        employeeId: values.employeeId || undefined,
        guestName: values.guestName.trim(),
        guestPhone: values.guestPhone?.trim() || undefined,
        guestEmail: values.guestEmail?.trim() || undefined,
        startTime: new Date(values.startTime).toISOString(),
      });
      toast.success(
        created?.employeeName
          ? `Walk-in added! Assigned to ${created.employeeName}.`
          : 'Walk-in appointment added!'
      );
      setWalkInOpen(false);
      reset();
      loadAppointments();
    } catch (err) {
      setWalkInError(extractErrorMessage(err, 'Failed to create walk-in booking.'));
    } finally {
      setWalkInSaving(false);
    }
  };

  if (!activeShop) {
    return (
      <EmptyState
        icon={Store}
        title="No shop selected"
        action={
          <Link to="/owner/shops" className="btn-primary">
            Go to My Shops
          </Link>
        }
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">Appointments</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage online bookings and add walk-in customers.
          </p>
        </div>
        <Button
          icon={Plus}
          onClick={() => {
            setWalkInError(null);
            setWalkInOpen(true);
          }}
        >
          Add Walk-in Booking
        </Button>
      </div>

      {/* Filters */}
      <div className="card flex flex-wrap items-end gap-3 p-4">
        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-500">Status</label>
          <select
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
            className="input-field py-2 text-sm"
          >
            <option value="">All Statuses</option>
            <option value="CONFIRMED">Confirmed</option>
            <option value="COMPLETED">Completed</option>
            <option value="CANCELLED">Cancelled</option>
            <option value="NO_SHOW">No Show</option>
          </select>
        </div>
        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-500">Date</label>
          <input
            type="date"
            value={dateFilter}
            onChange={(e) => {
              setDateFilter(e.target.value);
              setPage(0);
            }}
            className="input-field py-2 text-sm"
          />
        </div>
        {(statusFilter || dateFilter) && (
          <Button
            variant="ghost"
            size="sm"
            onClick={() => {
              setStatusFilter('');
              setDateFilter('');
              setPage(0);
            }}
          >
            Clear
          </Button>
        )}
      </div>

      <ErrorBanner message={error} onRetry={loadAppointments} />

      {loading ? (
        <Spinner label="Loading appointments..." />
      ) : appointments.length === 0 ? (
        <EmptyState
          icon={CalendarCheck2}
          title="No appointments found"
          description="Try adjusting filters or create a walk-in booking."
        />
      ) : (
        <>
          <div className="card overflow-hidden">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-4 py-3.5">Customer / Ref</th>
                    <th className="px-4 py-3.5">Service</th>
                    <th className="px-4 py-3.5">Staff</th>
                    <th className="px-4 py-3.5">Schedule</th>
                    <th className="px-4 py-3.5">Price</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-4 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {appointments.map((a) => {
                    const st = getAppointmentStatus(a.status);
                    return (
                      <tr key={a.id} className="hover:bg-slate-50/60">
                        <td className="px-4 py-3.5">
                          <p className="font-semibold text-slate-900">
                            {a.customerName || a.guestName || 'Guest'}
                            {a.bookingSource === 'WALK_IN' && (
                              <span className="ml-1.5 rounded bg-orange-50 px-1.5 py-0.5 text-[10px] font-semibold text-brand-coral-dark">
                                Walk-in
                              </span>
                            )}
                          </p>
                          <p className="font-mono text-[11px] text-slate-400">
                            #{a.bookingReference}
                          </p>
                        </td>
                        <td className="px-4 py-3.5 text-slate-700">{a.serviceName}</td>
                        <td className="px-4 py-3.5 text-slate-600">{a.employeeName}</td>
                        <td className="px-4 py-3.5 text-slate-700">
                          <p className="font-medium">{formatDate(a.startTime)}</p>
                          <p className="text-xs text-slate-500">{formatTime(a.startTime)}</p>
                        </td>
                        <td className="px-4 py-3.5 font-semibold text-slate-900">
                          {formatCurrency(a.priceSnapshot ?? a.price)}
                        </td>
                        <td className="px-4 py-3.5">
                          <div className="flex flex-col items-start gap-1">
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
                        <td className="px-4 py-3.5 text-right">
                          {a.status === 'CONFIRMED' ? (
                            <div className="inline-flex flex-wrap justify-end gap-1.5">
                              <Button
                                size="sm"
                                variant="teal"
                                onClick={() => handleStatusChange(a.id, 'COMPLETED')}
                              >
                                Complete
                              </Button>
                              <Button
                                size="sm"
                                variant="secondary"
                                onClick={() => handleStatusChange(a.id, 'NO_SHOW')}
                              >
                                No Show
                              </Button>
                              <Button
                                size="sm"
                                variant="ghost"
                                className="text-rose-600 hover:bg-rose-50"
                                onClick={() => handleStatusChange(a.id, 'CANCELLED')}
                              >
                                Cancel
                              </Button>
                            </div>
                          ) : a.status === 'COMPLETED' ? (
                            <Button
                              size="sm"
                              variant="secondary"
                              icon={Receipt}
                              onClick={() => openReceiptOrBill(a)}
                            >
                              Bill / Receipt
                            </Button>
                          ) : (
                            <span className="text-xs text-slate-400">—</span>
                          )}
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

      {/* Walk-in Modal */}
      <Modal
        isOpen={walkInOpen}
        onClose={() => setWalkInOpen(false)}
        title="Create Walk-in Appointment"
        subtitle={`Shop: ${activeShop.name}`}
        footer={
          <>
            <Button variant="secondary" onClick={() => setWalkInOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleSubmit(onCreateWalkIn)} loading={walkInSaving}>
              Book Walk-in
            </Button>
          </>
        }
      >
        <form onSubmit={handleSubmit(onCreateWalkIn)} className="space-y-4">
          <ErrorBanner message={walkInError} onDismiss={() => setWalkInError(null)} />
          <FormInput
            label="Guest Name"
            required
            error={errors.guestName?.message}
            {...register('guestName', { required: 'Guest name is required' })}
          />
          <div className="grid grid-cols-2 gap-4">
            <FormInput label="Guest Phone" {...register('guestPhone')} />
            <FormInput label="Guest Email" type="email" {...register('guestEmail')} />
          </div>
          <div className="grid grid-cols-2 gap-4">
            <FormSelect
              label="Service"
              required
              error={errors.serviceId?.message}
              {...register('serviceId', { required: 'Select a service' })}
            >
              <option value="">Choose service</option>
              {services
                .filter((s) => s.active !== false)
                .map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name} ({formatCurrency(s.price)})
                  </option>
                ))}
            </FormSelect>
            <FormSelect
              label="Staff Member"
              error={errors.employeeId?.message}
              {...register('employeeId')}
            >
              <option value="">Auto-assign (any available staff)</option>
              {employees
                .filter((e) => e.active !== false)
                .map((e) => (
                  <option key={e.id} value={e.id}>
                    {e.fullName}
                  </option>
                ))}
            </FormSelect>
          </div>
          <FormInput
            label="Start Date & Time"
            type="datetime-local"
            required
            error={errors.startTime?.message}
            {...register('startTime', { required: 'Start time is required' })}
          />
        </form>
      </Modal>

      <BillGeneratorModal
        isOpen={Boolean(billAppt)}
        onClose={() => {
          setBillAppt(null);
          setBillDraft(null);
        }}
        appointment={billAppt}
        existingReceipt={billDraft}
        onSubmit={handleIssueBill}
        submitting={billSaving}
        title="Generate Digital Receipt"
        submitLabel="Generate & Share Receipt"
      />

      <ReceiptViewModal
        isOpen={Boolean(viewReceipt)}
        onClose={() => setViewReceipt(null)}
        receipt={viewReceipt}
        allowPayment
        allowShare
        onRecordPayment={handleRecordPayment}
        onShare={handleShareReceipt}
        onDownloadPdf={(r) => receiptApi.downloadOwnerPdf(r.id, r.receiptNumber)}
      />
    </div>
  );
}
