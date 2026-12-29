import React, { useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Bell, Check, CheckCheck } from 'lucide-react';
import {
  fetchNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '../../features/notifications/notificationsSlice';
import Button from '../../components/common/Button';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Pagination from '../../components/common/Pagination';
import Spinner from '../../components/common/Spinner';
import { formatDateTime } from '../../utils/dateTime';

export default function NotificationsPage() {
  const dispatch = useDispatch();
  const { items, unreadCount, page, totalPages, totalElements, loading, error } = useSelector(
    (state) => state.notifications
  );
  const [currentPage, setCurrentPage] = useState(0);

  useEffect(() => {
    dispatch(fetchNotifications({ page: currentPage, size: 20 }));
  }, [dispatch, currentPage]);

  return (
    <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6 lg:px-8">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">Notifications</h1>
          <p className="mt-1 text-sm text-slate-500">
            {unreadCount > 0 ? `${unreadCount} unread updates` : 'All caught up'}
          </p>
        </div>
        {unreadCount > 0 && (
          <Button
            variant="secondary"
            size="sm"
            icon={CheckCheck}
            onClick={() => dispatch(markAllNotificationsRead())}
          >
            Mark all read
          </Button>
        )}
      </div>

      <ErrorBanner
        message={error}
        onRetry={() => dispatch(fetchNotifications({ page: currentPage, size: 20 }))}
        className="mb-5"
      />

      {loading ? (
        <Spinner label="Loading notifications..." />
      ) : items.length === 0 ? (
        <EmptyState
          icon={Bell}
          title="No notifications yet"
          description="Updates about bookings, approvals, and reviews will appear here."
        />
      ) : (
        <>
          <div className="card divide-y divide-slate-100 overflow-hidden">
            {items.map((n) => (
              <div
                key={n.id}
                className={`flex items-start justify-between gap-4 p-4 sm:p-5 ${
                  n.read ? 'bg-white' : 'bg-indigo-50/40'
                }`}
              >
                <div className="flex min-w-0 items-start gap-3">
                  <span
                    className={`mt-1.5 h-2.5 w-2.5 shrink-0 rounded-full ${
                      n.read ? 'bg-slate-200' : 'bg-brand-coral'
                    }`}
                  />
                  <div>
                    <p className="text-sm font-bold text-slate-900">{n.title}</p>
                    <p className="mt-1 text-sm text-slate-600">{n.message}</p>
                    <p className="mt-1.5 text-xs text-slate-400">
                      {formatDateTime(n.createdAt)}
                    </p>
                  </div>
                </div>
                {!n.read && (
                  <button
                    type="button"
                    onClick={() => dispatch(markNotificationRead(n.id))}
                    className="inline-flex shrink-0 items-center gap-1 rounded-lg border border-brand-border bg-white px-2.5 py-1 text-xs font-semibold text-slate-600 hover:bg-slate-50 hover:text-brand-violet"
                  >
                    <Check className="h-3.5 w-3.5" /> Read
                  </button>
                )}
              </div>
            ))}
          </div>
          <Pagination
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setCurrentPage}
          />
        </>
      )}
    </div>
  );
}
