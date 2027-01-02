import React, { useEffect, useRef, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Copy, Download, ExternalLink, Printer } from 'lucide-react';
import Modal from '../common/Modal';
import Button from '../common/Button';
import { useToast } from '../common/ToastContext';

const QR_BASE_URL_KEY = 'smartslot_qr_public_base_url';

function normalizeBaseUrl(raw) {
  return String(raw || '').trim().replace(/\/+$/, '');
}

function getDefaultBaseUrl() {
  try {
    const saved = localStorage.getItem(QR_BASE_URL_KEY);
    if (saved && saved.trim()) return normalizeBaseUrl(saved);
  } catch {
    // ignore
  }
  const envUrl = normalizeBaseUrl(import.meta.env.VITE_PUBLIC_APP_URL);
  if (envUrl) return envUrl;
  return normalizeBaseUrl(window.location.origin);
}

export default function ShopQrModal({ isOpen, onClose, shop }) {
  const toast = useToast();
  const qrWrapperRef = useRef(null);
  const [baseUrl, setBaseUrl] = useState(getDefaultBaseUrl);

  useEffect(() => {
    if (isOpen) {
      setBaseUrl(getDefaultBaseUrl());
    }
  }, [isOpen]);

  if (!shop) return null;

  const isApproved = shop.approvalStatus === 'APPROVED';
  const normalizedBase = normalizeBaseUrl(baseUrl) || normalizeBaseUrl(window.location.origin);
  const isLocalhost = /^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/i.test(normalizedBase);
  const checkInUrl = isApproved && shop.checkInToken
    ? `${normalizedBase}/check-in/${shop.checkInToken}`
    : '';

  const handleBaseUrlChange = (value) => {
    setBaseUrl(value);
    const cleaned = normalizeBaseUrl(value);
    try {
      if (cleaned) localStorage.setItem(QR_BASE_URL_KEY, cleaned);
      else localStorage.removeItem(QR_BASE_URL_KEY);
    } catch {
      // ignore
    }
  };

  const handleCopy = async () => {
    if (!checkInUrl) return;
    try {
      await navigator.clipboard.writeText(checkInUrl);
      toast.success('Check-in link copied!');
    } catch {
      toast.error('Could not copy link. Please copy it manually.');
    }
  };

  const handleDownloadPng = () => {
    const svg = qrWrapperRef.current?.querySelector('svg');
    if (!svg) return;

    const svgData = new XMLSerializer().serializeToString(svg);
    const canvas = document.createElement('canvas');
    const size = 768;
    canvas.width = size;
    canvas.height = size + 140;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const img = new Image();
    img.onload = () => {
      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.drawImage(img, 64, 40, size - 128, size - 128);
      ctx.fillStyle = '#1E1B4B';
      ctx.font = 'bold 34px Inter, system-ui, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(shop.name, size / 2, size + 24);
      ctx.fillStyle = '#475569';
      ctx.font = '500 22px Inter, system-ui, sans-serif';
      ctx.fillText('Scan with your phone camera to check in', size / 2, size + 68);
      ctx.fillStyle = '#6366F1';
      ctx.font = 'bold 20px Inter, system-ui, sans-serif';
      ctx.fillText('SmartSlot', size / 2, size + 108);

      const link = document.createElement('a');
      link.download = `${shop.name.toLowerCase().replace(/[^a-z0-9]+/g, '-')}-checkin-qr.png`;
      link.href = canvas.toDataURL('image/png');
      link.click();
    };
    img.src = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svgData)}`;
  };

  const handlePrint = () => {
    const svg = qrWrapperRef.current?.querySelector('svg');
    if (!svg) return;
    const printWin = window.open('', '_blank', 'width=640,height=760');
    if (!printWin) {
      toast.info('Please allow pop-ups to print the QR standee.');
      return;
    }
    // Build popup DOM safely using textContent & importNode (never interpolate untrusted text into HTML)
    const doc = printWin.document;
    doc.open();
    doc.write('<!doctype html><html><head></head><body></body></html>');
    doc.close();

    doc.title = `${shop.name} — Check-In QR`;
    const style = doc.createElement('style');
    style.textContent = `
      body { font-family: Inter, system-ui, sans-serif; display: flex; align-items: center; justify-content: center; min-height: 100vh; margin: 0; background: #fff; color: #0f172a; }
      .card { border: 2px solid #e2e8f0; border-radius: 24px; padding: 48px 40px; text-align: center; max-width: 420px; }
      .brand { color: #4f46e5; font-size: 14px; font-weight: 800; letter-spacing: 0.08em; text-transform: uppercase; margin-bottom: 12px; }
      h1 { font-size: 26px; margin: 0 0 6px; color: #1e1b4b; }
      p { font-size: 14px; color: #475569; margin: 0 0 24px; }
      .qr { display: inline-block; padding: 16px; border: 1px solid #e2e8f0; border-radius: 16px; background: #fff; }
      .note { margin-top: 20px; font-size: 13px; color: #64748b; }
    `;
    doc.head.appendChild(style);

    const card = doc.createElement('div');
    card.className = 'card';

    const brand = doc.createElement('div');
    brand.className = 'brand';
    brand.textContent = 'SmartSlot Self Check-In';

    const heading = doc.createElement('h1');
    heading.textContent = shop.name || '';

    const location = doc.createElement('p');
    location.textContent = [shop.area, shop.city].filter(Boolean).join(', ');

    const qrBox = doc.createElement('div');
    qrBox.className = 'qr';
    qrBox.appendChild(doc.importNode(svg, true));

    const note = doc.createElement('div');
    note.className = 'note';
    note.textContent = 'Point your phone camera at this QR code to confirm your arrival.';

    card.append(brand, heading, location, qrBox, note);
    doc.body.appendChild(card);

    printWin.focus();
    printWin.print();
  };

  return (
    <Modal
      isOpen={isOpen}
      onClose={onClose}
      title="Permanent Check-In QR Code"
      size="md"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
          <Button variant="secondary" icon={Printer} onClick={handlePrint} disabled={!checkInUrl}>
            Print
          </Button>
          <Button icon={Download} onClick={handleDownloadPng} disabled={!checkInUrl}>
            Download PNG
          </Button>
        </>
      }
    >
      {!isApproved ? (
        <p className="py-6 text-center text-sm text-slate-500">
          Your check-in QR code will be generated and available once an admin approves{' '}
          <strong>{shop.name}</strong>.
        </p>
      ) : !checkInUrl ? (
        <p className="py-6 text-center text-sm text-slate-500">
          QR code is not ready yet. Please refresh your shops list after restarting the backend.
        </p>
      ) : (
        <div className="flex flex-col items-center text-center">
          <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm" ref={qrWrapperRef}>
            <QRCodeSVG
              value={checkInUrl}
              size={220}
              level="M"
              includeMargin
              fgColor="#1E1B4B"
              bgColor="#FFFFFF"
            />
          </div>

          <h3 className="mt-4 text-lg font-bold text-slate-900">{shop.name}</h3>
          <p className="mt-1 max-w-sm text-xs leading-relaxed text-slate-500">
            This QR code is <strong>permanent</strong> for your shop. Print it once and place it at
            your reception desk — customers can scan it to check in to today&apos;s appointment.
          </p>

          <div className="mt-4 w-full text-left">
            <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wide text-slate-500">
              Public App URL (for phone scanning)
            </label>
            <input
              type="url"
              value={baseUrl}
              onChange={(e) => handleBaseUrlChange(e.target.value)}
              placeholder="https://your-tunnel.trycloudflare.com"
              className="input-field py-2 text-xs"
            />
            {isLocalhost && (
              <p className="mt-1 text-[11px] font-medium text-amber-600 dark:text-amber-400">
                Phones can&apos;t open localhost. Paste your Cloudflare tunnel URL above so your
                phone can reach this page.
              </p>
            )}
          </div>

          <div className="mt-3 flex w-full items-center gap-2 rounded-xl border border-brand-border bg-slate-50 p-2">
            <input
              type="text"
              readOnly
              value={checkInUrl}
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
              href={checkInUrl}
              target="_blank"
              rel="noopener noreferrer"
              title="Preview check-in page"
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
