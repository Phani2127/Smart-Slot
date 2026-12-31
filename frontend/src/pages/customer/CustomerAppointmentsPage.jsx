import React, { useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { Calendar } from 'lucide-react';
import { fetchCustomerAppointments } from '../../features/appointments/appointmentsSlice';
import { appointmentApi } from '../../api/appointmentApi';
import { receiptApi } from '../../api/receiptApi';
import AppointmentCard from '../../components/appointment/AppointmentCard';
import RescheduleModal from '../../components/appointment/RescheduleModal';
import ReviewModal from '../../components/appointment/ReviewModal';
import ComplaintModal from '../../components/appointment/ComplaintModal';
import ReceiptViewModal from '../../components/receipt/ReceiptViewModal';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import ErrorBanner from '../../components/common/ErrorBanner';
import EmptyState from '../../components/common/EmptyState';
import Pagination from '../../components/common/Pagination';
import Spinner from '../../components/common/Spinner';
import { useToast } from '../../components/common/ToastContext';
import { extractErrorMessage } from '../../utils/errorUtils';

const TABS = [
  { key: 'ALL', label: 'All' },
  { key: 'CONFIRMED', label: 'Upcoming' },
  { key: 'COMPLETED', label: 'Completed' },
  { key: 'CANCELLED', label: 'Cancelled' },
];

export default function CustomerAppointmentsPage() {
  const dispatch = useDispatch();
  const toast = useToast();
  const { items, page, totalPages, totalElements, loading, error } = useSelector(
    (state) => state.appointments
  );

  const [statusFilter, setStatusFilter] = useState('ALL');
  const [currentPage, setCurrentPage] = useState(0);

  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelLoading, setCancelLoading] = useState(false);
  const [rescheduleTarget, setRescheduleTarget] = useState(null);
  const [reviewTarget, setReviewTarget] = useState(null);
  const [complaintTarget, setComplaintTarget] = useState(null);
  const [viewReceipt, setViewReceipt] = useState(null);

  const handleOpenReceipt = async (appt) => {
    try {
      const r = await receiptApi.getCustomerReceiptByAppointment(appt.id);
      if (!r || r.paymentStatus === 'PENDING_BILL') {
        toast.info('Your digital receipt is being prepared by the shop.');
        return;
      }
      setViewReceipt(r);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not load receipt.'));
    }
  };

  const reload = () => {
    dispatch(
      fetchCustomerAppointments({
        status: statusFilter === 'ALL' ? undefined : statusFilter,
        page: currentPage,
        size: 10,
      })
    );
  };

  useEffect(() => {
    reload();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [statusFilter, currentPage]);

  const handleCancelConfirm = async (reason) => {
    if (!cancelTarget) return;
    setCancelLoading(true);
    try {
      await appointmentApi.cancel(cancelTarget.id, reason);
      toast.success('Appointment cancelled.');
      setCancelTarget(null);
      reload();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to cancel appointment.'));
    } finally {
      setCancelLoading(false);
    }
  };

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 lg:px-8">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">My Appointments</h1>
          <p className="mt-1 text-sm text-slate-500">
            Track upcoming bookings, reschedule slots, or leave reviews.
          </p>
        </div>
        <Link to="/" className="btn-primary">
          Book New Appointment
        </Link>
      </div>

      <div className="mb-6 flex gap-1 overflow-x-auto border-b border-brand-border">
        {TABS.map((tab) => (
          <button
            key={tab.key}
            type="button"
            onClick={() => {
              setStatusFilter(tab.key);
              setCurrentPage(0);
            }}
            className={`whitespace-nowrap border-b-2 px-4 py-2.5 text-sm font-semibold transition ${
              statusFilter === tab.key
                ? 'border-brand-violet text-brand-violet'
                : 'border-transparent text-slate-500 hover:text-slate-800'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      <ErrorBanner message={error} onRetry={reload} className="mb-5" />

      {loading ? (
        <Spinner label="Loading your appointments..." />
      ) : items.length === 0 ? (
        <EmptyState
          icon={Calendar}
          title="No appointments found"
          description="When you book a slot at any SmartSlot vendor, it will appear here."
          action={
            <Link to="/" className="btn-primary">
              Explore Shops
            </Link>
          }
        />
      ) : (
        <>
          <div className="space-y-4">
            {items.map((appt) => (
              <AppointmentCard
                key={appt.id}
                appointment={appt}
                onCancel={(a) => setCancelTarget(a)}
                onReschedule={(a) => setRescheduleTarget(a)}
                onReview={(a) => setReviewTarget(a)}
                onReceipt={handleOpenReceipt}
                onComplaint={(a) => setComplaintTarget(a)}
              />
            ))}
          </div>
          <Pagination
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setCurrentPage}
          />
        </>
      )}

      <ConfirmDialog
        isOpen={Boolean(cancelTarget)}
        onClose={() => setCancelTarget(null)}
        onConfirm={handleCancelConfirm}
        title="Cancel Appointment"
        message={`Are you sure you want to cancel your booking for ${cancelTarget?.serviceName || 'this service'} at ${cancelTarget?.shopName || 'this shop'}?`}
        confirmLabel="Yes, Cancel Booking"
        loading={cancelLoading}
        inputLabel="Cancellation reason (optional)"
        inputPlaceholder="Let the shop know why you are cancelling..."
      />

      <RescheduleModal
        isOpen={Boolean(rescheduleTarget)}
        onClose={() => setRescheduleTarget(null)}
        appointment={rescheduleTarget}
        onSuccess={() => {
          toast.success('Appointment rescheduled!');
          reload();
        }}
      />

      <ReviewModal
        isOpen={Boolean(reviewTarget)}
        onClose={() => setReviewTarget(null)}
        appointment={reviewTarget}
        onSuccess={() => {
          toast.success('Thank you for your review!');
          reload();
        }}
      />

      <ComplaintModal
        isOpen={Boolean(complaintTarget)}
        onClose={() => setComplaintTarget(null)}
        shopId={complaintTarget?.shopId}
        shopName={complaintTarget?.shopName}
        appointmentId={complaintTarget?.id}
        onSuccess={() => toast.success('Report submitted to our team.')}
      />

      <ReceiptViewModal
        isOpen={Boolean(viewReceipt)}
        onClose={() => setViewReceipt(null)}
        receipt={viewReceipt}
        onDownloadPdf={(r) => receiptApi.downloadCustomerPdf(r.id, r.receiptNumber)}
      />
    </div>
  );
}
