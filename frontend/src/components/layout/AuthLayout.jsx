import React from 'react';
import { Link } from 'react-router-dom';
import { CalendarCheck2, MapPin, ShieldCheck } from 'lucide-react';
import ThemeToggle from './ThemeToggle';
import { useTheme } from '../common/ThemeContext';

export default function AuthLayout({ title, subtitle, children, footer }) {
  const { isDark } = useTheme();
  return (
    <div className="flex min-h-screen bg-brand-canvas">
      {/* Left branding panel */}
      <div className="relative hidden w-5/12 flex-col justify-between overflow-hidden bg-brand-indigo p-10 text-white lg:flex">
        <div className="pointer-events-none absolute -right-24 -top-24 h-80 w-80 rounded-full bg-brand-violet/30 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-24 -left-16 h-72 w-72 rounded-full bg-brand-teal/20 blur-3xl" />

        <Link to="/" className="relative z-10 inline-flex items-center gap-3">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-white p-1 shadow-lg">
            <img src="/brand/smartslot-icon.svg" alt="SmartSlot" className="h-9 w-9" />
          </div>
          <span className="text-2xl font-extrabold tracking-tight">
            Smart<span className="text-indigo-200">Slot</span>
          </span>
        </Link>

        <div className="relative z-10 max-w-md space-y-6">
          <h1 className="text-3xl font-extrabold leading-tight tracking-tight">
            Book trusted local services in seconds.
          </h1>
          <p className="text-base text-indigo-100/90">
            Real-time slot availability, instant confirmations, and effortless schedule management
            for customers and shop owners alike.
          </p>
          <div className="space-y-4 pt-2">
            <div className="flex items-start gap-3">
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-white/10">
                <MapPin className="h-4 w-4 text-brand-teal" />
              </div>
              <div>
                <p className="text-sm font-semibold">Nearby discovery</p>
                <p className="text-xs text-indigo-200">Find top-rated shops around your location or pincode.</p>
              </div>
            </div>
            <div className="flex items-start gap-3">
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-white/10">
                <CalendarCheck2 className="h-4 w-4 text-brand-coral" />
              </div>
              <div>
                <p className="text-sm font-semibold">Zero double-bookings</p>
                <p className="text-xs text-indigo-200">Live availability synced straight with staff calendars.</p>
              </div>
            </div>
            <div className="flex items-start gap-3">
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-white/10">
                <ShieldCheck className="h-4 w-4 text-indigo-200" />
              </div>
              <div>
                <p className="text-sm font-semibold">Verified businesses</p>
                <p className="text-xs text-indigo-200">Every listed vendor is reviewed and approved by admins.</p>
              </div>
            </div>
          </div>
        </div>

        <p className="relative z-10 text-xs text-indigo-300">
          © {new Date().getFullYear()} SmartSlot Platform · Built by Phaneendra Guduru
        </p>
      </div>

      {/* Right form panel */}
      <div className="relative flex flex-1 flex-col items-center justify-center px-4 py-10 sm:px-8">
        <div className="absolute right-4 top-4">
          <ThemeToggle />
        </div>
        <div className="mb-6 lg:hidden">
          <Link to="/">
            <img
              src={isDark ? '/brand/smartslot-logo-horizontal-dark.svg' : '/brand/smartslot-logo-horizontal.svg'}
              alt="SmartSlot"
              className="h-10 w-auto"
            />
          </Link>
        </div>
        <div className="w-full max-w-md">
          <div className="card p-6 sm:p-8">
            <div className="mb-6">
              <h2 className="text-2xl font-bold tracking-tight text-slate-900">{title}</h2>
              {subtitle && <p className="mt-1.5 text-sm text-slate-500">{subtitle}</p>}
            </div>
            {children}
          </div>
          {footer && <div className="mt-5 text-center text-sm text-slate-600">{footer}</div>}
        </div>
      </div>
    </div>
  );
}
