import React, { Suspense, lazy, useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useDispatch, useSelector } from 'react-redux';
import {
  Edit3,
  ImagePlus,
  LocateFixed,
  MapPin,
  Plus,
  QrCode,
  Store,
  Trash2,
} from 'lucide-react';
import {
  fetchCategories,
  fetchOwnerShops,
  setSelectedOwnerShopId,
} from '../../features/shops/shopsSlice';
import { ownerApi } from '../../api/ownerApi';
import { resolveAssetUrl } from '../../api/axiosInstance';
import Button from '../../components/common/Button';
import Badge from '../../components/common/Badge';
import Modal from '../../components/common/Modal';
import EmptyState from '../../components/common/EmptyState';
import ErrorBanner from '../../components/common/ErrorBanner';
import FormInput from '../../components/forms/FormInput';
import FormSelect from '../../components/forms/FormSelect';
import FormTextarea from '../../components/forms/FormTextarea';
import { useToast } from '../../components/common/ToastContext';
import { getApprovalStatus } from '../../utils/statusStyles';
import { extractErrorMessage } from '../../utils/errorUtils';
import Spinner from '../../components/common/Spinner';
import ShopQrModal from '../../components/shop/ShopQrModal';

const LocationPickerMap = lazy(() => import('../../components/forms/LocationPickerMap'));

const DEFAULT_VALUES = {
  categoryId: '',
  name: '',
  description: '',
  phone: '',
  addressLine: '',
  area: '',
  city: '',
  state: '',
  postalCode: '',
  country: 'India',
  latitude: '',
  longitude: '',
  timezone: Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Kolkata',
  slotIntervalMinutes: 15,
  minBookingLeadMinutes: 30,
  maxAdvanceBookingDays: 30,
  cancellationCutoffMinutes: 60,
  active: true,
};

export default function OwnerShopsPage() {
  const dispatch = useDispatch();
  const toast = useToast();
  const { ownerShops, ownerShopsLoading, categories, ownerShopsError } = useSelector(
    (state) => state.shops
  );

  const [modalOpen, setModalOpen] = useState(false);
  const [editingShop, setEditingShop] = useState(null);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState(null);
  const [uploadingId, setUploadingId] = useState(null);
  const [qrShop, setQrShop] = useState(null);

  const {
    register,
    handleSubmit,
    reset,
    setValue,
    watch,
    formState: { errors },
  } = useForm({ defaultValues: DEFAULT_VALUES });

  const watchedLat = watch('latitude');
  const watchedLng = watch('longitude');

  useEffect(() => {
    dispatch(fetchCategories());
    dispatch(fetchOwnerShops());
  }, [dispatch]);

  const openCreate = () => {
    setEditingShop(null);
    setFormError(null);
    reset({
      ...DEFAULT_VALUES,
      categoryId: categories[0]?.id || '',
    });
    setModalOpen(true);
  };

  const openEdit = (shop) => {
    setEditingShop(shop);
    setFormError(null);
    reset({
      categoryId: shop.categoryId || '',
      name: shop.name || '',
      description: shop.description || '',
      phone: shop.phone || '',
      addressLine: shop.addressLine || '',
      area: shop.area || '',
      city: shop.city || '',
      state: shop.state || '',
      postalCode: shop.postalCode || '',
      country: shop.country || 'India',
      latitude: shop.latitude ?? '',
      longitude: shop.longitude ?? '',
      timezone: shop.timezone || 'Asia/Kolkata',
      slotIntervalMinutes: shop.slotIntervalMinutes ?? 15,
      minBookingLeadMinutes: shop.minBookingLeadMinutes ?? 30,
      maxAdvanceBookingDays: shop.maxAdvanceBookingDays ?? 30,
      cancellationCutoffMinutes: shop.cancellationCutoffMinutes ?? 60,
      active: shop.active !== false,
    });
    setModalOpen(true);
  };

  const fillCurrentCoords = () => {
    if (!navigator.geolocation) {
      toast.error('Geolocation is not supported in this browser.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setValue('latitude', pos.coords.latitude.toFixed(6));
        setValue('longitude', pos.coords.longitude.toFixed(6));
        toast.info('Coordinates populated from your current location.');
      },
      () => toast.error('Could not access location. Please enter coordinates manually.')
    );
  };

  const onSubmit = async (values) => {
    setSaving(true);
    setFormError(null);
    const payload = {
      ...values,
      latitude: Number(values.latitude),
      longitude: Number(values.longitude),
      slotIntervalMinutes: Number(values.slotIntervalMinutes),
      minBookingLeadMinutes: Number(values.minBookingLeadMinutes),
      maxAdvanceBookingDays: Number(values.maxAdvanceBookingDays),
      cancellationCutoffMinutes: Number(values.cancellationCutoffMinutes),
    };
    try {
      if (editingShop) {
        await ownerApi.updateShop(editingShop.id, payload);
        toast.success('Shop updated successfully.');
      } else {
        const created = await ownerApi.createShop(payload);
        if (created?.id) dispatch(setSelectedOwnerShopId(created.id));
        toast.success('Shop created! Submitted for admin approval.');
      }
      setModalOpen(false);
      dispatch(fetchOwnerShops());
    } catch (err) {
      setFormError(extractErrorMessage(err, 'Failed to save shop.'));
    } finally {
      setSaving(false);
    }
  };

  const handleImageUpload = async (shopId, file, isPrimary) => {
    if (!file) return;
    setUploadingId(shopId);
    try {
      await ownerApi.uploadShopImage(shopId, file, isPrimary);
      toast.success('Image uploaded.');
      dispatch(fetchOwnerShops());
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Image upload failed.'));
    } finally {
      setUploadingId(null);
    }
  };

  const handleDeleteImage = async (shopId, imageId) => {
    try {
      await ownerApi.deleteShopImage(shopId, imageId);
      toast.success('Image removed.');
      dispatch(fetchOwnerShops());
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not delete image.'));
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-slate-900">My Shops</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage shop details, locations, booking rules, and gallery photos.
          </p>
        </div>
        <Button icon={Plus} onClick={openCreate}>
          Add New Shop
        </Button>
      </div>

      <ErrorBanner message={ownerShopsError} onRetry={() => dispatch(fetchOwnerShops())} />

      {!ownerShopsLoading && ownerShops.length === 0 ? (
        <EmptyState
          icon={Store}
          title="No shops registered yet"
          description="Add your first business location to start receiving bookings."
          action={
            <Button icon={Plus} onClick={openCreate}>
              Create Shop
            </Button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
          {ownerShops.map((shop) => {
            const approval = getApprovalStatus(shop.approvalStatus);
            const images = shop.images || [];
            return (
              <div key={shop.id} className="card overflow-hidden">
                <div className="p-5">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <h3 className="text-lg font-bold text-slate-900">{shop.name}</h3>
                        <Badge className={approval.className}>{approval.label}</Badge>
                      </div>
                      <p className="mt-1 text-xs font-medium text-brand-violet">
                        {shop.categoryName}
                      </p>
                    </div>
                    <div className="flex shrink-0 flex-wrap gap-1.5">
                      {shop.approvalStatus === 'APPROVED' && (
                        <Button
                          variant="secondary"
                          size="sm"
                          icon={QrCode}
                          onClick={() => setQrShop(shop)}
                        >
                          QR Code
                        </Button>
                      )}
                      <Button variant="secondary" size="sm" icon={Edit3} onClick={() => openEdit(shop)}>
                        Edit
                      </Button>
                    </div>
                  </div>

                  <p className="mt-3 flex items-start gap-1.5 text-sm text-slate-600">
                    <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                    <span>
                      {[shop.addressLine, shop.area, shop.city, shop.postalCode]
                        .filter(Boolean)
                        .join(', ')}
                    </span>
                  </p>

                  {shop.rejectionReason && shop.approvalStatus === 'REJECTED' && (
                    <div className="mt-3 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
                      <strong>Rejection reason:</strong> {shop.rejectionReason}
                    </div>
                  )}

                  {/* Gallery */}
                  <div className="mt-4 border-t border-slate-100 pt-4">
                    <div className="mb-2 flex items-center justify-between">
                      <span className="text-xs font-semibold text-slate-600">
                        Photos ({images.length})
                      </span>
                      <label className="inline-flex cursor-pointer items-center gap-1 rounded-md border border-brand-border bg-white px-2.5 py-1 text-xs font-semibold text-brand-violet hover:bg-indigo-50">
                        <ImagePlus className="h-3.5 w-3.5" />
                        {uploadingId === shop.id ? 'Uploading...' : 'Upload Photo'}
                        <input
                          type="file"
                          accept="image/*"
                          className="hidden"
                          disabled={uploadingId === shop.id}
                          onChange={(e) => {
                            handleImageUpload(shop.id, e.target.files?.[0], images.length === 0);
                            e.target.value = '';
                          }}
                        />
                      </label>
                    </div>
                    {images.length > 0 ? (
                      <div className="flex gap-2 overflow-x-auto pb-1">
                        {images.map((img) => (
                          <div
                            key={img.id}
                            className="group relative h-20 w-24 shrink-0 overflow-hidden rounded-lg border border-brand-border"
                          >
                            <img
                              src={resolveAssetUrl(img.imageUrl)}
                              alt="Shop"
                              className="h-full w-full object-cover"
                            />
                            <button
                              type="button"
                              onClick={() => handleDeleteImage(shop.id, img.id)}
                              className="absolute right-1 top-1 rounded bg-slate-900/70 p-1 text-white opacity-0 transition group-hover:opacity-100 hover:bg-rose-600"
                              title="Delete photo"
                            >
                              <Trash2 className="h-3 w-3" />
                            </button>
                          </div>
                        ))}
                      </div>
                    ) : (
                      <p className="text-xs text-slate-400">No photos uploaded yet.</p>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      <Modal
        isOpen={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editingShop ? 'Edit Shop' : 'Create New Shop'}
        size="lg"
        footer={
          <>
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button onClick={handleSubmit(onSubmit)} loading={saving}>
              {editingShop ? 'Save Changes' : 'Create Shop'}
            </Button>
          </>
        }
      >
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <ErrorBanner message={formError} onDismiss={() => setFormError(null)} />

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormInput
              label="Shop Name"
              required
              error={errors.name?.message}
              {...register('name', { required: 'Shop name is required' })}
            />
            <FormSelect
              label="Category"
              required
              error={errors.categoryId?.message}
              {...register('categoryId', { required: 'Category is required' })}
            >
              <option value="">Select category</option>
              {categories.map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </FormSelect>
          </div>

          <FormTextarea
            label="Description"
            rows={2}
            {...register('description')}
            placeholder="Tell customers what makes your shop special..."
          />

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <FormInput label="Contact Phone" {...register('phone')} placeholder="+91 98765 43210" />
            <FormInput label="Timezone" {...register('timezone')} placeholder="Asia/Kolkata" />
          </div>

          <FormInput
            label="Address Line"
            required
            error={errors.addressLine?.message}
            {...register('addressLine', { required: 'Address is required' })}
          />

          <div className="grid grid-cols-2 gap-4 sm:grid-cols-4">
            <FormInput
              label="Area / Locality"
              required
              error={errors.area?.message}
              {...register('area', { required: 'Required' })}
            />
            <FormInput
              label="City"
              required
              error={errors.city?.message}
              {...register('city', { required: 'Required' })}
            />
            <FormInput
              label="State"
              required
              error={errors.state?.message}
              {...register('state', { required: 'Required' })}
            />
            <FormInput
              label="Postal Code"
              required
              error={errors.postalCode?.message}
              {...register('postalCode', { required: 'Required' })}
            />
          </div>

          <div>
            <div className="mb-1.5 flex items-center justify-between">
              <span className="text-sm font-medium text-slate-700">
                Map Coordinates <span className="text-rose-500">*</span>
              </span>
              <button
                type="button"
                onClick={fillCurrentCoords}
                className="inline-flex items-center gap-1 text-xs font-semibold text-brand-violet hover:text-brand-indigo"
              >
                <LocateFixed className="h-3.5 w-3.5" /> Use current GPS
              </button>
            </div>
            <div className="grid grid-cols-2 gap-4">
              <FormInput
                placeholder="Latitude (e.g. 12.9716)"
                type="number"
                step="any"
                error={errors.latitude?.message}
                {...register('latitude', { required: 'Latitude is required' })}
              />
              <FormInput
                placeholder="Longitude (e.g. 77.5946)"
                type="number"
                step="any"
                error={errors.longitude?.message}
                {...register('longitude', { required: 'Longitude is required' })}
              />
            </div>
            {modalOpen && (
              <div className="mt-3">
                <Suspense
                  fallback={
                    <div className="flex h-56 items-center justify-center rounded-xl border border-brand-border bg-slate-50">
                      <Spinner />
                    </div>
                  }
                >
                  <LocationPickerMap
                    latitude={watchedLat}
                    longitude={watchedLng}
                    onChange={(lat, lng) => {
                      setValue('latitude', lat, { shouldValidate: true });
                      setValue('longitude', lng, { shouldValidate: true });
                    }}
                  />
                </Suspense>
              </div>
            )}
          </div>

          <div className="grid grid-cols-2 gap-4 sm:grid-cols-4">
            <FormInput
              label="Slot Interval (m)"
              type="number"
              {...register('slotIntervalMinutes', { min: 5, max: 60 })}
            />
            <FormInput
              label="Min Lead (m)"
              type="number"
              {...register('minBookingLeadMinutes', { min: 0, max: 1440 })}
            />
            <FormInput
              label="Max Days Ahead"
              type="number"
              {...register('maxAdvanceBookingDays', { min: 1, max: 365 })}
            />
            <FormInput
              label="Cancel Cutoff (m)"
              type="number"
              {...register('cancellationCutoffMinutes', { min: 0, max: 2880 })}
            />
          </div>
        </form>
      </Modal>

      <ShopQrModal
        isOpen={Boolean(qrShop)}
        onClose={() => setQrShop(null)}
        shop={qrShop}
      />
    </div>
  );
}
