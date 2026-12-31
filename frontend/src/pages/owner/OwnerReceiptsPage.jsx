import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { CalendarDays, Download, Eye, Receipt, Search, Store, X } from 'lucide-react';
import { selectSelectedOwnerShop } from '../../features/shops/shopsSlice';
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
import { useDebounce } from '../../hooks/useDebounce';
import { formatCurrency } from '../../utils/currency';
import { formatDate, formatTime } from '../../utils/dateTime';
import { getPaymentStatus } from '../../utils/statusStyles';
import { extractErrorMessage } from '../../utils/errorUtils';

const STATUS_TABS = [
  { key: '', label: 'All' },
  { key: 'PENDING_BILL', label: 'Awaiting Bill' },
  { key: 'UNPAID', label: 'Unpaid' },
  { key: 'PARTIALLY_PAID', label: 'Partially Paid' },
  { key: 'PAID', label: 'Paid' },
];

const RANGE_PRESETS = [
  { key: 'ALL', label: 'All Time' },
  { key: 'TODAY', label: 'Today' },
  { key: 'WEEK', label: 'This Week' },
  { key: 'MONTH', label: 'This Month' },
];

export default function OwnerReceiptsPage() {
  const activeShop = useSelector(selectSelectedOwnerShop);
  const latestNotificationId = useSelector((state) => state.notifications.items[0]?.id || null);
  const toast = useToast();

  const [rows, setRows] = useState([]);
  const [kpis, setKpis] = useState({
    totalBilled: 0,
    totalCollected: 0,
    pendingBalance: 0,
    pendingBillsCount: 0,
  });
  const [statusFilter, setStatusFilter] = useState('');
  const [dateRange, setDateRange] = useState('ALL'); // ALL | TODAY | WEEK | MONTH | CUSTOM
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebounce(search, 300);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const [viewReceipt, setViewReceipt] = useState(null);
  const [billTarget, setBillTarget] = useState(null);
  const [billingSaving, setBillingSaving] = useState(false);

  const loadReceipts = () => {
    if (!activeShop?.id) return;
    if (fromDate && toDate && fromDate > toDate) {
      setError("'From' date cannot be after 'To' date.");
      return;
    }
    setLoading(true);
    setError(null);
    const isCustom = Boolean(fromDate || toDate);
    receiptApi
      .listOwnerReceipts({
        shopId: activeShop.id,
        status: statusFilter || undefined,
        q: debouncedSearch || undefined,
        range: !isCustom && dateRange !== 'ALL' ? dateRange : undefined,
        from: fromDate || undefined,
        to: toDate || undefined,
        page,
        size: 12,
      })
      .then((res) => {
        setRows(res?.page?.content || []);
        setTotalPages(res?.page?.totalPages ?? 0);
        setTotalElements(res?.page?.totalElements ?? 0);
        setKpis({
          totalBilled: res?.totalBilled ?? 0,
          totalCollected: res?.totalCollected ?? 0,
          pendingBalance: res?.pendingBalance ?? 0,
          pendingBillsCount: res?.pendingBillsCount ?? 0,
        });
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load receipts.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadReceipts();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeShop?.id, statusFilter, dateRange, fromDate, toDate, debouncedSearch, page, latestNotificationId]);

  const handleSelectPreset = (key) => {
    setDateRange(key);
    setFromDate('');
    setToDate('');
    setPage(0);
  };

  const handleFromChange = (val) => {
    setFromDate(val);
    setDateRange(val || toDate ? 'CUSTOM' : 'ALL');
    setPage(0);
  };

  const handleToChange = (val) => {
    setToDate(val);
    setDateRange(fromDate || val ? 'CUSTOM' : 'ALL');
    setPage(0);
  };

  const hasDateFilter = dateRange !== 'ALL' || Boolean(fromDate || toDate);

  const handleIssueBill = async (payload) => {
    if (!billTarget) return;
    setBillingSaving(true);
    try {
      const issued = await receiptApi.issueOwnerReceipt(billTarget.appointmentId, payload);
      toast.success(`Receipt ${issued.receiptNumber} generated!`);
      setBillTarget(null);
      setViewReceipt(issued);
      loadReceipts();
    } finally {
      setBillingSaving(false);
    }
  };

  const handleRecordPayment = async (receiptId, payload) => {
    const updated = await receiptApi.recordPayment(receiptId, payload);
    setViewReceipt(updated);
    loadReceipts();
  };

  const handleShare = async (receipt) => {
    const updated = await receiptApi.shareReceipt(receipt.id);
    setViewReceipt(updated);
    loadReceipts();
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
      <div>
        <h1 className="text-2xl font-extrabold text-slate-900">Receipts &amp; Payments</h1>
        <p className="mt-1 text-sm text-slate-500">
          Generate digital bills, apply discounts or extra charges, track partial payments, and share PDFs.
        </p>
      </div>

      {/* Summary KPIs */}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <div className="card p-4">
          <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Total Billed</p>
          <p className="mt-1 text-2xl font-extrabold text-slate-900">
            {formatCurrency(kpis.totalBilled)}
          </p>
        </div>
        <div className="card p-4">
          <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Collected</p>
          <p className="mt-1 text-2xl font-extrabold text-emerald-600 dark:text-emerald-400">
            {formatCurrency(kpis.totalCollected)}
          </p>
        </div>
        <div className="card p-4">
          <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Pending Balance</p>
          <p className="mt-1 text-2xl font-extrabold text-rose-600 dark:text-rose-400">
            {formatCurrency(kpis.pendingBalance)}
          </p>
        </div>
        <div className="card p-4">
          <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Awaiting Bill</p>
          <p className="mt-1 text-2xl font-extrabold text-brand-violet">
            {kpis.pendingBillsCount}
          </p>
        </div>
      </div>

      {/* Filters & Search */}
      <div className="card space-y-3 p-4">
        {/* Date Range Row */}
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-3 dark:border-slate-800">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="mr-1 inline-flex items-center gap-1 text-xs font-semibold text-slate-500">
              <CalendarDays className="h-3.5 w-3.5" /> Period:
            </span>
            {RANGE_PRESETS.map((preset) => {
              const active = dateRange === preset.key && !fromDate && !toDate;
              return (
                <button
                  key={preset.key}
                  type="button"
                  onClick={() => handleSelectPreset(preset.key)}
                  className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                    active
                      ? 'bg-brand-teal text-white shadow-sm'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700'
                  }`}
                >
                  {preset.label}
                </button>
              );
            })}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="flex items-center gap-1.5">
              <label htmlFor="rcp-from" className="text-[11px] font-semibold uppercase text-slate-400">
                From
              </label>
              <input
                id="rcp-from"
                type="date"
                value={fromDate}
                max={toDate || undefined}
                onChange={(e) => handleFromChange(e.target.value)}
                className="input-field py-1.5 text-xs"
              />
            </div>
            <div className="flex items-center gap-1.5">
              <label htmlFor="rcp-to" className="text-[11px] font-semibold uppercase text-slate-400">
                To
              </label>
              <input
                id="rcp-to"
                type="date"
                value={toDate}
                min={fromDate || undefined}
                onChange={(e) => handleToChange(e.target.value)}
                className="input-field py-1.5 text-xs"
              />
            </div>
            {hasDateFilter && (
              <button
                type="button"
                onClick={() => handleSelectPreset('ALL')}
                className="inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-xs font-semibold text-slate-500 transition hover:bg-slate-100 hover:text-slate-800 dark:hover:bg-slate-800 dark:hover:text-slate-200"
                title="Clear date filter"
              >
                <X className="h-3.5 w-3.5" /> Clear
              </button>
            )}
          </div>
        </div>

        {/* Status Tabs & Search Row */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap gap-1.5">
            {STATUS_TABS.map((tab) => (
              <button
                key={tab.key}
                type="button"
                onClick={() => {
                  setStatusFilter(tab.key);
                  setPage(0);
                }}
                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                  statusFilter === tab.key
                    ? 'bg-brand-violet text-white shadow-sm'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
          <div className="relative w-full sm:w-64">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
              placeholder="Search receipt #, customer, ref..."
              className="input-field py-2 pl-9 text-sm"
            />
          </div>
        </div>
      </div>

      <ErrorBanner message={error} onRetry={loadReceipts} />

      {loading ? (
        <Spinner label="Loading receipts..." />
      ) : rows.length === 0 ? (
        <EmptyState
          icon={Receipt}
          title="No receipts yet"
          description="Receipts appear here when you or your staff complete an appointment and forward or generate a bill."
        />
      ) : (
        <>
          <div className="card overflow-hidden">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-4 py-3.5">Receipt / Ref</th>
                    <th className="px-4 py-3.5">Customer &amp; Staff</th>
                    <th className="px-4 py-3.5">Date</th>
                    <th className="px-4 py-3.5">Total</th>
                    <th className="px-4 py-3.5">Paid / Due</th>
                    <th className="px-4 py-3.5">Status</th>
                    <th className="px-4 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {rows.map((r) => {
                    const st = getPaymentStatus(r.paymentStatus);
                    return (
                      <tr key={r.id} className="hover:bg-slate-50/60">
                        <td className="px-4 py-3.5">
                          <p className="font-mono text-xs font-bold text-slate-900">
                            {r.receiptNumber}
                          </p>
                          <p className="font-mono text-[11px] text-slate-400">
                            #{r.bookingReference}
                          </p>
                        </td>
                        <td className="px-4 py-3.5">
                          <p className="font-semibold text-slate-900">{r.customerName}</p>
                          <p className="text-xs text-slate-500">
                            Staff: {r.employeeName || '—'}
                            {r.forwardedToOwner && r.paymentStatus === 'PENDING_BILL' && (
                              <span className="ml-1.5 rounded bg-indigo-50 px-1.5 py-0.5 text-[10px] font-semibold text-brand-violet">
                                Sent by Staff
                              </span>
                            )}
                          </p>
                        </td>
                        <td className="px-4 py-3.5 text-xs text-slate-600">
                          <p>{formatDate(r.issuedAt || r.createdAt)}</p>
                          <p className="text-slate-400">{formatTime(r.issuedAt || r.createdAt)}</p>
                        </td>
                        <td className="px-4 py-3.5 font-bold text-slate-900">
                          {formatCurrency(r.totalAmount, r.currency)}
                        </td>
                        <td className="px-4 py-3.5 text-xs">
                          <p className="font-semibold text-emerald-600">
                            Paid: {formatCurrency(r.amountPaid, r.currency)}
                          </p>
                          {Number(r.balanceDue) > 0 && (
                            <p className="font-semibold text-rose-600">
                              Due: {formatCurrency(r.balanceDue, r.currency)}
                            </p>
                          )}
                        </td>
                        <td className="px-4 py-3.5">
                          <Badge className={st.className}>{st.label}</Badge>
                        </td>
                        <td className="px-4 py-3.5 text-right">
                          <div className="inline-flex items-center justify-end gap-1.5">
                            {r.paymentStatus === 'PENDING_BILL' ? (
                              <Button
                                size="sm"
                                icon={Receipt}
                                onClick={() => setBillTarget(r)}
                              >
                                Generate Bill
                              </Button>
                            ) : (
                              <>
                                <Button
                                  size="sm"
                                  variant="secondary"
                                  icon={Eye}
                                  onClick={() => setViewReceipt(r)}
                                >
                                  View
                                </Button>
                                <Button
                                  size="sm"
                                  variant="ghost"
                                  icon={Download}
                                  onClick={() => receiptApi.downloadOwnerPdf(r.id, r.receiptNumber)}
                                  title="Download PDF"
                                />
                              </>
                            )}
                          </div>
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
        isOpen={Boolean(billTarget)}
        onClose={() => setBillTarget(null)}
        existingReceipt={billTarget}
        onSubmit={handleIssueBill}
        submitting={billingSaving}
        title="Finalize & Issue Receipt"
        submitLabel="Generate & Share Receipt"
      />

      <ReceiptViewModal
        isOpen={Boolean(viewReceipt)}
        onClose={() => setViewReceipt(null)}
        receipt={viewReceipt}
        allowPayment
        allowShare
        onRecordPayment={handleRecordPayment}
        onShare={handleShare}
        onDownloadPdf={(r) => receiptApi.downloadOwnerPdf(r.id, r.receiptNumber)}
      />
    </div>
  );
}
