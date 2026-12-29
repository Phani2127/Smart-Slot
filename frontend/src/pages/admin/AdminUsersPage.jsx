import React, { useEffect, useState } from 'react';
import { Ban, CheckCircle2, Search, Users } from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import { useDebounce } from '../../hooks/useDebounce';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Pagination from '../../components/common/Pagination';
import Spinner from '../../components/common/Spinner';
import { useToast } from '../../components/common/ToastContext';
import { getRoleStyle } from '../../utils/statusStyles';
import { formatDate } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function AdminUsersPage() {
  const toast = useToast();
  const [users, setUsers] = useState([]);
  const [q, setQ] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [blockTarget, setBlockTarget] = useState(null);
  const [actionLoading, setActionLoading] = useState(false);

  const debouncedQ = useDebounce(q, 350);

  const loadUsers = () => {
    setLoading(true);
    setError(null);
    adminApi
      .listUsers({
        q: debouncedQ.trim() || undefined,
        role: roleFilter || undefined,
        page,
        size: 15,
      })
      .then((data) => {
        if (Array.isArray(data)) {
          setUsers(data);
          setTotalPages(1);
          setTotalElements(data.length);
        } else {
          setUsers(data?.content || []);
          setTotalPages(data?.totalPages ?? 0);
          setTotalElements(data?.totalElements ?? 0);
        }
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load users.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadUsers();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [debouncedQ, roleFilter, page]);

  const handleBlockConfirm = async (reason) => {
    if (!blockTarget) return;
    setActionLoading(true);
    try {
      await adminApi.blockUser(blockTarget.id, reason);
      toast.info(`Blocked ${blockTarget.fullName}.`);
      setBlockTarget(null);
      loadUsers();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to block user.'));
    } finally {
      setActionLoading(false);
    }
  };

  const handleUnblock = async (user) => {
    try {
      await adminApi.unblockUser(user.id);
      toast.success(`Unblocked ${user.fullName}.`);
      loadUsers();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to unblock user.'));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-extrabold text-slate-900">User Management</h1>
        <p className="mt-1 text-sm text-slate-500">
          Search platform accounts and block or unblock users when needed.
        </p>
      </div>

      <div className="card flex flex-wrap items-center gap-3 p-4">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={q}
            onChange={(e) => {
              setQ(e.target.value);
              setPage(0);
            }}
            placeholder="Search by name or email..."
            className="input-field py-2 pl-9"
          />
        </div>
        <select
          value={roleFilter}
          onChange={(e) => {
            setRoleFilter(e.target.value);
            setPage(0);
          }}
          className="input-field w-full py-2 sm:w-44"
        >
          <option value="">All Roles</option>
          <option value="CUSTOMER">Customers</option>
          <option value="SHOP_OWNER">Shop Owners</option>
          <option value="ADMIN">Admins</option>
        </select>
      </div>

      <ErrorBanner message={error} onRetry={loadUsers} />

      {loading ? (
        <Spinner label="Loading users..." />
      ) : users.length === 0 ? (
        <EmptyState icon={Users} title="No users found" />
      ) : (
        <>
          <div className="card overflow-hidden">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">User</th>
                    <th className="px-5 py-3.5">Phone</th>
                    <th className="px-5 py-3.5">Role</th>
                    <th className="px-5 py-3.5">Status</th>
                    <th className="px-5 py-3.5">Joined</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {users.map((u) => {
                    const roleStyle = getRoleStyle(u.role);
                    return (
                      <tr key={u.id} className="hover:bg-slate-50/60">
                        <td className="px-5 py-3.5">
                          <p className="font-semibold text-slate-900">{u.fullName}</p>
                          <p className="text-xs text-slate-500">{u.email}</p>
                        </td>
                        <td className="px-5 py-3.5 text-slate-600">{u.phone || '—'}</td>
                        <td className="px-5 py-3.5">
                          <Badge className={roleStyle.className}>{roleStyle.label}</Badge>
                        </td>
                        <td className="px-5 py-3.5">
                          <Badge
                            className={
                              u.blocked
                                ? 'border-rose-200 bg-rose-50 text-rose-700'
                                : 'border-teal-200 bg-teal-50 text-teal-700'
                            }
                          >
                            {u.blocked ? 'Blocked' : 'Active'}
                          </Badge>
                        </td>
                        <td className="px-5 py-3.5 text-xs text-slate-500">
                          {formatDate(u.createdAt)}
                        </td>
                        <td className="px-5 py-3.5 text-right">
                          {u.role === 'ADMIN' ? (
                            <span className="text-xs text-slate-400">Protected</span>
                          ) : u.blocked ? (
                            <Button
                              size="sm"
                              variant="teal"
                              icon={CheckCircle2}
                              onClick={() => handleUnblock(u)}
                            >
                              Unblock
                            </Button>
                          ) : (
                            <Button
                              size="sm"
                              variant="danger"
                              icon={Ban}
                              onClick={() => setBlockTarget(u)}
                            >
                              Block
                            </Button>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
          <Pagination
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setPage}
          />
        </>
      )}

      <ConfirmDialog
        isOpen={Boolean(blockTarget)}
        onClose={() => setBlockTarget(null)}
        onConfirm={handleBlockConfirm}
        title={`Block ${blockTarget?.fullName || 'user'}?`}
        message="Blocked users immediately lose access and cannot log in or create bookings."
        confirmLabel="Block User"
        loading={actionLoading}
        inputLabel="Reason (optional)"
        inputPlaceholder="Policy violation, spam, fraud..."
      />
    </div>
  );
}
