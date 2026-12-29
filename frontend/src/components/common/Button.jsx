import React from 'react';
import { Loader2 } from 'lucide-react';

const VARIANTS = {
  primary:
    'bg-brand-violet text-white hover:bg-brand-violet-hover focus:ring-brand-violet/40 border border-transparent shadow-sm',
  indigo:
    'bg-brand-indigo text-white hover:bg-indigo-950 focus:ring-brand-indigo/40 border border-transparent shadow-sm',
  teal:
    'bg-brand-teal text-white hover:bg-brand-teal-dark focus:ring-brand-teal/40 border border-transparent shadow-sm',
  secondary:
    'bg-white text-slate-700 hover:bg-slate-50 hover:text-slate-900 border border-brand-border focus:ring-slate-300 shadow-sm',
  ghost:
    'bg-transparent text-slate-600 hover:bg-slate-100 hover:text-slate-900 border border-transparent focus:ring-slate-300',
  danger:
    'bg-rose-600 text-white hover:bg-rose-700 focus:ring-rose-500/40 border border-transparent shadow-sm',
};

const SIZES = {
  sm: 'px-3 py-1.5 text-xs rounded-md',
  md: 'px-4 py-2.5 text-sm rounded-lg',
  lg: 'px-5 py-3 text-sm rounded-lg',
};

export default function Button({
  children,
  variant = 'primary',
  size = 'md',
  loading = false,
  disabled = false,
  type = 'button',
  className = '',
  icon: Icon,
  ...props
}) {
  return (
    <button
      type={type}
      disabled={disabled || loading}
      className={`inline-flex items-center justify-center gap-2 font-semibold transition focus:outline-none focus:ring-2 focus:ring-offset-1 disabled:cursor-not-allowed disabled:opacity-60 ${VARIANTS[variant] || VARIANTS.primary} ${SIZES[size] || SIZES.md} ${className}`}
      {...props}
    >
      {loading ? (
        <Loader2 className="h-4 w-4 animate-spin" />
      ) : Icon ? (
        <Icon className="h-4 w-4" />
      ) : null}
      {children}
    </button>
  );
}
