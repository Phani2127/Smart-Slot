import React, { useEffect, useRef, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { Bell, CheckCheck } from 'lucide-react';
import {
  addRealtimeNotification,
  fetchNotifications,
  fetchUnreadCount,
  markAllNotificationsRead,
  markNotificationRead,
} from '../../features/notifications/notificationsSlice';
import { useToast } from '../common/ToastContext';
import { formatRelativeTime } from '../../utils/dateTime';

const API_BASE_URL = (import.meta.env.VITE_API_URL || '').replace(/\/+$/, '');

// Single shared SSE connection per browser tab (avoids duplicate streams when
// desktop and mobile NotificationBell components are both mounted in the DOM).
let sharedSource = null;
let sharedSubscribers = 0;
let sharedRetryTimer = null;
let sharedFallbackTimer = null;
let sharedConnected = false;
let lastToastedNotificationId = null;
const notificationListeners = new Set();

function stopFallbackPolling() {
  if (sharedFallbackTimer) {
    clearInterval(sharedFallbackTimer);
    sharedFallbackTimer = null;
  }
}

function startFallbackPolling(dispatch) {
  if (sharedFallbackTimer) return;
  sharedFallbackTimer = setInterval(() => {
    if (sharedSubscribers > 0 && !sharedConnected) {
      dispatch(fetchUnreadCount());
    }
  }, 15000);
}

function openSharedStream(dispatch) {
  if (sharedSource || sharedSubscribers === 0) return;

  const source = new EventSource(`${API_BASE_URL}/api/notifications/stream`, {
    withCredentials: true,
  });
  sharedSource = source;

  source.addEventListener('connected', () => {
    sharedConnected = true;
    stopFallbackPolling();
    // Sync badge count after (re)connect in case any event arrived during a gap
    dispatch(fetchUnreadCount());
  });

  source.addEventListener('notification', (event) => {
    try {
      const payload = JSON.parse(event.data);
      dispatch(addRealtimeNotification(payload));
      if (payload?.title && payload?.id && payload.id !== lastToastedNotificationId) {
        lastToastedNotificationId = payload.id;
        const firstListener = notificationListeners.values().next().value;
        if (firstListener) firstListener(payload);
      }
    } catch {
      // ignore malformed payload
    }
  });

  source.onerror = () => {
    sharedConnected = false;
    source.close();
    if (sharedSource === source) {
      sharedSource = null;
    }
    if (sharedSubscribers === 0) return;

    startFallbackPolling(dispatch);
    if (sharedRetryTimer) clearTimeout(sharedRetryTimer);
    // Refresh session cookie via axios interceptor before reconnecting
    sharedRetryTimer = setTimeout(() => {
      dispatch(fetchUnreadCount()).finally(() => {
        if (sharedSubscribers > 0) openSharedStream(dispatch);
      });
    }, 5000);
  };
}

function closeSharedStreamIfUnused() {
  if (sharedSubscribers > 0) return;
  sharedConnected = false;
  stopFallbackPolling();
  if (sharedRetryTimer) {
    clearTimeout(sharedRetryTimer);
    sharedRetryTimer = null;
  }
  if (sharedSource) {
    sharedSource.close();
    sharedSource = null;
  }
}

export default function NotificationBell({ viewAllPath = '/notifications' }) {
  const dispatch = useDispatch();
  const toast = useToast();
  const toastRef = useRef(toast);
  toastRef.current = toast;
  const { isAuthenticated } = useSelector((state) => state.auth);
  const { items, unreadCount } = useSelector((state) => state.notifications);
  const [open, setOpen] = useState(false);
  const containerRef = useRef(null);

  useEffect(() => {
    if (!isAuthenticated) return undefined;

    sharedSubscribers += 1;

    const handleToast = (payload) => {
      toastRef.current.info(payload.title);
    };
    notificationListeners.add(handleToast);

    if (sharedSubscribers === 1) {
      dispatch(fetchUnreadCount());
      openSharedStream(dispatch);
    }

    const handleVisibility = () => {
      if (
        document.visibilityState === 'visible' &&
        notificationListeners.values().next().value === handleToast
      ) {
        dispatch(fetchUnreadCount());
        if (!sharedSource) openSharedStream(dispatch);
      }
    };
    document.addEventListener('visibilitychange', handleVisibility);

    return () => {
      document.removeEventListener('visibilitychange', handleVisibility);
      notificationListeners.delete(handleToast);
      sharedSubscribers = Math.max(0, sharedSubscribers - 1);
      closeSharedStreamIfUnused();
    };
  }, [dispatch, isAuthenticated]);

  useEffect(() => {
    if (open && isAuthenticated) {
      dispatch(fetchNotifications({ page: 0, size: 8 }));
    }
  }, [open, dispatch, isAuthenticated]);

  useEffect(() => {
    const handleOutside = (e) => {
      if (containerRef.current && !containerRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, []);

  if (!isAuthenticated) return null;

  return (
    <div className="relative" ref={containerRef}>
      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        className="relative flex h-9 w-9 items-center justify-center rounded-lg border border-transparent text-slate-600 transition hover:border-brand-border hover:bg-slate-50 hover:text-brand-indigo"
        aria-label="Notifications"
      >
        <Bell className="h-5 w-5" />
        {unreadCount > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-brand-coral px-1 text-[10px] font-bold text-white shadow-sm">
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div className="fixed left-3 right-3 top-16 z-40 w-auto overflow-hidden rounded-xl border border-brand-border bg-white shadow-xl sm:absolute sm:left-auto sm:right-0 sm:top-full sm:mt-2 sm:w-96">
          <div className="flex items-center justify-between border-b border-brand-border px-4 py-3">
            <h3 className="text-sm font-bold text-slate-900">Notifications</h3>
            {unreadCount > 0 && (
              <button
                type="button"
                onClick={() => dispatch(markAllNotificationsRead())}
                className="inline-flex items-center gap-1 text-xs font-semibold text-brand-violet hover:text-brand-indigo"
              >
                <CheckCheck className="h-3.5 w-3.5" />
                Mark all read
              </button>
            )}
          </div>
          <div className="max-h-80 divide-y divide-slate-100 overflow-y-auto">
            {items.length === 0 ? (
              <div className="px-4 py-8 text-center text-sm text-slate-500">
                You&apos;re all caught up!
              </div>
            ) : (
              items.slice(0, 8).map((n) => (
                <button
                  key={n.id}
                  type="button"
                  onClick={() => {
                    if (!n.read) dispatch(markNotificationRead(n.id));
                  }}
                  className={`flex w-full items-start gap-3 px-4 py-3 text-left transition hover:bg-slate-50 ${
                    n.read ? 'bg-white' : 'bg-indigo-50/40'
                  }`}
                >
                  <span
                    className={`mt-1.5 h-2 w-2 shrink-0 rounded-full ${
                      n.read ? 'bg-transparent' : 'bg-brand-coral'
                    }`}
                  />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-semibold text-slate-900">{n.title}</p>
                    <p className="mt-0.5 line-clamp-2 text-xs text-slate-600">{n.message}</p>
                    <p className="mt-1 text-[11px] text-slate-400">
                      {formatRelativeTime(n.createdAt)}
                    </p>
                  </div>
                </button>
              ))
            )}
          </div>
          <div className="border-t border-brand-border bg-slate-50 px-4 py-2.5 text-center">
            <Link
              to={viewAllPath}
              onClick={() => setOpen(false)}
              className="text-xs font-semibold text-brand-violet hover:text-brand-indigo"
            >
              View all notifications
            </Link>
          </div>
        </div>
      )}
    </div>
  );
}
