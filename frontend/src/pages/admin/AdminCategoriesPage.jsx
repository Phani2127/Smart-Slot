import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Edit3, Plus, Tags } from 'lucide-react';
import { categoryApi } from '../../api/categoryApi';
import { adminApi } from '../../api/adminApi';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import Modal from '../../components/common/Modal';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import Spinner from '../../components/common/Spinner';
import FormInput from '../../components/forms/FormInput';
import FormTextarea from '../../components/forms/FormTextarea';
import { useToast } from '../../components/common/ToastContext';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function AdminCategoriesPage() {
  const toast = useToast();
  const [categories, setCategories] = useState([]);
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
  } = useForm({ defaultValues: { name: '', slug: '', description: '', iconUrl: '', active: true } });

  const load = () => {
    setLoading(true);
    setError(null);
    categoryApi
      .list()
      .then((data) => setCategories(Array.isArray(data) ? data : data?.content || []))
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load categories.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    load();
  }, []);

  const openCreate = () => {
    setEditing(null);
    setFormError(null);
    reset({ name: '', slug: '', description: '', iconUrl: '', active: true });
    setModalOpen(true);
  };

  const openEdit = (cat) => {
    setEditing(cat);
    setFormError(null);
    reset({
      name: cat.name,
      slug: cat.slug || '',
      description: cat.description || '',
      iconUrl: cat.iconUrl || '',
      active: cat.active !== false,
    });
    setModalOpen(true);
  };

  const onSubmit = async (values) => {
    setSaving(true);
    setFormError(null);
    try {
      if (editing) {
        await adminApi.updateCategory(editing.id, values);
        toast.success('Category updated.');
      } else {
        await adminApi.createCategory(values);
        toast.success('Category created.');
      }
      setModalOpen(false);
      load();
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Failed to save category.'));
    } finally {
      setSaving(false);
    }
  };

  const toggleActive = async (cat) => {
    try {
      await adminApi.patchCategory(cat.id, { active: !cat.active });
      toast.success(`Category ${cat.active ? 'hidden' : 'activated'}.`);
      load();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not update category status.'));
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">Categories</h1>
          <p className="mt-1 text-sm text-slate-500">
            Organize marketplace service verticals (Salons, Clinics, Spas, etc.).
          </p>
        </div>
        <Button icon={Plus} onClick={openCreate}>
          Add Category
        </Button>
      </div>

      <ErrorBanner message={error} onRetry={load} />

      {loading ? (
        <Spinner label="Loading categories..." />
      ) : categories.length === 0 ? (
        <EmptyState
          icon={Tags}
          title="No categories yet"
          action={
            <Button icon={Plus} onClick={openCreate}>
              Add Category
            </Button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {categories.map((cat) => (
            <div key={cat.id} className="card flex flex-col p-5">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h3 className="text-base font-bold text-slate-900">{cat.name}</h3>
                  <p className="font-mono text-xs text-slate-400">/{cat.slug}</p>
                </div>
                <Badge
                  className={
                    cat.active
                      ? 'border-teal-200 bg-teal-50 text-teal-700'
                      : 'border-slate-200 bg-slate-100 text-slate-500'
                  }
                >
                  {cat.active ? 'Active' : 'Hidden'}
                </Badge>
              </div>
              {cat.description && (
                <p className="mt-2 line-clamp-2 text-xs text-slate-600">{cat.description}</p>
              )}
              <div className="mt-auto flex items-center justify-end gap-2 border-t border-slate-100 pt-4">
                <Button variant="secondary" size="sm" onClick={() => toggleActive(cat)}>
                  {cat.active ? 'Hide' : 'Activate'}
                </Button>
                <Button variant="ghost" size="sm" icon={Edit3} onClick={() => openEdit(cat)}>
                  Edit
                </Button>
              </div>
            </div>
          ))}
        </div>
      )}

      <Modal
        isOpen={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? 'Edit Category' : 'Add Category'}
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleSubmit(onSubmit)} loading={saving}>
              {editing ? 'Save Changes' : 'Create Category'}
            </Button>
          </>
        }
      >
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <ErrorBanner message={formError} onDismiss={() => setFormError(null)} />
          <FormInput
            label="Category Name"
            required
            error={errors.name?.message}
            {...register('name', { required: 'Name is required' })}
          />
          <FormInput
            label="Slug"
            placeholder="e.g. hair-salon"
            {...register('slug')}
          />
          <FormTextarea label="Description" rows={2} {...register('description')} />
          <FormInput label="Icon URL (optional)" {...register('iconUrl')} />
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input
              type="checkbox"
              className="rounded border-slate-300 text-brand-violet"
              {...register('active')}
            />
            Visible in public discovery
          </label>
        </form>
      </Modal>
    </div>
  );
}
