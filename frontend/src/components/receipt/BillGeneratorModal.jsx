import React, { useEffect, useMemo, useState } from 'react';
import { Plus, Receipt, Trash2 } from 'lucide-react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import ErrorBanner from '../common/ErrorBanner';
import { formatCurrency } from '../../utils/currency';
import { PAYMENT_METHODS } from '../../utils/statusStyles';

function toNum(v) {
  const n = Number(v);
  return Number.isFinite(n) ? n : 0;
}

export default function BillGeneratorModal({
  isOpen,
  onClose,
  appointment,
  existingReceipt,
  onSubmit,
  submitting,
  title = 'Generate Digital Receipt',
  submitLabel = 'Generate Receipt',
}) {
  const [charges, setCharges] = useState([]);
  const [discountType, setDiscountType] = useState('AMOUNT');
  const [discountValue, setDiscountValue] = useState('0');
  const [discountReason, setDiscountReason] = useState('');
  const [paymentMode, setPaymentMode] = useState('FULL'); // FULL | PARTIAL | UNPAID
  const [paymentAmount, setPaymentAmount] = useState('');
  const [paymentMethod, setPaymentMethod] = useState('UPI');
  const [paymentReference, setPaymentReference] = useState('');
  const [notes, setNotes] = useState('');
  const [shareWithCustomer, setShareWithCustomer] = useState(true);
  const [error, setError] = useState(null);

  // Auto-populate services from existing receipt or appointment snapshot
  const serviceLines = useMemo(() => {
    if (existingReceipt?.items?.length) {
      const svcs = existingReceipt.items.filter((i) => i.itemType === 'SERVICE');
      if (svcs.length) return svcs.map((i) => ({ label: i.label, amount: Number(i.lineTotal || 0) }));
    }
    if (appointment?.services?.length) {
      return appointment.services.map((s) => ({
        label: s.serviceName || s.name || 'Service',
        amount: Number(s.priceSnapshot ?? s.price ?? 0),
      }));
    }
    if (appointment) {
      return [
        {
          label: appointment.serviceName || 'Service',
          amount: Number(appointment.priceSnapshot ?? appointment.price ?? 0),
        },
      ];
    }
    return [];
  }, [appointment, existingReceipt]);

  const subtotal = useMemo(
    () => Number(serviceLines.reduce((sum, s) => sum + s.amount, 0).toFixed(2)),
    [serviceLines]
  );
  const alreadyPaid = Number(existingReceipt?.amountPaid || 0);

  useEffect(() => {
    if (!isOpen) return;
    setError(null);
    if (existingReceipt) {
      const existingCharges = (existingReceipt.items || [])
        .filter((i) => i.itemType === 'CHARGE')
        .map((c, idx) => ({ id: `${idx}-${Date.now()}`, label: c.label, amount: String(c.lineTotal) }));
      setCharges(existingCharges);
      setDiscountType(existingReceipt.discountType || 'AMOUNT');
      setDiscountValue(String(existingReceipt.discountValue ?? 0));
      setDiscountReason(existingReceipt.discountReason || '');
      setNotes(existingReceipt.notes || '');
    } else {
      setCharges([]);
      setDiscountType('AMOUNT');
      setDiscountValue('0');
      setDiscountReason('');
      setNotes('');
    }
    setPaymentMode('FULL');
    setPaymentAmount('');
    setPaymentMethod('UPI');
    setPaymentReference('');
    setShareWithCustomer(true);
  }, [isOpen, existingReceipt, appointment?.id]);

  const chargesTotal = useMemo(
    () => Number(charges.reduce((sum, c) => sum + Math.max(0, toNum(c.amount)), 0).toFixed(2)),
    [charges]
  );
  const grossTotal = Number((subtotal + chargesTotal).toFixed(2));
  const rawDiscVal = Math.max(0, toNum(discountValue));
  const discountAmount = useMemo(() => {
    if (discountType === 'PERCENT') {
      const pct = Math.min(100, rawDiscVal);
      return Number(((grossTotal * pct) / 100).toFixed(2));
    }
    return Number(rawDiscVal.toFixed(2));
  }, [discountType, rawDiscVal, grossTotal]);

  const grandTotal = Number(Math.max(0, grossTotal - discountAmount).toFixed(2));
  const remainingBeforeNewPayment = Number(Math.max(0, grandTotal - alreadyPaid).toFixed(2));
  const effectivePayment =
    paymentMode === 'UNPAID'
      ? 0
      : paymentMode === 'FULL'
        ? remainingBeforeNewPayment
        : Math.max(0, toNum(paymentAmount));
  const balanceAfter = Number(Math.max(0, remainingBeforeNewPayment - effectivePayment).toFixed(2));

  const addCharge = () => {
    setCharges((prev) => [...prev, { id: `${Date.now()}-${Math.random()}`, label: '', amount: '' }]);
  };

  const updateCharge = (id, key, value) => {
    setCharges((prev) => prev.map((c) => (c.id === id ? { ...c, [key]: value } : c)));
  };

  const removeCharge = (id) => {
    setCharges((prev) => prev.filter((c) => c.id !== id));
  };

  const handleConfirm = async () => {
    setError(null);
    // Client-side validation mirroring server rules
    for (const c of charges) {
      const amt = toNum(c.amount);
      if (amt < 0) return setError('Additional charge amounts cannot be negative.');
      if ((c.label || '').trim() === '' && amt > 0) {
        return setError('Please enter a label for every additional charge.');
      }
    }
    if (rawDiscVal < 0) return setError('Discount cannot be negative.');
    if (discountType === 'PERCENT' && rawDiscVal > 100) {
      return setError('Percentage discount cannot exceed 100%.');
    }
    if (discountType === 'AMOUNT' && rawDiscVal > grossTotal) {
      return setError('Discount cannot exceed subtotal plus additional charges.');
    }
    if (grandTotal < alreadyPaid) {
      return setError(`Total cannot be less than already paid (${formatCurrency(alreadyPaid)}).`);
    }
    if (paymentMode === 'PARTIAL') {
      if (effectivePayment <= 0) return setError('Enter a partial payment amount greater than zero.');
      if (effectivePayment > remainingBeforeNewPayment) {
        return setError(
          `Payment cannot exceed balance due (${formatCurrency(remainingBeforeNewPayment)}).`
        );
      }
    }

    const payload = {
      discountType,
      discountValue: Number(rawDiscVal.toFixed(2)),
      discountReason: discountReason.trim() || null,
      additionalCharges: charges
        .filter((c) => (c.label || '').trim() !== '' && toNum(c.amount) > 0)
        .map((c) => ({ label: c.label.trim(), amount: Number(toNum(c.amount).toFixed(2)) })),
      initialPaymentAmount: Number(effectivePayment.toFixed(2)),
      paymentMethod: effectivePayment > 0 ? paymentMethod : null,
      paymentReference: effectivePayment > 0 ? paymentReference.trim() || null : null,
      notes: notes.trim() || null,
      shareWithCustomer,
    };

    try {
      await onSubmit(payload);
    } catch (err) {
      setError(err?.response?.data?.message || err?.message || 'Could not generate receipt.');
    }
  };

  if (!appointment && !existingReceipt) return null;
  const customerName =
    existingReceipt?.customerName ||
    appointment?.customerName ||
    appointment?.guestName ||
    'Guest Customer';
  const ref = existingReceipt?.bookingReference || appointment?.bookingReference;

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={title}
      subtitle={`${customerName}${ref ? ` · #${ref}` : ''}`}
      size="lg"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={submitting}>
            Cancel
          </Button>
          <Button icon={Receipt} onClick={handleConfirm} loading={submitting}>
            {submitLabel}
          </Button>
        </>
      }
    >
      <div className="space-y-5">
        <ErrorBanner message={error} onDismiss={() => setError(null)} />

        {/* Auto-populated Services */}
        <div className="rounded-xl border border-brand-border bg-slate-50/70 p-3.5">
          <p className="mb-2 text-[11px] font-bold uppercase tracking-wide text-slate-500">
            Appointment Services (Auto-populated)
          </p>
          <div className="space-y-1.5">
            {serviceLines.map((s, idx) => (
              <div key={idx} className="flex items-center justify-between text-sm">
                <span className="font-medium text-slate-800">{s.label}</span>
                <span className="font-semibold text-slate-900">{formatCurrency(s.amount)}</span>
              </div>
            ))}
          </div>
          <div className="mt-2.5 flex items-center justify-between border-t border-slate-200 pt-2 text-xs font-semibold text-slate-600">
            <span>Services Subtotal</span>
            <span>{formatCurrency(subtotal)}</span>
          </div>
        </div>

        {/* Additional Charges */}
        <div>
          <div className="mb-2 flex items-center justify-between">
            <label className="text-xs font-bold uppercase tracking-wide text-slate-500">
              Additional Charges
            </label>
            <button
              type="button"
              onClick={addCharge}
              className="inline-flex items-center gap-1 rounded-lg bg-indigo-50 px-2.5 py-1 text-xs font-semibold text-brand-violet transition hover:bg-indigo-100"
            >
              <Plus className="h-3.5 w-3.5" /> Add Charge
            </button>
          </div>
          {charges.length === 0 ? (
            <p className="text-xs text-slate-400">
              No extra charges added (e.g. products, consumables, home visit fee).
            </p>
          ) : (
            <div className="space-y-2">
              {charges.map((c) => (
                <div key={c.id} className="flex items-center gap-2">
                  <input
                    type="text"
                    placeholder="Charge description"
                    value={c.label}
                    onChange={(e) => updateCharge(c.id, 'label', e.target.value)}
                    className="input-field flex-1 py-2 text-sm"
                  />
                  <input
                    type="number"
                    min="0"
                    step="0.01"
                    placeholder="Amount"
                    value={c.amount}
                    onChange={(e) => updateCharge(c.id, 'amount', e.target.value)}
                    className="input-field w-28 py-2 text-right text-sm"
                  />
                  <button
                    type="button"
                    onClick={() => removeCharge(c.id)}
                    className="rounded-lg p-2 text-slate-400 transition hover:bg-rose-50 hover:text-rose-600"
                    aria-label="Remove charge"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Discount */}
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-600">Discount Type</label>
            <select
              value={discountType}
              onChange={(e) => setDiscountType(e.target.value)}
              className="input-field py-2 text-sm"
            >
              <option value="AMOUNT">Flat Amount (₹)</option>
              <option value="PERCENT">Percentage (%)</option>
            </select>
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-600">
              Discount {discountType === 'PERCENT' ? '(%)' : '(₹)'}
            </label>
            <input
              type="number"
              min="0"
              max={discountType === 'PERCENT' ? 100 : grossTotal}
              step="0.01"
              value={discountValue}
              onChange={(e) => setDiscountValue(e.target.value)}
              className="input-field py-2 text-sm"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-600">
              Discount Reason
            </label>
            <input
              type="text"
              placeholder="e.g. Loyalty / Promo"
              value={discountReason}
              onChange={(e) => setDiscountReason(e.target.value)}
              className="input-field py-2 text-sm"
            />
          </div>
        </div>

        {/* Totals Summary */}
        <div className="rounded-xl border border-indigo-100 bg-indigo-50/50 p-4 text-sm dark:border-indigo-900/50 dark:bg-indigo-950/35">
          <div className="flex justify-between text-slate-600">
            <span>Subtotal + Add-ons</span>
            <span>{formatCurrency(grossTotal)}</span>
          </div>
          {discountAmount > 0 && (
            <div className="mt-1 flex justify-between text-teal-700 dark:text-teal-300">
              <span>Discount</span>
              <span>- {formatCurrency(discountAmount)}</span>
            </div>
          )}
          <div className="mt-2 flex items-center justify-between border-t border-indigo-200/70 pt-2 text-base font-extrabold text-brand-indigo">
            <span>Total Payable</span>
            <span>{formatCurrency(grandTotal)}</span>
          </div>
          {alreadyPaid > 0 && (
            <div className="mt-1 flex justify-between text-xs font-semibold text-emerald-700">
              <span>Already Paid</span>
              <span>{formatCurrency(alreadyPaid)}</span>
            </div>
          )}
        </div>

        {/* Payment Recording */}
        <div className="space-y-3">
          <label className="block text-xs font-bold uppercase tracking-wide text-slate-500">
            Payment Details
          </label>
          <div className="grid grid-cols-3 gap-2">
            {[
              { id: 'FULL', label: 'Full Payment' },
              { id: 'PARTIAL', label: 'Partial Payment' },
              { id: 'UNPAID', label: 'Pay Later' },
            ].map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => setPaymentMode(opt.id)}
                className={`rounded-xl border px-3 py-2 text-xs font-semibold transition ${
                  paymentMode === opt.id
                    ? 'border-brand-violet bg-brand-violet text-white shadow-sm'
                    : 'border-brand-border bg-white text-slate-700 hover:bg-slate-50'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>

          {paymentMode !== 'UNPAID' && (
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              <div>
                <label className="mb-1 block text-xs font-semibold text-slate-600">
                  Payment Method
                </label>
                <select
                  value={paymentMethod}
                  onChange={(e) => setPaymentMethod(e.target.value)}
                  className="input-field py-2 text-sm"
                >
                  {PAYMENT_METHODS.map((m) => (
                    <option key={m.value} value={m.value}>
                      {m.label}
                    </option>
                  ))}
                </select>
              </div>
              {paymentMode === 'PARTIAL' ? (
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-600">
                    Amount Paid Now
                  </label>
                  <input
                    type="number"
                    min="0.01"
                    max={remainingBeforeNewPayment}
                    step="0.01"
                    value={paymentAmount}
                    onChange={(e) => setPaymentAmount(e.target.value)}
                    placeholder={`Max ${remainingBeforeNewPayment}`}
                    className="input-field py-2 text-sm"
                  />
                </div>
              ) : (
                <div>
                  <label className="mb-1 block text-xs font-semibold text-slate-600">
                    Amount Paid
                  </label>
                  <input
                    type="text"
                    readOnly
                    value={formatCurrency(remainingBeforeNewPayment)}
                    className="input-field bg-slate-50 py-2 text-sm font-semibold"
                  />
                </div>
              )}
              <div>
                <label className="mb-1 block text-xs font-semibold text-slate-600">
                  Ref / Txn Note
                </label>
                <input
                  type="text"
                  placeholder="Optional (UPI ref, card last 4)"
                  value={paymentReference}
                  onChange={(e) => setPaymentReference(e.target.value)}
                  className="input-field py-2 text-sm"
                />
              </div>
            </div>
          )}

          <p className="text-xs font-medium text-slate-500">
            Remaining balance after this entry:{' '}
            <strong className={balanceAfter > 0 ? 'text-rose-600' : 'text-emerald-600'}>
              {formatCurrency(balanceAfter)}
            </strong>
          </p>
        </div>

        {/* Notes & Share toggle */}
        <div className="space-y-3">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-600">
              Receipt Notes (optional)
            </label>
            <input
              type="text"
              placeholder="e.g. Thank you! Valid for 7-day touch-up."
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              className="input-field py-2 text-sm"
            />
          </div>
          <label className="flex items-center gap-2 text-xs font-medium text-slate-700">
            <input
              type="checkbox"
              checked={shareWithCustomer}
              onChange={(e) => setShareWithCustomer(e.target.checked)}
              className="rounded border-slate-300 text-brand-violet"
            />
            Notify &amp; share digital receipt with customer immediately
          </label>
        </div>
      </div>
    </Modal>
  );
}
