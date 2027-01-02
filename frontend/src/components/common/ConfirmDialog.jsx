import React, { useEffect, useState } from 'react';
import Modal from './Modal';
import Button from './Button';

export default function ConfirmDialog({
  isOpen,
  onClose,
  onConfirm,
  title = 'Are you sure?',
  message = 'This action cannot be undone.',
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  variant = 'danger',
  loading = false,
  inputLabel,
  inputPlaceholder,
  inputRequired = false,
  initialInputValue = '',
}) {
  const [inputValue, setInputValue] = useState(initialInputValue || '');

  useEffect(() => {
    if (isOpen) {
      setInputValue(initialInputValue || '');
    }
  }, [isOpen, initialInputValue]);

  const handleConfirm = async () => {
    if (inputRequired && !inputValue.trim()) return;
    await onConfirm(inputLabel ? inputValue.trim() : undefined);
    setInputValue('');
  };

  const handleClose = () => {
    setInputValue('');
    onClose();
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={handleClose}
      title={title}
      size="sm"
      footer={
        <>
          <Button variant="secondary" onClick={handleClose} disabled={loading}>
            {cancelLabel}
          </Button>
          <Button
            variant={variant}
            onClick={handleConfirm}
            loading={loading}
            disabled={inputRequired && !inputValue.trim()}
          >
            {confirmLabel}
          </Button>
        </>
      }
    >
      <p className="text-sm text-slate-600">{message}</p>
      {inputLabel && (
        <div className="mt-4">
          <label className="mb-1.5 block text-xs font-semibold text-slate-700">
            {inputLabel} {inputRequired && <span className="text-rose-500">*</span>}
          </label>
          <textarea
            rows={3}
            value={inputValue}
            onChange={(e) => setInputValue(e.target.value)}
            placeholder={inputPlaceholder}
            className="input-field resize-none"
          />
        </div>
      )}
    </Modal>
  );
}
