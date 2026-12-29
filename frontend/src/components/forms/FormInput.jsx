import React, { forwardRef } from 'react';

const FormInput = forwardRef(function FormInput(
  { label, error, hint, required, className = '', ...props },
  ref
) {
  return (
    <div className={className}>
      {label && (
        <label className="mb-1.5 block text-sm font-medium text-slate-700">
          {label} {required && <span className="text-rose-500">*</span>}
        </label>
      )}
      <input
        ref={ref}
        className={`input-field ${error ? 'border-rose-400 focus:border-rose-500 focus:ring-rose-200' : ''}`}
        {...props}
      />
      {hint && !error && <p className="mt-1 text-xs text-slate-500">{hint}</p>}
      {error && <p className="mt-1 text-xs font-medium text-rose-600">{error}</p>}
    </div>
  );
});

export default FormInput;
