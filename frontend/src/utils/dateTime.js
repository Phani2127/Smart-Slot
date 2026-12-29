const DAY_NAMES = ['', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
const DAY_SHORT = ['', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

export function getDayName(isoDay) {
  return DAY_NAMES[isoDay] || `Day ${isoDay}`;
}

export function getDayShort(isoDay) {
  return DAY_SHORT[isoDay] || `D${isoDay}`;
}

export function formatDate(value, options = {}) {
  if (!value) return '—';
  const date = typeof value === 'string' || typeof value === 'number' ? new Date(value) : value;
  if (Number.isNaN(date.getTime())) return String(value);
  return new Intl.DateTimeFormat('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    ...options,
  }).format(date);
}

export function formatTime(value, timezone) {
  if (!value) return '—';
  // Handle HH:mm:ss or HH:mm local time strings
  if (typeof value === 'string' && /^\d{2}:\d{2}(:\d{2})?$/.test(value)) {
    const [h, m] = value.split(':').map(Number);
    const d = new Date();
    d.setHours(h, m, 0, 0);
    return new Intl.DateTimeFormat('en-US', {
      hour: 'numeric',
      minute: '2-digit',
      hour12: true,
    }).format(d);
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  const opts = { hour: 'numeric', minute: '2-digit', hour12: true };
  if (timezone) {
    try {
      opts.timeZone = timezone;
    } catch {
      // fall back to browser tz
    }
  }
  return new Intl.DateTimeFormat('en-US', opts).format(date);
}

export function formatDateTime(value, timezone) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  const opts = {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
  };
  if (timezone) {
    try {
      opts.timeZone = timezone;
    } catch {
      // ignore invalid tz
    }
  }
  return new Intl.DateTimeFormat('en-IN', opts).format(date);
}

export function formatRelativeTime(value) {
  if (!value) return '';
  const date = new Date(value);
  const diffSec = Math.floor((Date.now() - date.getTime()) / 1000);
  if (diffSec < 60) return 'Just now';
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHr = Math.floor(diffMin / 60);
  if (diffHr < 24) return `${diffHr}h ago`;
  const diffDays = Math.floor(diffHr / 24);
  if (diffDays < 7) return `${diffDays}d ago`;
  return formatDate(date);
}

export function toInputDate(date = new Date()) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function toShortTime(timeStr) {
  if (!timeStr) return '';
  return String(timeStr).slice(0, 5);
}

export function formatDuration(minutes) {
  if (!minutes && minutes !== 0) return '—';
  if (minutes < 60) return `${minutes} min`;
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m ? `${h}h ${m}m` : `${h}h`;
}

export function isFutureDate(value) {
  if (!value) return false;
  return new Date(value).getTime() > Date.now();
}
