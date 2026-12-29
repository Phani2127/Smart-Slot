import React, { useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Copy, ExternalLink, RefreshCw } from 'lucide-react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import { useToast } from '../common/ToastContext';

const PUBLIC_BASE_KEY = 'smartslot_qr_public_base_url';

function normalizeBaseUrl(raw) {
  return String(raw || '').trim().replace(/\/+$/, '');
}

function getDefaultBaseUrl() {
  try {
    const saved = localStorage.getItem(PUBLIC_BASE_KEY);
    if (saved && saved.trim()) return normalizeBaseUrl(saved);
  } catch {
    // ignore
  }
  const envUrl = normalizeBaseUrl(import.meta.env.VITE_PUBLIC_APP_URL);
  if (envUrl) return envUrl;
  return normalizeBaseUrl(window.location.origin);
}

export default function StaffPortalLinkModal({
  isOpen,
  onClose,
  employee,
  shopName,
  onRegenerate,
  regenerating,
}) {
  const toast = useToast();
  const [baseUrl, setBaseUrl] = useState(getDefaultBaseUrl);

  useEffect(() => {
    if (isOpen) setBaseUrl(getDefaultBaseUrl());
  }, [isOpen]);

  if (!employee) return null;

  const normalizedBase = normalizeBaseUrl(baseUrl) || normalizeBaseUrl(window.location.origin);
  const portalUrl = employee.portalToken
    ? `${normalizedBase}/staff/${employee.portalToken}`
    : '';
  const isLocalhost = /^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/i.test(normalizedBase);

  const handleBaseChange = (val) => {
    setBaseUrl(val);
    const cleaned = normalizeBaseUrl(val);
    try {
      if (cleaned) localStorage.setItem(PUBLIC_BASE_KEY, cleaned);
      else localStorage.removeItem(PUBLIC_BASE_KEY);
    } catch {
      // ignore
    }
  };

  const handleCopy = async () => {
    if (!portalUrl) return;
    try {
      await navigator.clipboard.writeText(portalUrl);
      toast.success('Staff portal link copied!');
    } catch {
      toast.error('Could not copy link. Please copy it manually.');
    }
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title={`Staff Portal — ${employee.fullName}`}
      size="md"
      footer={
        <>
          <Button
            variant="secondary"
            icon={RefreshCw}
            loading={regenerating}
            onClick={() => onRegenerate?.(employee)}
          >
            Regenerate Link
          </Button>
          <Button onClick={onClose}>Done</Button>
        </>
      }
    >
      {!portalUrl ? (
        <p className="py-6 text-center text-sm text-slate-500">
          Portal link is not available yet. Refresh the staff list after restarting the backend.
        </p>
      ) : (
        <div className="space-y-4">
          <div className="flex flex-col items-center rounded-2xl border border-slate-200 bg-white p-4 text-center">
            <QRCodeSVG
              value={portalUrl}
              size={180}
              level="M"
              includeMargin
              fgColor="#1E1B4B"
              bgColor="#FFFFFF"
            />
            <p className="mt-2 text-xs font-semibold text-slate-700">
              {employee.fullName} · {shopName}
            </p>
          </div>

          <p className="text-xs leading-relaxed text-slate-600">
            Share this link with <strong>{employee.fullName}</strong>. No password is needed — when
            they open it, a <strong>6-digit OTP</strong> is sent to{' '}
            {employee.email ? (
              <>
                both <strong>{employee.email}</strong> and your <strong>shop owner email</strong>.
              </>
            ) : (
              <>
                your <strong>shop owner email</strong> so you can share the code directly with them.
              </>
            )}{' '}
            They will only see appointments assigned to <strong>{employee.fullName}</strong>.
          </p>

          <div>
            <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-slate-500">
              Public App URL (for phone access)
            </label>
            <input
              type="url"
              value={baseUrl}
              onChange={(e) => handleBaseChange(e.target.value)}
              placeholder="https://your-tunnel.trycloudflare.com"
              className="input-field py-2 text-xs"
            />
            {isLocalhost && (
              <p className="mt-1 text-[11px] font-medium text-amber-600 dark:text-amber-400">
                Phones can&apos;t open localhost. Paste your Cloudflare tunnel URL above.
              </p>
            )}
          </div>

          <div className="flex items-center gap-2 rounded-xl border border-brand-border bg-slate-50 p-2">
            <input
              type="text"
              readOnly
              value={portalUrl}
              className="min-w-0 flex-1 bg-transparent px-2 text-xs text-slate-600 focus:outline-none"
            />
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex shrink-0 items-center gap-1 rounded-lg bg-white px-2.5 py-1.5 text-xs font-semibold text-brand-violet shadow-sm transition hover:bg-indigo-50"
            >
              <Copy className="h-3.5 w-3.5" /> Copy
            </button>
            <a
              href={portalUrl}
              target="_blank"
              rel="noopener noreferrer"
              title="Open staff portal preview"
              className="inline-flex shrink-0 items-center justify-center rounded-lg bg-white p-1.5 text-slate-600 shadow-sm transition hover:bg-indigo-50 hover:text-brand-violet"
            >
              <ExternalLink className="h-3.5 w-3.5" />
            </a>
          </div>
        </div>
      )}
    </Modal>
  );
}
