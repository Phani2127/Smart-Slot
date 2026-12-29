import React from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';

export default function Pagination({ page, totalPages, totalElements, onPageChange }) {
  if (!totalPages || totalPages <= 1) return null;

  const canPrev = page > 0;
  const canNext = page + 1 < totalPages;

  return (
    <div className="mt-6 flex flex-wrap items-center justify-between gap-4 border-t border-brand-border pt-4">
      <p className="text-sm text-slate-500">
        Page <span className="font-semibold text-slate-800">{page + 1}</span> of{' '}
        <span className="font-semibold text-slate-800">{totalPages}</span>
        {typeof totalElements === 'number' && (
          <span className="ml-1.5 text-slate-400">({totalElements} total)</span>
        )}
      </p>
      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={() => onPageChange(page - 1)}
          disabled={!canPrev}
          className="inline-flex items-center gap-1 rounded-lg border border-brand-border bg-white px-3 py-1.5 text-sm font-medium text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
        >
          <ChevronLeft className="h-4 w-4" />
          Prev
        </button>
        <button
          type="button"
          onClick={() => onPageChange(page + 1)}
          disabled={!canNext}
          className="inline-flex items-center gap-1 rounded-lg border border-brand-border bg-white px-3 py-1.5 text-sm font-medium text-slate-700 shadow-sm transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
        >
          Next
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}
