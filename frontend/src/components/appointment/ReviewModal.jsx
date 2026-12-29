import React, { useState } from 'react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import RatingStars from '../common/RatingStars';
import ErrorBanner from '../common/ErrorBanner';
import FormTextarea from '../forms/FormTextarea';
import { reviewApi } from '../../api/feedbackApi';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function ReviewModal({ isOpen, onClose, appointment, onSuccess }) {
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);

  const handleSubmit = async () => {
    if (!appointment) return;
    setSubmitting(true);
    setError(null);
    try {
      await reviewApi.create({
        appointmentId: appointment.id,
        rating,
        comment: comment.trim(),
      });
      setComment('');
      setRating(5);
      onSuccess?.();
      onClose();
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to submit review.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title="Rate Your Experience"
      subtitle={appointment ? `${appointment.serviceName} at ${appointment.shopName}` : ''}
      size="sm"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={submitting}>
            Cancel
          </Button>
          <Button onClick={handleSubmit} loading={submitting}>
            Submit Review
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <ErrorBanner message={error} onDismiss={() => setError(null)} />
        <div>
          <label className="mb-2 block text-sm font-medium text-slate-700">Your Rating</label>
          <div className="flex items-center gap-3 rounded-lg bg-slate-50 p-3">
            <RatingStars rating={rating} size="lg" interactive onChange={setRating} />
            <span className="text-sm font-bold text-slate-700">{rating} / 5</span>
          </div>
        </div>
        <FormTextarea
          label="Comment (optional)"
          rows={4}
          value={comment}
          onChange={(e) => setComment(e.target.value)}
          placeholder="Share what you liked or what could be better..."
        />
      </div>
    </Modal>
  );
}
