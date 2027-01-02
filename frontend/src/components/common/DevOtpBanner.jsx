import React, { useState } from 'react';
import { Check, Copy, FlaskConical } from 'lucide-react';

/**
 * Displays a dev/testing OTP preview banner ONLY when the backend explicitly
 * returns `devOtp` (which is strictly suppressed in production profiles).
 */
export default function DevOtpBanner({ otp, label = 'Verification OTP', onUse }) {
  const [copied, setCopied] = useState(false);

  if (!otp) return null;

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(otp);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // ignore clipboard errors on non-HTTPS origins
    }
  };

  return (
    <div className="rounded-xl border border-amber-300 bg-amber-50 p-3.5 text-amber-950 dark:border-amber-500/40 dark:bg-amber-950/35 dark:text-amber-100">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wide text-amber-800 dark:text-amber-300">
            <FlaskConical className="h-3.5 w-3.5 shrink-0" />
            Dev / Testing Mode · {label}
          </div>
          <p className="mt-1 font-mono text-2xl font-extrabold tracking-[0.28em] text-amber-950 dark:text-amber-50">
            {otp}
          </p>
          <p className="mt-1 text-[11px] text-amber-800/90 dark:text-amber-200/80">
            Shown only in dev, Cloudflare tunnel, and test environments — automatically hidden in
            production.
          </p>
        </div>
        <div className="flex shrink-0 flex-col gap-1.5">
          <button
            type="button"
            onClick={handleCopy}
            className="inline-flex items-center justify-center gap-1 rounded-lg border border-amber-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-amber-900 transition hover:bg-amber-100 dark:border-amber-500/40 dark:bg-amber-900/40 dark:text-amber-100 dark:hover:bg-amber-900/70"
          >
            {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
            {copied ? 'Copied' : 'Copy'}
          </button>
          {onUse && (
            <button
              type="button"
              onClick={() => onUse(otp)}
              className="inline-flex items-center justify-center rounded-lg bg-amber-600 px-2.5 py-1.5 text-xs font-semibold text-white transition hover:bg-amber-700"
            >
              Auto-fill
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
