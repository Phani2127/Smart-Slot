import React from 'react';
import { Link } from 'react-router-dom';
import { HelpCircle } from 'lucide-react';

export default function HelpButton({ to = '/help' }) {
  return (
    <Link
      to={to}
      className="flex h-9 w-9 items-center justify-center rounded-lg border border-transparent text-slate-600 transition hover:border-brand-border hover:bg-slate-50 hover:text-brand-indigo"
      title="Help Guide"
      aria-label="Help Guide"
    >
      <HelpCircle className="h-5 w-5" />
    </Link>
  );
}
