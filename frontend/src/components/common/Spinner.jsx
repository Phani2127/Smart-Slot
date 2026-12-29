import React from 'react';
import { Loader2 } from 'lucide-react';

export default function Spinner({ fullPage = false, label = 'Loading...' }) {
  if (fullPage) {
    return (
      <div className="flex min-h-[60vh] flex-col items-center justify-center gap-3">
        <Loader2 className="h-8 w-8 animate-spin text-brand-violet" />
        <p className="text-sm font-medium text-slate-500">{label}</p>
      </div>
    );
  }
  return (
    <div className="flex items-center justify-center gap-2 py-8 text-slate-500">
      <Loader2 className="h-5 w-5 animate-spin text-brand-violet" />
      <span className="text-sm">{label}</span>
    </div>
  );
}
