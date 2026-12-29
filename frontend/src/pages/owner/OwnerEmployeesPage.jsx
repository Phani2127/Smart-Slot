import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { Edit3, Link2, Plus, Store, User, Users } from 'lucide-react';
import { selectSelectedOwnerShop } from '../../features/shops/shopsSlice';
import { ownerApi } from '../../api/ownerApi';
import Button from '../../components/common/Button';
import Badge from '../../components/common/Badge';
import Modal from '../../components/common/Modal';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import FormInput from '../../components/forms/FormInput';
import StaffPortalLinkModal from '../../components/shop/StaffPortalLinkModal';
import { useToast } from '../../components/common/ToastContext';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function OwnerEmployeesPage() {
  const activeShop = useSelector(selectSelectedOwnerShop);
  const toast = useToast();

  const [employees, setEmployees] = useState([]);
  const [services, setServices] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState(null);
  const [assignModalEmp, setAssignModalEmp] = useState(null);
  const [portalModalEmp, setPortalModalEmp] = useState(null);
  const [regeneratingPortal, setRegeneratingPortal] = useState(false);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    defaultValues: { fullName: '', title: '', phone: '', email: '', active: true },
  });

  const loadData = () => {
    if (!activeShop?.id) return;
    setLoading(true);
    setError(null);
    Promise.all([
      ownerApi.listEmployees(activeShop.id),
      ownerApi.listServices(activeShop.id).catch(() => []),
    ])
      .then(([empData, svcData]) => {
        setEmployees(Array.isArray(empData) ? empData : empData?.content || []);
        setServices(Array.isArray(svcData) ? svcData : svcData?.content || []);
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load staff.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadData();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeShop?.id]);

  const openCreate = () => {
    setEditing(null);
    setFormError(null);
    reset({ fullName: '', title: '', phone: '', email: '', active: true });
    setModalOpen(true);
  };

  const openEdit = (emp) => {
    setEditing(emp);
    setFormError(null);
    reset({
      fullName: emp.fullName,
      title: emp.title || '',
      phone: emp.phone || '',
      email: emp.email || '',
      active: emp.active !== false,
    });
    setModalOpen(true);
  };

  const onSubmit = async (values) => {
    if (!activeShop?.id) return;
    setSaving(true);
    setFormError(null);
    try {
      if (editing) {
        await ownerApi.updateEmployee(activeShop.id, editing.id, values);
        toast.success('Staff profile updated.');
      } else {
        await ownerApi.createEmployee(activeShop.id, values);
        toast.success('Staff member added.');
      }
      setModalOpen(false);
      loadData();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Failed to save staff member.'));
    } finally {
      setSaving(false);
    }
  };

  const toggleServiceAssignment = async (emp, serviceId, currentlyAssigned) => {
    try {
      if (currentlyAssigned) {
        await ownerApi.unassignServiceFromEmployee(activeShop.id, emp.id, serviceId);
        toast.info('Service unassigned.');
      } else {
        await ownerApi.assignServiceToEmployee(activeShop.id, emp.id, serviceId, true);
        toast.success('Service assigned.');
      }
      const updated = await ownerApi.listEmployees(activeShop.id);
      const list = Array.isArray(updated) ? updated : updated?.content || [];
      setEmployees(list);
      setAssignModalEmp(list.find((e) => e.id === emp.id) || null);
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to update assignment.'));
    }
  };

  const handleRegeneratePortalLink = async (emp) => {
    if (!activeShop?.id || !emp?.id) return;
    setRegeneratingPortal(true);
    try {
      const updated = await ownerApi.regenerateEmployeePortalLink(activeShop.id, emp.id);
      setEmployees((prev) => prev.map((e) => (e.id === emp.id ? updated : e)));
      setPortalModalEmp(updated);
      toast.success('New staff portal link generated. Previous link and sessions revoked.');
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to regenerate staff link.'));
    } finally {
      setRegeneratingPortal(false);
    }
  };

  if (!activeShop) {
    return (
      <EmptyState
        icon={Store}
        title="No shop selected"
        action={
          <Link to="/owner/shops" className="btn-primary">
            Go to My Shops
          </Link>
        }
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">Staff Management</h1>
          <p className="mt-1 text-sm text-slate-500">
            Add team members and assign the services each specialist provides.
          </p>
        </div>
        <Button icon={Plus} onClick={openCreate}>
          Add Staff Member
        </Button>
      </div>

      <ErrorBanner message={error} onRetry={loadData} />

      {loading ? (
        <Spinner label="Loading staff..." />
      ) : employees.length === 0 ? (
        <EmptyState
          icon={Users}
          title="No staff members added"
          description="Add employees so customers can choose who serves them."
          action={
            <Button icon={Plus} onClick={openCreate}>
              Add Staff Member
            </Button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
          {employees.map((emp) => (
            <div key={emp.id} className="card flex flex-col p-5">
              <div className="flex items-start justify-between gap-2">
                <div className="flex items-center gap-3">
                  <div className="flex h-11 w-11 items-center justify-center rounded-full bg-indigo-50 text-brand-indigo">
                    <User className="h-5 w-5" />
                  </div>
                  <div>
                    <h3 className="text-sm font-bold text-slate-900">{emp.fullName}</h3>
                    <p className="text-xs text-slate-500">{emp.title || 'Specialist'}</p>
                  </div>
                </div>
                <Badge
                  className={
                    emp.active
                      ? 'border-teal-200 bg-teal-50 text-teal-700'
                      : 'border-slate-200 bg-slate-100 text-slate-500'
                  }
                >
                  {emp.active ? 'Active' : 'Inactive'}
                </Badge>
              </div>

              {(emp.phone || emp.email) && (
                <div className="mt-3 space-y-0.5 text-xs text-slate-500">
                  {emp.phone && <p>{emp.phone}</p>}
                  {emp.email && <p>{emp.email}</p>}
                </div>
              )}

              <div className="mt-3 flex flex-wrap gap-1.5">
                {emp.services && emp.services.length > 0 ? (
                  emp.services.map((s) => (
                    <span
                      key={s.serviceId}
                      className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-[11px] font-medium text-brand-indigo"
                    >
                      {s.serviceName}
                    </span>
                  ))
                ) : (
                  <span className="text-xs text-slate-400">No services assigned</span>
                )}
              </div>

              <div className="mt-auto flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-4">
                <div className="flex items-center gap-2">
                  <Button
                    variant="secondary"
                    size="sm"
                    onClick={() => setAssignModalEmp(emp)}
                  >
                    Assign Services
                  </Button>
                  <Button
                    variant="secondary"
                    size="sm"
                    icon={Link2}
                    onClick={() => setPortalModalEmp(emp)}
                  >
                    Staff Link
                  </Button>
                </div>
                <Button
                  variant="ghost"
                  size="sm"
                  icon={Edit3}
                  onClick={() => openEdit(emp)}
                >
                  Edit
                </Button>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Add/Edit Employee Modal */}
      <Modal
        isOpen={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? 'Edit Staff Member' : 'Add Staff Member'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleSubmit(onSubmit)} loading={saving}>
              {editing ? 'Save Changes' : 'Add Staff'}
            </Button>
          </>
        }
      >
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <ErrorBanner message={formError} onDismiss={() => setFormError(null)} />
          <FormInput
            label="Full Name"
            required
            error={errors.fullName?.message}
            {...register('fullName', { required: 'Name is required' })}
          />
          <FormInput
            label="Title / Role"
            placeholder="e.g. Senior Stylist"
            {...register('title')}
          />
          <div className="grid grid-cols-2 gap-4">
            <FormInput label="Phone" {...register('phone')} />
            <FormInput label="Email" type="email" {...register('email')} />
          </div>
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" className="rounded border-slate-300 text-brand-violet" {...register('active')} />
            Active &amp; available for bookings
          </label>
        </form>
      </Modal>

      {/* Assign Services Modal */}
      <Modal
        isOpen={Boolean(assignModalEmp)}
        onClose={() => setAssignModalEmp(null)}
        title={`Services for ${assignModalEmp?.fullName || ''}`}
        subtitle="Toggle which services this staff member can perform."
        size="sm"
        footer={
          <Button variant="secondary" onClick={() => setAssignModalEmp(null)}>
            Done
          </Button>
        }
      >
        {services.length === 0 ? (
          <p className="text-sm text-slate-500">Add services first before assigning them to staff.</p>
        ) : (
          <div className="space-y-2">
            {services.map((svc) => {
              const assigned = assignModalEmp?.services?.some((s) => s.serviceId === svc.id);
              return (
                <button
                  key={svc.id}
                  type="button"
                  onClick={() => toggleServiceAssignment(assignModalEmp, svc.id, assigned)}
                  className={`flex w-full items-center justify-between rounded-lg border px-3.5 py-2.5 text-left text-sm transition ${
                    assigned
                      ? 'border-brand-teal bg-teal-50 text-teal-900'
                      : 'border-brand-border bg-white text-slate-700 hover:bg-slate-50'
                  }`}
                >
                  <span className="font-medium">{svc.name}</span>
                  <span className="text-xs font-semibold">
                    {assigned ? 'Assigned ✓' : '+ Assign'}
                  </span>
                </button>
              );
            })}
          </div>
        )}
      </Modal>

      {/* Staff Portal Link Modal */}
      <StaffPortalLinkModal
        isOpen={Boolean(portalModalEmp)}
        onClose={() => setPortalModalEmp(null)}
        employee={portalModalEmp}
        shopName={activeShop.name}
        onRegenerate={handleRegeneratePortalLink}
        regenerating={regeneratingPortal}
      />
    </div>
  );
}
