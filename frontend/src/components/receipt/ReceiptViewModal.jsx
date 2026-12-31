import React, { useState } from 'react';
import {
  Copy,
  CreditCard,
  Download,
  Mail,
  PlusCircle,
  Printer,
} from 'lucide-react';
import Modal from '../common/Modal';
import Badge from '../common/Badge';
import Button from '../common/Button';
import ErrorBanner from '../common/ErrorBanner';
import { useToast } from '../common/ToastContext';
import { formatCurrency } from '../../utils/currency';
import { formatDate, formatTime } from '../../utils/dateTime';
import { getPaymentMethodLabel, getPaymentStatus, PAYMENT_METHODS } from '../../utils/statusStyles';

function getShareBaseUrl() {
  try {
    const saved = localStorage.getItem('smartslot_qr_public_base_url');
    if (saved && saved.trim()) return saved.trim().replace(/\/+$/, '');
  } catch {
    // ignore
  }
  const envUrl = String(import.meta.env.VITE_PUBLIC_APP_URL || '').trim().replace(/\/+$/, '');
  if (envUrl) return envUrl;
  return window.location.origin;
}

export default function ReceiptViewModal({
  isOpen,
  onClose,
  receipt,
  onDownloadPdf,
  onShare,
  onRecordPayment,
  allowPayment = false,
  allowShare = false,
}) {
  const toast = useToast();
  const [downloading, setDownloading] = useState(false);
  const [sharing, setSharing] = useState(false);

  const [payOpen, setPayOpen] = useState(false);
  const [payAmount, setPayAmount] = useState('');
  const [payMethod, setPayMethod] = useState('UPI');
  const [payRef, setPayRef] = useState('');
  const [paySaving, setPaySaving] = useState(false);
  const [payError, setPayError] = useState(null);

  if (!receipt) return null;

  const status = getPaymentStatus(receipt.paymentStatus);
  const shareUrl = receipt.shareToken ? `${getShareBaseUrl()}/receipt/${receipt.shareToken}` : '';
  const balanceDue = Number(receipt.balanceDue || 0);
  const canPay =
    allowPayment &&
    receipt.paymentStatus !== 'PENDING_BILL' &&
    balanceDue > 0 &&
    typeof onRecordPayment === 'function';

  const handleDownload = async () => {
    setDownloading(true);
    try {
      await onDownloadPdf(receipt);
    } catch {
      toast.error('Failed to download PDF receipt.');
    } finally {
      setDownloading(false);
    }
  };

  const handleCopyShare = async () => {
    if (!shareUrl) return;
    try {
      await navigator.clipboard.writeText(shareUrl);
      toast.success('Receipt share link copied!');
    } catch {
      toast.error('Could not copy link.');
    }
  };

  const handleNotifyShare = async () => {
    if (!onShare) return;
    setSharing(true);
    try {
      await onShare(receipt);
      toast.success('Receipt shared with customer!');
    } catch {
      toast.error('Failed to send receipt notification.');
    } finally {
      setSharing(false);
    }
  };

  const handleSubmitPayment = async (e) => {
    e.preventDefault();
    setPayError(null);
    const amt = Number(payAmount);
    if (!Number.isFinite(amt) || amt <= 0) {
      setPayError('Enter a valid amount greater than zero.');
      return;
    }
    if (amt > balanceDue) {
      setPayError(`Amount cannot exceed balance due (${formatCurrency(balanceDue, receipt.currency)}).`);
      return;
    }
    setPaySaving(true);
    try {
      await onRecordPayment(receipt.id, {
        amount: Number(amt.toFixed(2)),
        paymentMethod: payMethod,
        referenceNote: payRef.trim() || null,
      });
      toast.success('Payment recorded!');
      setPayOpen(false);
      setPayAmount('');
      setPayRef('');
    } catch (err) {
      setPayError(err?.response?.data?.message || 'Failed to record payment.');
    } finally {
      setPaySaving(false);
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={`Receipt ${receipt.receiptNumber}`}
      subtitle={`${receipt.shopName}${receipt.bookingReference ? ` · Booking #${receipt.bookingReference}` : ''}`}
      size="lg"
      footer={
        <div className="flex w-full flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap gap-2">
            {shareUrl && (
              <Button variant="secondary" size="sm" icon={Copy} onClick={handleCopyShare}>
                Copy Link
              </Button>
            )}
            {allowShare && onShare && receipt.paymentStatus !== 'PENDING_BILL' && (
              <Button variant="secondary" size="sm" icon={Mail} loading={sharing} onClick={handleNotifyShare}>
                Send Notification
              </Button>
            )}
          </div>
          <div className="flex flex-wrap gap-2">
            <Button variant="ghost" size="sm" icon={Printer} onClick={() => window.print()}>
              Print
            </Button>
            <Button size="sm" icon={Download} loading={downloading} onClick={handleDownload}>
              Download PDF
            </Button>
          </div>
        </div>
      }
    >
      <div className="space-y-5">
        {/* Header Summary */}
        <div className="flex flex-wrap items-start justify-between gap-3 rounded-xl bg-gradient-to-r from-brand-indigo to-brand-violet p-4 text-white">
          <div>
            <p className="text-lg font-extrabold">{receipt.shopName}</p>
            {receipt.shopAddress && <p className="text-xs text-indigo-100">{receipt.shopAddress}</p>}
            {receipt.shopPhone && <p className="text-xs text-indigo-100">{receipt.shopPhone}</p>}
          </div>
          <div className="text-right">
            <Badge className="border-white/30 bg-white/15 text-white">{status.label}</Badge>
            <p className="mt-1.5 font-mono text-xs text-indigo-100">{receipt.receiptNumber}</p>
            <p className="text-[11px] text-indigo-200">
              {formatDate(receipt.issuedAt || receipt.createdAt)} ·{' '}
              {formatTime(receipt.issuedAt || receipt.createdAt)}
            </p>
          </div>
        </div>

        {/* Customer & Visit Info */}
        <div className="grid grid-cols-1 gap-3 rounded-xl border border-brand-border bg-slate-50/70 p-3.5 text-xs sm:grid-cols-2">
          <div>
            <p className="font-bold uppercase tracking-wide text-slate-400">Billed To</p>
            <p className="mt-1 text-sm font-bold text-slate-900">{receipt.customerName}</p>
            {receipt.customerPhone && <p className="text-slate-600">{receipt.customerPhone}</p>}
            {receipt.customerEmail && <p className="text-slate-600">{receipt.customerEmail}</p>}
          </div>
          <div>
            <p className="font-bold uppercase tracking-wide text-slate-400">Service Details</p>
            <p className="mt-1 text-slate-700">
              <strong>Staff:</strong> {receipt.employeeName || '—'}
            </p>
            <p className="text-slate-700">
              <strong>Appointment:</strong> {formatDate(receipt.appointmentStartTime)},{' '}
              {formatTime(receipt.appointmentStartTime)}
            </p>
            {receipt.issuedByName && (
              <p className="text-slate-500">
                Issued by {receipt.issuedByName}
              </p>
            )}
          </div>
        </div>

        {/* Items Table */}
        <div className="overflow-hidden rounded-xl border border-brand-border">
          <table className="min-w-full divide-y divide-slate-100 text-sm">
            <thead className="bg-slate-50 text-[11px] font-bold uppercase tracking-wide text-slate-500">
              <tr>
                <th className="px-3.5 py-2.5 text-left">Item</th>
                <th className="px-3.5 py-2.5 text-left">Type</th>
                <th className="px-3.5 py-2.5 text-right">Amount</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 bg-white">
              {(receipt.items || []).map((item) => (
                <tr key={item.id}>
                  <td className="px-3.5 py-2.5 font-medium text-slate-800">{item.label}</td>
                  <td className="px-3.5 py-2.5 text-xs text-slate-500">
                    {item.itemType === 'CHARGE' ? 'Add-on Charge' : 'Service'}
                  </td>
                  <td className="px-3.5 py-2.5 text-right font-semibold text-slate-900">
                    {formatCurrency(item.lineTotal, receipt.currency)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {/* Totals */}
        <div className="ml-auto max-w-xs space-y-1.5 text-sm">
          <div className="flex justify-between text-slate-600">
            <span>Subtotal</span>
            <span>{formatCurrency(receipt.subtotal, receipt.currency)}</span>
          </div>
          {Number(receipt.additionalChargesTotal) > 0 && (
            <div className="flex justify-between text-slate-600">
              <span>Additional Charges</span>
              <span>+ {formatCurrency(receipt.additionalChargesTotal, receipt.currency)}</span>
            </div>
          )}
          {Number(receipt.discountAmount) > 0 && (
            <div className="flex justify-between text-teal-700 dark:text-teal-300">
              <span>
                Discount
                {receipt.discountType === 'PERCENT' ? ` (${receipt.discountValue}%)` : ''}
              </span>
              <span>- {formatCurrency(receipt.discountAmount, receipt.currency)}</span>
            </div>
          )}
          {receipt.discountReason && (
            <p className="text-right text-[11px] text-slate-400">{receipt.discountReason}</p>
          )}
          <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-extrabold text-slate-900">
            <span>Total</span>
            <span>{formatCurrency(receipt.totalAmount, receipt.currency)}</span>
          </div>
          <div className="flex justify-between text-xs font-semibold text-emerald-600">
            <span>Amount Paid</span>
            <span>{formatCurrency(receipt.amountPaid, receipt.currency)}</span>
          </div>
          <div className="flex justify-between text-xs font-bold text-rose-600">
            <span>Balance Due</span>
            <span>{formatCurrency(receipt.balanceDue, receipt.currency)}</span>
          </div>
        </div>

        {/* Record Follow-up Payment (Owner) */}
        {canPay && (
          <div className="rounded-xl border border-amber-200 bg-amber-50/60 p-3.5 dark:border-amber-800/60 dark:bg-amber-950/30">
            {!payOpen ? (
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="text-xs font-medium text-amber-800 dark:text-amber-200">
                  Outstanding balance: <strong>{formatCurrency(balanceDue, receipt.currency)}</strong>
                </p>
                <Button
                  size="sm"
                  icon={PlusCircle}
                  onClick={() => {
                    setPayAmount(String(balanceDue));
                    setPayError(null);
                    setPayOpen(true);
                  }}
                >
                  Record Payment
                </Button>
              </div>
            ) : (
              <form onSubmit={handleSubmitPayment} className="space-y-3">
                <p className="flex items-center gap-1.5 text-xs font-bold text-slate-800">
                  <CreditCard className="h-4 w-4 text-brand-violet" /> Record Follow-up Payment
                </p>
                <ErrorBanner message={payError} onDismiss={() => setPayError(null)} />
                <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                  <input
                    type="number"
                    min="0.01"
                    max={balanceDue}
                    step="0.01"
                    required
                    value={payAmount}
                    onChange={(e) => setPayAmount(e.target.value)}
                    placeholder="Amount"
                    className="input-field py-2 text-sm"
                  />
                  <select
                    value={payMethod}
                    onChange={(e) => setPayMethod(e.target.value)}
                    className="input-field py-2 text-sm"
                  >
                    {PAYMENT_METHODS.map((m) => (
                      <option key={m.value} value={m.value}>
                        {m.label}
                      </option>
                    ))}
                  </select>
                  <input
                    type="text"
                    value={payRef}
                    onChange={(e) => setPayRef(e.target.value)}
                    placeholder="Ref / Txn Note"
                    className="input-field py-2 text-sm"
                  />
                </div>
                <div className="flex justify-end gap-2">
                  <Button variant="secondary" size="sm" onClick={() => setPayOpen(false)}>
                    Cancel
                  </Button>
                  <Button type="submit" size="sm" loading={paySaving}>
                    Save Payment
                  </Button>
                </div>
              </form>
            )}
          </div>
        )}

        {/* Payment History */}
        {(receipt.payments || []).length > 0 && (
          <div>
            <p className="mb-2 text-[11px] font-bold uppercase tracking-wide text-slate-500">
              Payment History
            </p>
            <div className="divide-y divide-slate-100 rounded-xl border border-brand-border bg-white">
              {receipt.payments.map((p) => (
                <div key={p.id} className="flex flex-wrap items-center justify-between gap-2 px-3.5 py-2.5 text-xs">
                  <div>
                    <span className="font-bold text-slate-800">
                      {getPaymentMethodLabel(p.paymentMethod)}
                    </span>
                    {p.referenceNote && (
                      <span className="ml-2 text-slate-500">· {p.referenceNote}</span>
                    )}
                    <p className="text-[11px] text-slate-400">
                      {formatDate(p.paidAt)}, {formatTime(p.paidAt)}
                      {p.recordedByName ? ` · by ${p.recordedByName}` : ''}
                    </p>
                  </div>
                  <span className="text-sm font-bold text-emerald-600">
                    {formatCurrency(p.amount, receipt.currency)}
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}

        {receipt.notes && (
          <p className="rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-600">
            <strong>Notes:</strong> {receipt.notes}
          </p>
        )}
      </div>
    </Modal>
  );
}
