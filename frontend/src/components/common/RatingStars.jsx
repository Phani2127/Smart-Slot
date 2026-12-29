import React from 'react';
import { Star } from 'lucide-react';

export default function RatingStars({ rating = 0, count, size = 'sm', interactive = false, onChange }) {
  const numericRating = Number(rating) || 0;
  const iconSize = size === 'lg' ? 'h-6 w-6' : size === 'md' ? 'h-4 w-4' : 'h-3.5 w-3.5';

  return (
    <div className="inline-flex items-center gap-1">
      <div className="flex items-center gap-0.5">
        {[1, 2, 3, 4, 5].map((star) => {
          const filled = star <= Math.round(numericRating);
          return interactive ? (
            <button
              key={star}
              type="button"
              onClick={() => onChange?.(star)}
              className="transition hover:scale-110 focus:outline-none"
              aria-label={`Rate ${star} stars`}
            >
              <Star
                className={`${iconSize} ${
                  filled ? 'fill-amber-400 text-amber-400' : 'fill-slate-100 text-slate-300'
                }`}
              />
            </button>
          ) : (
            <Star
              key={star}
              className={`${iconSize} ${
                filled ? 'fill-amber-400 text-amber-400' : 'fill-slate-100 text-slate-300'
              }`}
            />
          );
        })}
      </div>
      {!interactive && (
        <span className="ml-0.5 text-xs font-semibold text-slate-700">
          {numericRating > 0 ? numericRating.toFixed(1) : 'New'}
        </span>
      )}
      {typeof count === 'number' && !interactive && (
        <span className="text-xs text-slate-400">({count})</span>
      )}
    </div>
  );
}
