import React, { forwardRef } from 'react';

const FormSelect = forwardRef(function FormSelect(
  { label, error, required, children, className = '', ...props },
  ref
) {
  return (
    <div className={className}>
      {label && (
        <label className="mb-1.5 block text-sm font-medium text-slate-700">
          {label} {required && <span className="text-rose-500">*</span>}
        </label>
      )}
      <select
        ref={ref}
        className={`input-field ${error ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-200' : ''}`}
        {...props}
      >
        {children}
      </select>
      {error && <p className="mt-1 text-xs font-medium text-rose-600">{error}</p>}
    </div>
  );
});

export default FormSelect;
