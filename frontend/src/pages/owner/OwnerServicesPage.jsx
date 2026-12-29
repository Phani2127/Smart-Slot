import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useSelector } from 'react-redux';
import { Briefcase, Clock, Edit3, Plus, Store } from 'lucide-react';
import { Link } from 'react-router-dom';
import { selectSelectedOwnerShop } from '../../features/shops/shopsSlice';
import { ownerApi } from '../../api/ownerApi';
import Button from '../../components/common/Button';
import Badge from '../../components/common/Badge';
import Modal from '../../components/common/Modal';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import FormInput from '../../components/forms/FormInput';
import FormTextarea from '../../components/forms/FormTextarea';
import { useToast } from '../../components/common/ToastContext';
import { formatCurrency } from '../../utils/currency';
import { formatDuration } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function OwnerServicesPage() {
  const activeShop = useSelector(selectSelectedOwnerShop);
  const toast = useToast();

  const [services, setServices] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState(null);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    defaultValues: { name: '', description: '', price: '', durationMinutes: 30 },
  });

  const loadServices = () => {
    if (!activeShop?.id) return;
    setLoading(true);
    setError(null);
    ownerApi
      .listServices(activeShop.id)
      .then((data) => setServices(Array.isArray(data) ? data : data?.content || []))
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load services.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadServices();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeShop?.id]);

  const openCreate = () => {
    setEditing(null);
    setFormError(null);
    reset({ name: '', description: '', price: '', durationMinutes: 30 });
    setModalOpen(true);
  };

  const openEdit = (svc) => {
    setEditing(svc);
    setFormError(null);
    reset({
      name: svc.name,
      description: svc.description || '',
      price: svc.price,
      durationMinutes: svc.durationMinutes,
    });
    setModalOpen(true);
  };

  const onSubmit = async (values) => {
    if (!activeShop?.id) return;
    setSaving(true);
    setFormError(null);
    const payload = {
      name: values.name.trim(),
      description: values.description.trim(),
      price: Number(values.price),
      durationMinutes: Number(values.durationMinutes),
    };
    try {
      if (editing) {
        await ownerApi.updateService(activeShop.id, editing.id, payload);
        toast.success('Service updated.');
      } else {
        await ownerApi.createService(activeShop.id, payload);
        toast.success('Service added.');
      }
      setModalOpen(false);
      loadServices();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Could not save service.'));
    } finally {
      setSaving(false);
    }
  };

  const toggleStatus = async (svc) => {
    try {
      await ownerApi.toggleServiceStatus(activeShop.id, svc.id, !svc.active);
      toast.success(`Service ${svc.active ? 'deactivated' : 'activated'}.`);
      loadServices();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to update status.'));
    }
  };

  if (!activeShop) {
    return (
      <EmptyState
        icon={Store}
        title="No shop selected"
        description="Create a shop first to manage services."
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
          <h1 className="text-2xl font-extrabold text-slate-900">Services</h1>
          <p className="mt-1 text-sm text-slate-500">
            Configure service pricing and duration for <span className="font-semibold">{activeShop.name}</span>.
          </p>
        </div>
        <Button icon={Plus} onClick={openCreate}>
          Add Service
        </Button>
      </div>

      <ErrorBanner message={error} onRetry={loadServices} />

      {loading ? (
        <Spinner label="Loading services..." />
      ) : services.length === 0 ? (
        <EmptyState
          icon={Briefcase}
          title="No services yet"
          description="Add your first bookable service with pricing and duration."
          action={
            <Button icon={Plus} onClick={openCreate}>
              Add Service
            </Button>
          }
        />
      ) : (
        <div className="card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
                <tr>
                  <th className="px-5 py-3.5">Service</th>
                  <th className="px-5 py-3.5">Duration</th>
                  <th className="px-5 py-3.5">Price</th>
                  <th className="px-5 py-3.5">Status</th>
                  <th className="px-5 py-3.5 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 bg-white">
                {services.map((svc) => (
                  <tr key={svc.id} className="hover:bg-slate-50/60">
                    <td className="px-5 py-4">
                      <p className="font-semibold text-slate-900">{svc.name}</p>
                      {svc.description && (
                        <p className="mt-0.5 line-clamp-1 text-xs text-slate-500">
                          {svc.description}
                        </p>
                      )}
                    </td>
                    <td className="px-5 py-4 text-slate-600">
                      <span className="inline-flex items-center gap-1">
                        <Clock className="h-3.5 w-3.5 text-slate-400" />
                        {formatDuration(svc.durationMinutes)}
                      </span>
                    </td>
                    <td className="px-5 py-4 font-bold text-brand-indigo">
                      {formatCurrency(svc.price)}
                    </td>
                    <td className="px-5 py-4">
                      <Badge
                        className={
                          svc.active
                            ? 'border-teal-200 bg-teal-50 text-teal-700'
                            : 'border-slate-200 bg-slate-100 text-slate-500'
                        }
                      >
                        {svc.active ? 'Active' : 'Inactive'}
                      </Badge>
                    </td>
                    <td className="px-5 py-4 text-right">
                      <div className="inline-flex items-center gap-2">
                        <Button
                          variant="secondary"
                          size="sm"
                          onClick={() => toggleStatus(svc)}
                        >
                          {svc.active ? 'Deactivate' : 'Activate'}
                        </Button>
                        <Button
                          variant="ghost"
                          size="sm"
                          icon={Edit3}
                          onClick={() => openEdit(svc)}
                        >
                          Edit
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <Modal
        isOpen={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? 'Edit Service' : 'Add Service'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleSubmit(onSubmit)} loading={saving}>
              {editing ? 'Save Changes' : 'Create Service'}
            </Button>
          </>
        }
      >
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <ErrorBanner message={formError} onDismiss={() => setFormError(null)} />
          <FormInput
            label="Service Name"
            required
            placeholder="e.g. Classic Haircut"
            error={errors.name?.message}
            {...register('name', { required: 'Name is required' })}
          />
          <FormTextarea
            label="Description"
            rows={2}
            placeholder="Brief description shown to customers"
            {...register('description')}
          />
          <div className="grid grid-cols-2 gap-4">
            <FormInput
              label="Price"
              type="number"
              step="0.01"
              required
              error={errors.price?.message}
              {...register('price', {
                required: 'Price is required',
                min: { value: 0, message: 'Must be >= 0' },
              })}
            />
            <FormInput
              label="Duration (minutes)"
              type="number"
              required
              error={errors.durationMinutes?.message}
              {...register('durationMinutes', {
                required: 'Duration is required',
                min: { value: 5, message: 'Min 5 mins' },
                max: { value: 480, message: 'Max 480 mins' },
              })}
            />
          </div>
        </form>
      </Modal>
    </div>
  );
}
