import React, { useEffect, useState } from 'react';
import { Calendar, Clock } from 'lucide-react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import ErrorBanner from '../common/ErrorBanner';
import Spinner from '../common/Spinner';
import { shopApi } from '../../api/shopApi';
import { appointmentApi } from '../../api/appointmentApi';
import { formatTime, toInputDate } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function RescheduleModal({ isOpen, onClose, appointment, onSuccess }) {
  const [date, setDate] = useState(toInputDate());
  const [slots, setSlots] = useState([]);
  const [selectedSlot, setSelectedSlot] = useState(null);
  const [loadingSlots, setLoadingSlots] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!isOpen || !appointment?.shopId || !appointment?.serviceId) return;
    let active = true;
    setLoadingSlots(true);
    setError(null);
    setSelectedSlot(null);

    shopApi
      .getAvailability(appointment.shopId, {
        serviceId: appointment.serviceId,
        date,
        employeeId: appointment.employeeId || undefined,
      })
      .then((data) => {
        if (!active) return;
        const list = Array.isArray(data) ? data : data?.slots || data?.availableSlots || [];
        setSlots(list);
      })
      .catch((err) => {
        if (!active) return;
        setError(extractErrorMessage(err, 'Failed to load available slots.'));
        setSlots([]);
      })
      .finally(() => {
        if (active) setLoadingSlots(false);
      });

    return () => {
      active = false;
    };
  }, [isOpen, appointment, date]);

  const handleConfirm = async () => {
    if (!selectedSlot) return;
    setSubmitting(true);
    setError(null);
    try {
      await appointmentApi.reschedule(appointment.id, {
        newStartTime: selectedSlot.startTime || selectedSlot.start,
        employeeId: selectedSlot.employeeId || appointment.employeeId,
      });
      onSuccess?.();
      onClose();
    } catch (err) {
      setError(extractErrorMessage(err, 'Could not reschedule appointment.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title="Reschedule Appointment"
      subtitle={appointment ? `${appointment.serviceName} at ${appointment.shopName}` : ''}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={submitting}>
            Cancel
          </Button>
          <Button onClick={handleConfirm} disabled={!selectedSlot} loading={submitting}>
            Confirm New Time
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <ErrorBanner message={error} onDismiss={() => setError(null)} />

        <div>
          <label className="mb-1.5 flex items-center gap-1.5 text-sm font-medium text-slate-700">
            <Calendar className="h-4 w-4 text-brand-violet" /> Select New Date
          </label>
          <input
            type="date"
            min={toInputDate()}
            value={date}
            onChange={(e) => setDate(e.target.value)}
            className="input-field"
          />
        </div>

        <div>
          <label className="mb-2 flex items-center gap-1.5 text-sm font-medium text-slate-700">
            <Clock className="h-4 w-4 text-brand-teal" /> Available Time Slots
          </label>
          {loadingSlots ? (
            <Spinner label="Checking availability..." />
          ) : slots.length === 0 ? (
            <div className="rounded-lg border border-dashed border-slate-300 bg-slate-50 px-4 py-6 text-center text-sm text-slate-500">
              No slots available on this date. Try selecting another day.
            </div>
          ) : (
            <div className="grid grid-cols-3 gap-2 sm:grid-cols-4">
              {slots.map((slot, idx) => {
                const startVal = slot.startTime || slot.start;
                const isAvailable = slot.available !== false;
                const isSelected =
                  selectedSlot && (selectedSlot.startTime || selectedSlot.start) === startVal;
                return (
                  <button
                    key={`${startVal}-${slot.employeeId || idx}`}
                    type="button"
                    disabled={!isAvailable}
                    onClick={() => setSelectedSlot(slot)}
                    className={`rounded-lg border px-2 py-2 text-xs font-semibold transition ${
                      isSelected
                        ? 'border-brand-violet bg-brand-violet text-white shadow-sm'
                        : isAvailable
                        ? 'border-teal-200 bg-teal-50/70 text-teal-800 hover:border-brand-teal hover:bg-teal-100'
                        : 'cursor-not-allowed border-slate-200 bg-slate-100 text-slate-400 line-through'
                    }`}
                  >
                    {formatTime(startVal)}
                  </button>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </Modal>
  );
}
