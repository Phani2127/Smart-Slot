import React, { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Check, Eye, Search, Store, X } from 'lucide-react';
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
import { getApprovalStatus } from '../../utils/statusStyles';
import { extractErrorMessage } from '../../utils/errorUtils';

const TABS = ['ALL', 'PENDING', 'APPROVED', 'REJECTED'];

export default function AdminShopsPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const toast = useToast();

  const [statusTab, setStatusTab] = useState(searchParams.get('status') || 'ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const debouncedSearch = useDebounce(searchQuery, 300);
  const [shops, setShops] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const [rejectTarget, setRejectTarget] = useState(null);
  const [actionLoading, setActionLoading] = useState(false);

  const loadShops = () => {
    setLoading(true);
    setError(null);
    adminApi
      .listShops({
        status: statusTab === 'ALL' ? undefined : statusTab,
        q: debouncedSearch.trim() || undefined,
        page,
        size: 12,
      })
      .then((data) => {
        if (Array.isArray(data)) {
          setShops(data);
          setTotalPages(1);
          setTotalElements(data.length);
        } else {
          setShops(data?.content || []);
          setTotalPages(data?.totalPages ?? 0);
          setTotalElements(data?.totalElements ?? 0);
        }
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load shops.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadShops();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [statusTab, debouncedSearch, page]);

  const handleApprove = async (shop) => {
    try {
      await adminApi.approveShop(shop.id);
      toast.success(`Approved ${shop.name}.`);
      loadShops();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not approve shop.'));
    }
  };

  const handleReject = async (reason) => {
    if (!rejectTarget) return;
    setActionLoading(true);
    try {
      await adminApi.rejectShop(rejectTarget.id, reason);
      toast.info(`Rejected ${rejectTarget.name}.`);
      setRejectTarget(null);
      loadShops();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not reject shop.'));
    } finally {
      setActionLoading(false);
    }
  };

  const handleToggleActive = async (shop) => {
    try {
      await adminApi.updateShopStatus(shop.id, !shop.active);
      toast.success(`${shop.name} is now ${shop.active ? 'deactivated' : 'active'}.`);
      loadShops();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to update shop status.'));
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-extrabold text-slate-900">Shops Approval &amp; Management</h1>
        <p className="mt-1 text-sm text-slate-500">
          Review pending vendor submissions and manage active marketplace listings.
        </p>
      </div>

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between border-b border-brand-border">
        <div className="flex gap-1 overflow-x-auto">
          {TABS.map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => {
                setStatusTab(t);
                setPage(0);
                if (t === 'ALL') setSearchParams({});
                else setSearchParams({ status: t });
              }}
              className={`whitespace-nowrap border-b-2 px-4 py-2.5 text-sm font-semibold transition ${
                statusTab === t
                  ? 'border-brand-violet text-brand-violet'
                  : 'border-transparent text-slate-500 hover:text-slate-800'
              }`}
            >
              {t === 'ALL' ? 'All Shops' : t.charAt(0) + t.slice(1).toLowerCase()}
            </button>
          ))}
        </div>

        <div className="relative w-full pb-2 sm:w-80 sm:pb-1.5">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 -mt-0.5 text-slate-400" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => {
              setSearchQuery(e.target.value);
              setPage(0);
            }}
            placeholder="Search shop, owner, category, city..."
            aria-label="Search shops"
            className="input-field py-2 pl-9 pr-8 text-sm"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => {
                setSearchQuery('');
                setPage(0);
              }}
              aria-label="Clear search"
              className="absolute right-2.5 top-1/2 -translate-y-1/2 -mt-0.5 rounded p-0.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>
      </div>

      <ErrorBanner message={error} onRetry={loadShops} />

      {loading ? (
        <Spinner label="Loading shops..." />
      ) : shops.length === 0 ? (
        <EmptyState
          icon={Store}
          title={debouncedSearch.trim() ? 'No matching shops found' : 'No shops in this queue'}
          description={
            debouncedSearch.trim()
              ? `No shops matched "${debouncedSearch.trim()}".`
              : undefined
          }
          action={
            debouncedSearch.trim() ? (
              <Button
                variant="secondary"
                onClick={() => {
                  setSearchQuery('');
                  setPage(0);
                }}
              >
                Clear Search
              </Button>
            ) : null
          }
        />
      ) : (
        <>
          <div className="card overflow-hidden">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="px-5 py-3.5">Shop</th>
                    <th className="px-5 py-3.5">Owner</th>
                    <th className="px-5 py-3.5">Location</th>
                    <th className="px-5 py-3.5">Approval</th>
                    <th className="px-5 py-3.5">Active</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {shops.map((shop) => {
                    const appr = getApprovalStatus(shop.approvalStatus);
                    return (
                      <tr key={shop.id} className="hover:bg-slate-50/60">
                        <td className="px-5 py-3.5">
                          <Link
                            to={`/admin/shops/${shop.id}`}
                            className="font-bold text-slate-900 hover:text-brand-violet hover:underline"
                          >
                            {shop.name}
                          </Link>
                          <p className="text-xs text-slate-500">{shop.categoryName}</p>
                        </td>
                        <td className="px-5 py-3.5 text-slate-600">{shop.ownerName || '—'}</td>
                        <td className="px-5 py-3.5 text-slate-600">
                          {[shop.area, shop.city].filter(Boolean).join(', ')}
                        </td>
                        <td className="px-5 py-3.5">
                          <Badge className={appr.className}>{appr.label}</Badge>
                        </td>
                        <td className="px-5 py-3.5">
                          <Badge
                            className={
                              shop.active
                                ? 'border-teal-200 bg-teal-50 text-teal-700'
                                : 'border-slate-200 bg-slate-100 text-slate-500'
                            }
                          >
                            {shop.active ? 'Active' : 'Inactive'}
                          </Badge>
                        </td>
                        <td className="px-5 py-3.5 text-right">
                          <div className="inline-flex flex-wrap justify-end gap-1.5">
                            <Link
                              to={`/admin/shops/${shop.id}`}
                              className="inline-flex items-center gap-1 rounded-lg border border-brand-border bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 transition hover:border-indigo-300 hover:bg-indigo-50 hover:text-brand-violet"
                            >
                              <Eye className="h-3.5 w-3.5" /> View
                            </Link>
                            {shop.approvalStatus === 'PENDING' && (
                              <>
                                <Button
                                  size="sm"
                                  variant="teal"
                                  icon={Check}
                                  onClick={() => handleApprove(shop)}
                                >
                                  Approve
                                </Button>
                                <Button
                                  size="sm"
                                  variant="danger"
                                  icon={X}
                                  onClick={() => setRejectTarget(shop)}
                                >
                                  Reject
                                </Button>
                              </>
                            )}
                            {shop.approvalStatus === 'REJECTED' && (
                              <Button
                                size="sm"
                                variant="teal"
                                icon={Check}
                                onClick={() => handleApprove(shop)}
                              >
                                Approve
                              </Button>
                            )}
                            <Button
                              size="sm"
                              variant="secondary"
                              onClick={() => handleToggleActive(shop)}
                            >
                              {shop.active ? 'Deactivate' : 'Activate'}
                            </Button>
                          </div>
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
        isOpen={Boolean(rejectTarget)}
        onClose={() => setRejectTarget(null)}
        onConfirm={handleReject}
        title={`Reject "${rejectTarget?.name || ''}"`}
        message="Provide a clear reason so the shop owner knows what to update before resubmitting."
        confirmLabel="Reject Shop"
        loading={actionLoading}
        inputLabel="Rejection Reason"
        inputPlaceholder="e.g. Incomplete address or missing business phone..."
        inputRequired
      />
    </div>
  );
}
