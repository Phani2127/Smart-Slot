import React from 'react';
import { Calendar, Clock, FileWarning, Receipt, RotateCcw, Star, User, XCircle } from 'lucide-react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import { getAppointmentStatus } from '../../utils/statusStyles';
import { formatCurrency } from '../../utils/currency';
import { formatDate, formatDuration, formatTime, isFutureDate } from '../../utils/dateTime';

export default function AppointmentCard({
  appointment,
  onCancel,
  onReschedule,
  onReview,
  onReceipt,
  onComplaint,
}) {
  const statusInfo = getAppointmentStatus(appointment.status);
  const canModify = appointment.status === 'CONFIRMED' && isFutureDate(appointment.startTime);
  const canReview = appointment.status === 'COMPLETED' && !appointment.hasReview;
  const price = appointment.priceSnapshot ?? appointment.price;
  const duration = appointment.durationMinutesSnapshot ?? appointment.durationMinutes;

  return (
    <div className="card p-5 transition hover:border-indigo-200">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="text-base font-bold text-slate-900">
              {appointment.shopName || 'Shop Appointment'}
            </h3>
            <Badge className={statusInfo.className} dotClassName={statusInfo.dot}>
              {statusInfo.label}
            </Badge>
          </div>
          <p className="mt-1 text-sm font-medium text-brand-violet">
            {appointment.serviceName || 'Service'}
            {duration ? ` • ${formatDuration(duration)}` : ''}
          </p>
        </div>

        <div className="text-right">
          <p className="text-base font-bold text-slate-900">
            {price !== undefined && price !== null ? formatCurrency(price) : '—'}
          </p>
          {appointment.bookingReference && (
            <p className="font-mono text-[11px] text-slate-400">
              #{appointment.bookingReference}
            </p>
          )}
        </div>
      </div>

      <div className="mt-4 grid grid-cols-1 gap-2.5 rounded-lg bg-slate-50 px-3.5 py-3 text-xs text-slate-600 sm:grid-cols-3">
        <div className="flex items-center gap-2">
          <Calendar className="h-4 w-4 shrink-0 text-brand-indigo" />
          <span className="font-medium text-slate-800">{formatDate(appointment.startTime)}</span>
        </div>
        <div className="flex items-center gap-2">
          <Clock className="h-4 w-4 shrink-0 text-brand-teal" />
          <span className="font-medium text-slate-800">
            {formatTime(appointment.startTime)} – {formatTime(appointment.endTime)}
          </span>
        </div>
        <div className="flex items-center gap-2">
          <User className="h-4 w-4 shrink-0 text-slate-400" />
          <span className="truncate">{appointment.employeeName || 'Assigned Staff'}</span>
        </div>
      </div>

      {appointment.cancellationReason && (
        <p className="mt-3 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
          <span className="font-semibold">Cancellation reason:</span>{' '}
          {appointment.cancellationReason}
        </p>
      )}

      {appointment.customerNotes && (
        <p className="mt-2 text-xs text-slate-500">
          <span className="font-semibold">Notes:</span> {appointment.customerNotes}
        </p>
      )}

      <div className="mt-4 flex flex-wrap items-center justify-end gap-2 border-t border-slate-100 pt-3">
        {canModify && onReschedule && (
          <Button
            variant="secondary"
            size="sm"
            icon={RotateCcw}
            onClick={() => onReschedule(appointment)}
          >
            Reschedule
          </Button>
        )}
        {canModify && onCancel && (
          <Button
            variant="ghost"
            size="sm"
            icon={XCircle}
            className="text-rose-600 hover:bg-rose-50 hover:text-rose-700"
            onClick={() => onCancel(appointment)}
          >
            Cancel
          </Button>
        )}
        {canReview && onReview && (
          <Button
            variant="teal"
            size="sm"
            icon={Star}
            onClick={() => onReview(appointment)}
          >
            Leave Review
          </Button>
        )}
        {appointment.status === 'COMPLETED' && onReceipt && (
          <Button
            variant="secondary"
            size="sm"
            icon={Receipt}
            onClick={() => onReceipt(appointment)}
          >
            View Receipt
          </Button>
        )}
        {onComplaint && appointment.status !== 'CANCELLED' && (
          <Button
            variant="ghost"
            size="sm"
            icon={FileWarning}
            className="text-slate-500 hover:text-brand-coral-dark"
            onClick={() => onComplaint(appointment)}
          >
            Report Issue
          </Button>
        )}
      </div>
    </div>
  );
}
