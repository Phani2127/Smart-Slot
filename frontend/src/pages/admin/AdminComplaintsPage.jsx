import React, { useEffect, useState } from 'react';
import { AlertTriangle } from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import Modal from '../../components/common/Modal';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Pagination from '../../components/common/Pagination';
import Spinner from '../../components/common/Spinner';
import FormSelect from '../../components/forms/FormSelect';
import FormTextarea from '../../components/forms/FormTextarea';
import { useToast } from '../../components/common/ToastContext';
import { getComplaintStatus } from '../../utils/statusStyles';
import { formatDate } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function AdminComplaintsPage() {
  const toast = useToast();
  const [items, setItems] = useState([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const [selected, setSelected] = useState(null);
  const [nextStatus, setNextStatus] = useState('UNDER_REVIEW');
  const [adminNotes, setAdminNotes] = useState('');
  const [saving, setSaving] = useState(false);

  const load = () => {
    setLoading(true);
    setError(null);
    adminApi
      .listComplaints({
        status: statusFilter || undefined,
        page,
        size: 12,
      })
      .then((data) => {
        if (Array.isArray(data)) {
          setItems(data);
          setTotalPages(1);
          setTotalElements(data.length);
        } else {
          setItems(data?.content || []);
          setTotalPages(data?.totalPages ?? 0);
          setTotalElements(data?.totalElements ?? 0);
        }
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load complaints.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [statusFilter, page]);

  const openModal = (item) => {
    setSelected(item);
    setNextStatus(item.status || 'UNDER_REVIEW');
    setAdminNotes(item.adminNotes || '');
  };

  const handleSave = async () => {
    if (!selected) return;
    setSaving(true);
    try {
      await adminApi.updateComplaint(selected.id, {
        status: nextStatus,
        adminNotes: adminNotes.trim(),
      });
      toast.success('Complaint updated.');
      setSelected(null);
      load();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not update complaint.'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">Complaints &amp; Reports</h1>
          <p className="mt-1 text-sm text-slate-500">
            Investigate customer reports and record resolution notes.
          </p>
        </div>
        <select
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value);
            setPage(0);
          }}
          className="input-field w-44 py-2 text-sm"
        >
          <option value="">All Statuses</option>
          <option value="OPEN">Open</option>
          <option value="UNDER_REVIEW">Under Review</option>
          <option value="RESOLVED">Resolved</option>
          <option value="DISMISSED">Dismissed</option>
        </select>
      </div>

      <ErrorBanner message={error} onRetry={load} />

      {loading ? (
        <Spinner label="Loading complaints..." />
      ) : items.length === 0 ? (
        <EmptyState icon={AlertTriangle} title="No complaints found" />
      ) : (
        <>
          <div className="space-y-3">
            {items.map((c) => {
              const st = getComplaintStatus(c.status);
              return (
                <div key={c.id} className="card p-5">
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="text-sm font-bold text-slate-900">
                          {c.shopName || 'Reported Shop'}
                        </h3>
                        <Badge className={st.className}>{st.label}</Badge>
                        <span className="rounded bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                          {c.category?.replace(/_/g, ' ')}
                        </span>
                      </div>
                      <p className="mt-1 text-xs text-slate-400">
                        Reported by {c.reporterName || 'Customer'} on {formatDate(c.createdAt)}
                      </p>
                    </div>
                    <Button variant="secondary" size="sm" onClick={() => openModal(c)}>
                      Review / Update
                    </Button>
                  </div>
                  <p className="mt-3 text-sm text-slate-700">{c.description}</p>
                  {c.adminNotes && (
                    <p className="mt-2 rounded-lg bg-indigo-50/50 px-3 py-2 text-xs text-slate-600">
                      <span className="font-semibold text-brand-indigo">Admin Notes:</span>{' '}
                      {c.adminNotes}
                    </p>
                  )}
                </div>
              );
            })}
          </div>
          <Pagination
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setPage}
          />
        </>
      )}

      <Modal
        isOpen={Boolean(selected)}
        onClose={() => setSelected(null)}
        title="Update Complaint"
        subtitle={selected ? `Shop: ${selected.shopName || '—'}` : ''}
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={() => setSelected(null)}>
              Cancel
            </Button>
            <Button onClick={handleSave} loading={saving}>
              Save Update
            </Button>
          </>
        }
      >
        <div className="space-y-4">
          <FormSelect
            label="Status"
            value={nextStatus}
            onChange={(e) => setNextStatus(e.target.value)}
          >
            <option value="OPEN">Open</option>
            <option value="UNDER_REVIEW">Under Review</option>
            <option value="RESOLVED">Resolved</option>
            <option value="DISMISSED">Dismissed</option>
          </FormSelect>
          <FormTextarea
            label="Admin Notes"
            rows={4}
            value={adminNotes}
            onChange={(e) => setAdminNotes(e.target.value)}
            placeholder="Record actions taken or resolution details..."
          />
        </div>
      </Modal>
    </div>
  );
}
