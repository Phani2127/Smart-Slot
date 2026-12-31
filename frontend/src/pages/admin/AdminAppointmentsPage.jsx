import React, { useEffect, useState } from 'react';
import { CalendarRange, CheckCircle2, Receipt } from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import { receiptApi } from '../../api/receiptApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Pagination from '../../components/common/Pagination';
import Spinner from '../../components/common/Spinner';
import BillGeneratorModal from '../../components/receipt/BillGeneratorModal';
import ReceiptViewModal from '../../components/receipt/ReceiptViewModal';
import { useToast } from '../../components/common/ToastContext';
import { getAppointmentStatus } from '../../utils/statusStyles';
import { formatDate, formatTime } from '../../utils/dateTime';
import { formatCurrency } from '../../utils/currency';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function AdminAppointmentsPage() {
  const toast = useToast();
  const [items, setItems] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [actingId, setActingId] = useState(null);

  const [billAppt, setBillAppt] = useState(null);
  const [billDraft, setBillDraft] = useState(null);
  const [billSaving, setBillSaving] = useState(false);
  const [viewReceipt, setViewReceipt] = useState(null);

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

  const handleCompleteOnly = async (appt) => {
    setActingId(appt.id);
    try {
      await adminApi.updateAppointmentStatus(appt.id, {
        status: 'COMPLETED',
        note: 'Completed by Admin',
      });
      toast.success(`Marked #${appt.bookingReference} as completed.`);
      load();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to complete appointment.'));
    } finally {
      setActingId(null);
    }
  };

  const openBillOrReceipt = async (appt) => {
    setActingId(appt.id);
    try {
      const existing = await receiptApi.getAdminReceiptByAppointment(appt.id);
      if (existing && existing.paymentStatus !== 'PENDING_BILL') {
        setViewReceipt(existing);
      } else {
        setBillDraft(existing || null);
        setBillAppt(appt);
      }
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not load receipt details.'));
    } finally {
      setActingId(null);
    }
  };

  const handleSubmitBill = async (payload) => {
    if (!billAppt) return;
    setBillSaving(true);
    try {
      let receipt;
      if (billAppt.status === 'CONFIRMED') {
        const res = await adminApi.completeAndBillAppointment(billAppt.id, payload);
        receipt = res.receipt;
        toast.success(`Completed & receipt ${receipt.receiptNumber} generated!`);
      } else {
        receipt = await receiptApi.issueAdminReceipt(billAppt.id, payload);
        toast.success(`Receipt ${receipt.receiptNumber} generated!`);
      }
      setBillAppt(null);
      setBillDraft(null);
      setViewReceipt(receipt);
      load();
    } finally {
      setBillSaving(false);
    }
  };

  const handleRecordPayment = async (receiptId, payload) => {
    const updated = await receiptApi.recordAdminPayment(receiptId, payload);
    setViewReceipt(updated);
  };

  const handleShareReceipt = async (receipt) => {
    const updated = await receiptApi.shareAdminReceipt(receipt.id);
    setViewReceipt(updated);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">All Appointments</h1>
          <p className="mt-1 text-sm text-slate-500">
            Platform-wide booking ledger. Complete appointments or generate digital receipts directly.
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
                    <th className="px-4 py-3.5">Ref</th>
                    <th className="px-4 py-3.5">Shop</th>
                    <th className="px-4 py-3.5">Customer</th>
                    <th className="px-4 py-3.5">Service</th>
                    <th className="px-4 py-3.5">When</th>
                    <th className="px-4 py-3.5">Amount</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-4 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {items.map((a) => {
                    const st = getAppointmentStatus(a.status);
                    return (
                      <tr key={a.id} className="hover:bg-slate-50/60">
                        <td className="px-4 py-3.5 font-mono text-xs text-slate-500">
                          #{a.bookingReference}
                        </td>
                        <td className="px-4 py-3.5 font-semibold text-slate-900">
                          {a.shopName}
                        </td>
                        <td className="px-4 py-3.5 text-slate-600">
                          {a.customerName || a.guestName || 'Guest'}
                        </td>
                        <td className="px-4 py-3.5 text-slate-600">{a.serviceName}</td>
                        <td className="px-4 py-3.5 text-xs text-slate-600">
                          <p className="font-medium">{formatDate(a.startTime)}</p>
                          <p className="text-slate-400">{formatTime(a.startTime)}</p>
                        </td>
                        <td className="px-4 py-3.5 font-semibold text-slate-900">
                          {formatCurrency(a.priceSnapshot ?? a.price)}
                        </td>
                        <td className="px-4 py-3.5">
                          <Badge className={st.className} dotClassName={st.dot}>
                            {st.label}
                          </Badge>
                        </td>
                        <td className="px-4 py-3.5 text-right">
                          {a.status === 'CONFIRMED' ? (
                            <div className="inline-flex flex-wrap justify-end gap-1.5">
                              <Button
                                size="sm"
                                variant="teal"
                                icon={Receipt}
                                disabled={actingId === a.id}
                                onClick={() => {
                                  setBillDraft(null);
                                  setBillAppt(a);
                                }}
                              >
                                Complete &amp; Bill
                              </Button>
                              <Button
                                size="sm"
                                variant="secondary"
                                icon={CheckCircle2}
                                loading={actingId === a.id}
                                onClick={() => handleCompleteOnly(a)}
                              >
                                Complete
                              </Button>
                            </div>
                          ) : a.status === 'COMPLETED' ? (
                            <Button
                              size="sm"
                              variant="secondary"
                              icon={Receipt}
                              loading={actingId === a.id}
                              onClick={() => openBillOrReceipt(a)}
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

      <BillGeneratorModal
        isOpen={Boolean(billAppt)}
        onClose={() => {
          setBillAppt(null);
          setBillDraft(null);
        }}
        appointment={billAppt}
        existingReceipt={billDraft}
        onSubmit={handleSubmitBill}
        submitting={billSaving}
        title={billAppt?.status === 'CONFIRMED' ? 'Complete & Generate Bill' : 'Generate Digital Receipt'}
        submitLabel={billAppt?.status === 'CONFIRMED' ? 'Complete & Issue Receipt' : 'Generate & Share Receipt'}
      />

      <ReceiptViewModal
        isOpen={Boolean(viewReceipt)}
        onClose={() => setViewReceipt(null)}
        receipt={viewReceipt}
        allowPayment
        allowShare
        onRecordPayment={handleRecordPayment}
        onShare={handleShareReceipt}
        onDownloadPdf={(r) => receiptApi.downloadAdminPdf(r.id, r.receiptNumber)}
      />
    </div>
  );
}
