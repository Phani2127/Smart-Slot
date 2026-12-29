import React, { useState } from 'react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import ErrorBanner from '../common/ErrorBanner';
import FormSelect from '../forms/FormSelect';
import FormTextarea from '../forms/FormTextarea';
import { complaintApi } from '../../api/feedbackApi';
import { COMPLAINT_CATEGORIES } from '../../utils/statusStyles';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function ComplaintModal({ isOpen, onClose, shopId, shopName, appointmentId, onSuccess }) {
  const [category, setCategory] = useState('OTHER');
  const [description, setDescription] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);

  const handleSubmit = async () => {
    if (!description.trim()) {
      setError('Please describe the issue before submitting.');
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await complaintApi.create({
        shopId,
        appointmentId: appointmentId || null,
        category,
        description: description.trim(),
      });
      setDescription('');
      setCategory('OTHER');
      onSuccess?.();
      onClose();
    } catch (err) {
      setError(extractErrorMessage(err, 'Failed to submit report.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title="Report an Issue"
      subtitle={shopName ? `Shop: ${shopName}` : 'Our admin team will review this report.'}
      size="sm"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={submitting}>
            Cancel
          </Button>
          <Button variant="danger" onClick={handleSubmit} loading={submitting}>
            Submit Report
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <ErrorBanner message={error} onDismiss={() => setError(null)} />
        <FormSelect
          label="Issue Category"
          required
          value={category}
          onChange={(e) => setCategory(e.target.value)}
        >
          {COMPLAINT_CATEGORIES.map((c) => (
            <option key={c.value} value={c.value}>
              {c.label}
            </option>
          ))}
        </FormSelect>
        <FormTextarea
          label="Details"
          required
          rows={4}
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          placeholder="Please provide specific details to help our team investigate..."
        />
      </div>
    </Modal>
  );
}
