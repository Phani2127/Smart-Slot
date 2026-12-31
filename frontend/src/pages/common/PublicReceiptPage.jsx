import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Download, Printer, Receipt } from 'lucide-react';
import { receiptApi } from '../../api/receiptApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import EmptyState from '../../components/common/EmptyState';
import Spinner from '../../components/common/Spinner';
import { formatCurrency } from '../../utils/currency';
import { formatDate, formatTime } from '../../utils/dateTime';
import { getPaymentMethodLabel, getPaymentStatus } from '../../utils/statusStyles';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function PublicReceiptPage() {
  const { shareToken } = useParams();
  const [receipt, setReceipt] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [downloading, setDownloading] = useState(false);

  useEffect(() => {
    setLoading(true);
    receiptApi
      .getPublicReceipt(shareToken)
      .then((data) => setReceipt(data))
      .catch((err) => setError(extractErrorMessage(err, 'Receipt not found or link expired.')))
      .finally(() => setLoading(false));
  }, [shareToken]);

  const handleDownload = async () => {
    if (!receipt) return;
    setDownloading(true);
    try {
      await receiptApi.downloadPublicPdf(shareToken, receipt.receiptNumber);
    } finally {
      setDownloading(false);
    }
  };

  if (loading) return <Spinner fullPage label="Loading digital receipt..." />;
  if (error || !receipt) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-brand-canvas p-4">
        <div className="w-full max-w-md">
          <EmptyState icon={Receipt} title="Receipt Unavailable" description={error} />
        </div>
      </div>
    );
  }

  const st = getPaymentStatus(receipt.paymentStatus);

  return (
    <div className="min-h-screen bg-brand-canvas px-4 py-8 sm:px-6">
      <div className="mx-auto max-w-2xl space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2 print:hidden">
          <div className="flex items-center gap-2">
            <img src="/brand/smartslot-icon.svg" alt="SmartSlot" className="h-7 w-7" />
            <span className="text-sm font-extrabold text-brand-indigo">SmartSlot Digital Receipt</span>
          </div>
          <div className="flex gap-2">
            <Button variant="secondary" size="sm" icon={Printer} onClick={() => window.print()}>
              Print
            </Button>
            <Button size="sm" icon={Download} loading={downloading} onClick={handleDownload}>
              Download PDF
            </Button>
          </div>
        </div>

        <div className="card overflow-hidden">
          <div className="flex flex-wrap items-start justify-between gap-3 bg-gradient-to-r from-brand-indigo to-brand-violet p-6 text-white">
            <div>
              <h1 className="text-xl font-extrabold">{receipt.shopName}</h1>
              {receipt.shopAddress && <p className="mt-1 text-xs text-indigo-100">{receipt.shopAddress}</p>}
              {receipt.shopPhone && <p className="text-xs text-indigo-100">{receipt.shopPhone}</p>}
            </div>
            <div className="text-right">
              <Badge className="border-white/30 bg-white/15 text-white">{st.label}</Badge>
              <p className="mt-2 font-mono text-sm font-bold">{receipt.receiptNumber}</p>
              <p className="text-xs text-indigo-200">
                {formatDate(receipt.issuedAt || receipt.createdAt)} ·{' '}
                {formatTime(receipt.issuedAt || receipt.createdAt)}
              </p>
            </div>
          </div>

          <div className="space-y-5 p-6">
            <div className="grid grid-cols-1 gap-3 rounded-xl bg-slate-50 p-4 text-xs sm:grid-cols-2">
              <div>
                <p className="font-bold uppercase tracking-wide text-slate-400">Billed To</p>
                <p className="mt-1 text-sm font-bold text-slate-900">{receipt.customerName}</p>
                {receipt.customerPhone && <p className="text-slate-600">{receipt.customerPhone}</p>}
                {receipt.customerEmail && <p className="text-slate-600">{receipt.customerEmail}</p>}
              </div>
              <div>
                <p className="font-bold uppercase tracking-wide text-slate-400">Appointment</p>
                <p className="mt-1 text-slate-700">
                  <strong>Ref:</strong> #{receipt.bookingReference}
                </p>
                <p className="text-slate-700">
                  <strong>Staff:</strong> {receipt.employeeName || '—'}
                </p>
                <p className="text-slate-700">
                  <strong>Date:</strong> {formatDate(receipt.appointmentStartTime)},{' '}
                  {formatTime(receipt.appointmentStartTime)}
                </p>
              </div>
            </div>

            <div className="overflow-hidden rounded-xl border border-brand-border">
              <table className="min-w-full divide-y divide-slate-100 text-sm">
                <thead className="bg-slate-50 text-[11px] font-bold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-4 py-2.5 text-left">Description</th>
                    <th className="px-4 py-2.5 text-left">Type</th>
                    <th className="px-4 py-2.5 text-right">Amount</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {(receipt.items || []).map((item) => (
                    <tr key={item.id}>
                      <td className="px-4 py-2.5 font-medium text-slate-800">{item.label}</td>
                      <td className="px-4 py-2.5 text-xs text-slate-500">
                        {item.itemType === 'CHARGE' ? 'Add-on Charge' : 'Service'}
                      </td>
                      <td className="px-4 py-2.5 text-right font-semibold text-slate-900">
                        {formatCurrency(item.lineTotal, receipt.currency)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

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
                <div className="flex justify-between text-teal-700">
                  <span>Discount</span>
                  <span>- {formatCurrency(receipt.discountAmount, receipt.currency)}</span>
                </div>
              )}
              <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-extrabold text-slate-900">
                <span>Total</span>
                <span>{formatCurrency(receipt.totalAmount, receipt.currency)}</span>
              </div>
              <div className="flex justify-between text-xs font-semibold text-emerald-600">
                <span>Paid</span>
                <span>{formatCurrency(receipt.amountPaid, receipt.currency)}</span>
              </div>
              <div className="flex justify-between text-xs font-bold text-rose-600">
                <span>Balance Due</span>
                <span>{formatCurrency(receipt.balanceDue, receipt.currency)}</span>
              </div>
            </div>

            {(receipt.payments || []).length > 0 && (
              <div>
                <p className="mb-2 text-[11px] font-bold uppercase tracking-wide text-slate-500">
                  Payment History
                </p>
                <div className="divide-y divide-slate-100 rounded-xl border border-brand-border">
                  {receipt.payments.map((p) => (
                    <div key={p.id} className="flex items-center justify-between px-4 py-2.5 text-xs">
                      <div>
                        <span className="font-bold text-slate-800">
                          {getPaymentMethodLabel(p.paymentMethod)}
                        </span>
                        {p.referenceNote && <span className="ml-2 text-slate-500">· {p.referenceNote}</span>}
                        <p className="text-[11px] text-slate-400">
                          {formatDate(p.paidAt)}, {formatTime(p.paidAt)}
                        </p>
                      </div>
                      <span className="font-bold text-emerald-600">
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

            <p className="border-t border-slate-100 pt-4 text-center text-xs text-slate-400">
              Thank you for choosing {receipt.shopName} · Powered by SmartSlot
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
