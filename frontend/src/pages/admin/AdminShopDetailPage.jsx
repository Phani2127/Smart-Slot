import React, { Suspense, lazy, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  CalendarClock,
  Check,
  Clock,
  Mail,
  MapPin,
  Navigation,
  Phone,
  Briefcase,
  ShieldAlert,
  Store,
  User,
  Users,
  X,
} from 'lucide-react';
import { adminApi } from '../../api/adminApi';
import { resolveAssetUrl } from '../../api/axiosInstance';
import Badge from '../../components/common/Badge';
import Button from '../../components/common/Button';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import ErrorBanner from '../../components/common/ErrorBanner';
import RatingStars from '../../components/common/RatingStars';
import Spinner from '../../components/common/Spinner';
import ShopVerificationAssistantCard from '../../components/admin/ShopVerificationAssistantCard';
import { useToast } from '../../components/common/ToastContext';
import { getApprovalStatus } from '../../utils/statusStyles';
import { formatCurrency } from '../../utils/currency';
import { formatDate, formatDuration } from '../../utils/dateTime';
import { buildDirectionsUrl } from '../../utils/directions';
import { extractErrorMessage } from '../../utils/errorUtils';

const NearbyMapView = lazy(() => import('../../components/shop/NearbyMapView'));

const DAY_NAMES = ['', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

export default function AdminShopDetailPage() {
  const { id } = useParams();
  const toast = useToast();

  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [selectedImage, setSelectedImage] = useState(0);

  const [rejectOpen, setRejectOpen] = useState(false);
  const [rejectDraft, setRejectDraft] = useState('');
  const [actionLoading, setActionLoading] = useState(false);

  const loadDetail = () => {
    setLoading(true);
    setError(null);
    adminApi
      .getShopDetail(id)
      .then((data) => {
        setDetail(data);
        setSelectedImage(0);
      })
      .catch((err) => setError(extractErrorMessage(err, 'Failed to load shop details.')))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadDetail();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const handleApprove = async () => {
    setActionLoading(true);
    try {
      await adminApi.approveShop(id);
      toast.success(`Approved ${detail?.shop?.name}.`);
      loadDetail();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not approve shop.'));
    } finally {
      setActionLoading(false);
    }
  };

  const handleReject = async (reason) => {
    setActionLoading(true);
    try {
      await adminApi.rejectShop(id, reason);
      toast.info(`Rejected ${detail?.shop?.name}.`);
      setRejectOpen(false);
      loadDetail();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Could not reject shop.'));
    } finally {
      setActionLoading(false);
    }
  };

  const handleToggleActive = async () => {
    if (!detail?.shop) return;
    setActionLoading(true);
    try {
      await adminApi.updateShopStatus(id, !detail.shop.active);
      toast.success(`${detail.shop.name} is now ${detail.shop.active ? 'deactivated' : 'active'}.`);
      loadDetail();
    } catch (err) {
      toast.error(extractErrorMessage(err, 'Failed to update shop status.'));
    } finally {
      setActionLoading(false);
    }
  };

  if (loading) return <Spinner fullPage label="Loading shop verification details..." />;
  if (error || !detail?.shop) {
    return (
      <div className="space-y-4">
        <ErrorBanner message={error || 'Shop not found.'} onRetry={loadDetail} />
        <Link to="/admin/shops" className="btn-secondary inline-flex">
          <ArrowLeft className="h-4 w-4" /> Back to Shops
        </Link>
      </div>
    );
  }

  const { shop, owner, services = [], employees = [], workingHours = [], breaks = [] } = detail;
  const approval = getApprovalStatus(shop.approvalStatus);
  const images = shop.images || [];
  const activeImgUrl = resolveAssetUrl(images[selectedImage]?.imageUrl);
  const directionsUrl = buildDirectionsUrl(shop);

  const sortedHours = [...workingHours].sort((a, b) => a.dayOfWeek - b.dayOfWeek);

  return (
    <div className="space-y-6">
      {/* Top Bar */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="space-y-1">
          <Link
            to="/admin/shops"
            className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 transition hover:text-brand-violet"
          >
            <ArrowLeft className="h-4 w-4" /> Back to Shops Approval
          </Link>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-extrabold text-slate-900">{shop.name}</h1>
            <Badge className={approval.className}>{approval.label}</Badge>
            <Badge
              className={
                shop.active
                  ? 'border-teal-200 bg-teal-50 text-teal-700'
                  : 'border-slate-200 bg-slate-100 text-slate-500'
              }
            >
              {shop.active ? 'Active' : 'Inactive'}
            </Badge>
          </div>
          <p className="text-xs font-medium text-brand-violet">
            {shop.categoryName} · Submitted {formatDate(shop.createdAt)}
          </p>
        </div>

        {/* Decision Controls */}
        <div className="flex flex-wrap gap-2">
          {shop.approvalStatus !== 'APPROVED' && (
            <Button variant="teal" icon={Check} loading={actionLoading} onClick={handleApprove}>
              Approve Shop
            </Button>
          )}
          {shop.approvalStatus === 'PENDING' && (
            <Button
              variant="danger"
              icon={X}
              disabled={actionLoading}
              onClick={() => setRejectOpen(true)}
            >
              Reject Shop
            </Button>
          )}
          <Button variant="secondary" loading={actionLoading} onClick={handleToggleActive}>
            {shop.active ? 'Deactivate' : 'Activate'}
          </Button>
        </div>
      </div>

      {/* Rejection Banner */}
      {shop.approvalStatus === 'REJECTED' && shop.rejectionReason && (
        <div className="flex items-start gap-2.5 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800">
          <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
          <div>
            <span className="font-semibold">Rejection reason:</span> {shop.rejectionReason}
          </div>
        </div>
      )}

      {/* AI Shop Verification Assistant (Advisory Only) */}
      <ShopVerificationAssistantCard
        shopId={shop.id}
        onUseFeedback={(notes) => {
          setRejectDraft(notes || '');
          setRejectOpen(true);
        }}
      />

      {/* Main Grid */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Left Column: Photos, Business Details, Location */}
        <div className="space-y-6 lg:col-span-8">
          {/* Gallery */}
          <div className="card overflow-hidden">
            <div className="border-b border-slate-100 px-5 py-3.5">
              <h2 className="text-sm font-bold text-slate-900">Shop Photos ({images.length})</h2>
            </div>
            {images.length === 0 ? (
              <div className="flex h-48 flex-col items-center justify-center gap-2 bg-slate-50 text-xs text-slate-400">
                <Store className="h-10 w-10 opacity-40" />
                No photos uploaded by the owner yet.
              </div>
            ) : (
              <div className="p-4">
                <div className="h-72 overflow-hidden rounded-xl border border-brand-border bg-slate-50">
                  <img
                    src={activeImgUrl}
                    alt={shop.name}
                    className="h-full w-full object-contain"
                  />
                </div>
                {images.length > 1 && (
                  <div className="mt-3 flex gap-2 overflow-x-auto pb-1">
                    {images.map((img, idx) => (
                      <button
                        key={img.id}
                        type="button"
                        onClick={() => setSelectedImage(idx)}
                        className={`h-16 w-20 shrink-0 overflow-hidden rounded-lg border-2 transition ${
                          selectedImage === idx
                            ? 'border-brand-violet'
                            : 'border-transparent opacity-70 hover:opacity-100'
                        }`}
                      >
                        <img
                          src={resolveAssetUrl(img.imageUrl)}
                          alt=""
                          className="h-full w-full object-cover"
                        />
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )}
          </div>

          {/* Business Info */}
          <div className="card p-5 space-y-4">
            <h2 className="text-sm font-bold text-slate-900">Business Information</h2>
            <p className="text-sm leading-relaxed text-slate-600">
              {shop.description || <span className="italic text-slate-400">No description provided.</span>}
            </p>
            <div className="grid grid-cols-1 gap-3 border-t border-slate-100 pt-4 text-sm text-slate-700 sm:grid-cols-2">
              <div className="flex items-start gap-2">
                <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-brand-violet" />
                <div>
                  <p className="text-xs font-semibold text-slate-500">Address</p>
                  <p>
                    {[shop.addressLine, shop.area, shop.city, shop.state, shop.postalCode, shop.country]
                      .filter(Boolean)
                      .join(', ')}
                  </p>
                </div>
              </div>
              <div className="flex items-start gap-2">
                <Phone className="mt-0.5 h-4 w-4 shrink-0 text-brand-teal" />
                <div>
                  <p className="text-xs font-semibold text-slate-500">Contact Phone</p>
                  <p>{shop.phone || 'Not provided'}</p>
                </div>
              </div>
            </div>

            {/* Map Preview */}
            <div className="space-y-2 border-t border-slate-100 pt-4">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                <span className="font-semibold text-slate-600">
                  Coordinates: <span className="font-mono">{shop.latitude}, {shop.longitude}</span>
                </span>
                {directionsUrl && (
                  <a
                    href={directionsUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1 font-semibold text-brand-teal-dark hover:underline"
                  >
                    <Navigation className="h-3.5 w-3.5" /> Open in Google Maps
                  </a>
                )}
              </div>
              <Suspense
                fallback={
                  <div className="flex h-56 items-center justify-center rounded-xl border border-brand-border bg-slate-50">
                    <Spinner />
                  </div>
                }
              >
                <NearbyMapView shops={[shop]} userCoords={null} radiusMeters={1000} />
              </Suspense>
            </div>
          </div>

          {/* Services */}
          <div className="card overflow-hidden">
            <div className="flex items-center gap-2 border-b border-slate-100 px-5 py-3.5">
              <Briefcase className="h-4 w-4 text-brand-violet" />
              <h2 className="text-sm font-bold text-slate-900">Services Offered ({services.length})</h2>
            </div>
            {services.length === 0 ? (
              <p className="px-5 py-6 text-sm text-slate-400">No services added yet.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-100 text-left text-sm">
                  <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                    <tr>
                      <th className="px-5 py-2.5">Service</th>
                      <th className="px-5 py-2.5">Duration</th>
                      <th className="px-5 py-2.5">Price</th>
                      <th className="px-5 py-2.5">Status</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {services.map((svc) => (
                      <tr key={svc.id}>
                        <td className="px-5 py-3">
                          <p className="font-semibold text-slate-900">{svc.name}</p>
                          {svc.description && (
                            <p className="text-xs text-slate-500">{svc.description}</p>
                          )}
                        </td>
                        <td className="px-5 py-3 text-slate-600">{formatDuration(svc.durationMinutes)}</td>
                        <td className="px-5 py-3 font-semibold text-slate-900">
                          {formatCurrency(svc.price)}
                        </td>
                        <td className="px-5 py-3">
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
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          {/* Employees */}
          <div className="card overflow-hidden">
            <div className="flex items-center gap-2 border-b border-slate-100 px-5 py-3.5">
              <Users className="h-4 w-4 text-brand-teal" />
              <h2 className="text-sm font-bold text-slate-900">Staff Members ({employees.length})</h2>
            </div>
            {employees.length === 0 ? (
              <p className="px-5 py-6 text-sm text-slate-400">No staff added yet.</p>
            ) : (
              <div className="divide-y divide-slate-100">
                {employees.map((emp) => (
                  <div key={emp.id} className="flex flex-wrap items-start justify-between gap-3 px-5 py-3.5">
                    <div>
                      <div className="flex items-center gap-2">
                        <p className="font-semibold text-slate-900">{emp.fullName}</p>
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
                      <p className="text-xs text-slate-500">
                        {[emp.title, emp.phone, emp.email].filter(Boolean).join(' · ') || 'No extra details'}
                      </p>
                    </div>
                    <div className="flex flex-wrap gap-1">
                      {(emp.services || []).map((s) => (
                        <span
                          key={s.serviceId}
                          className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-[11px] font-medium text-brand-indigo"
                        >
                          {s.serviceName}
                        </span>
                      ))}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Right Column: Owner Info, Booking Rules, Hours */}
        <div className="space-y-6 lg:col-span-4">
          {/* Owner Card */}
          <div className="card p-5 space-y-3">
            <div className="flex items-center gap-2">
              <User className="h-4 w-4 text-brand-violet" />
              <h2 className="text-sm font-bold text-slate-900">Owner Details</h2>
            </div>
            {owner ? (
              <div className="space-y-2 text-sm">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-bold text-slate-900">{owner.fullName}</span>
                  <Badge
                    className={
                      owner.blocked
                        ? 'border-rose-200 bg-rose-50 text-rose-700'
                        : 'border-teal-200 bg-teal-50 text-teal-700'
                    }
                  >
                    {owner.blocked ? 'Blocked' : 'Active'}
                  </Badge>
                </div>
                <p className="flex items-center gap-2 text-xs text-slate-600">
                  <Mail className="h-3.5 w-3.5 text-slate-400" /> {owner.email}
                </p>
                <p className="flex items-center gap-2 text-xs text-slate-600">
                  <Phone className="h-3.5 w-3.5 text-slate-400" /> {owner.phone || 'Not provided'}
                </p>
                <p className="text-xs text-slate-400">Joined {formatDate(owner.createdAt)}</p>
              </div>
            ) : (
              <p className="text-xs text-slate-400">Owner information unavailable.</p>
            )}
          </div>

          {/* Ratings & Booking Rules */}
          <div className="card p-5 space-y-3">
            <div className="flex items-center gap-2">
              <CalendarClock className="h-4 w-4 text-brand-teal" />
              <h2 className="text-sm font-bold text-slate-900">Booking Configuration</h2>
            </div>
            <div className="space-y-2 text-xs">
              <div className="flex justify-between"><span className="text-slate-500">Rating</span><RatingStars rating={shop.avgRating} count={shop.reviewCount} /></div>
              <div className="flex justify-between"><span className="text-slate-500">Timezone</span><span className="font-semibold text-slate-800">{shop.timezone}</span></div>
              <div className="flex justify-between"><span className="text-slate-500">Slot Interval</span><span className="font-semibold text-slate-800">{shop.slotIntervalMinutes} min</span></div>
              <div className="flex justify-between"><span className="text-slate-500">Min Lead Time</span><span className="font-semibold text-slate-800">{shop.minBookingLeadMinutes} min</span></div>
              <div className="flex justify-between"><span className="text-slate-500">Max Advance Days</span><span className="font-semibold text-slate-800">{shop.maxAdvanceBookingDays} days</span></div>
              <div className="flex justify-between"><span className="text-slate-500">Cancel Cutoff</span><span className="font-semibold text-slate-800">{shop.cancellationCutoffMinutes} min</span></div>
            </div>
          </div>

          {/* Weekly Hours & Breaks */}
          <div className="card p-5 space-y-3">
            <div className="flex items-center gap-2">
              <Clock className="h-4 w-4 text-brand-indigo" />
              <h2 className="text-sm font-bold text-slate-900">Weekly Working Hours</h2>
            </div>
            {sortedHours.length === 0 ? (
              <p className="text-xs text-slate-400">Working hours not configured yet.</p>
            ) : (
              <div className="space-y-1.5 text-xs">
                {sortedHours.map((h) => (
                  <div key={h.id || h.dayOfWeek} className="flex items-center justify-between border-b border-slate-50 py-1">
                    <span className="font-medium text-slate-700">{DAY_NAMES[h.dayOfWeek] || `Day ${h.dayOfWeek}`}</span>
                    {h.closed ? (
                      <span className="text-rose-500 font-medium">Closed</span>
                    ) : (
                      <span className="font-mono text-slate-700">
                        {String(h.openTime).slice(0, 5)} – {String(h.closeTime).slice(0, 5)}
                      </span>
                    )}
                  </div>
                ))}
              </div>
            )}

            {breaks.length > 0 && (
              <div className="border-t border-slate-100 pt-3">
                <p className="mb-1.5 text-xs font-semibold text-slate-600">Recurring Breaks</p>
                <div className="space-y-1 text-xs text-slate-600">
                  {breaks.map((b) => (
                    <div key={b.id} className="flex justify-between">
                      <span>{DAY_NAMES[b.dayOfWeek]} {b.label ? `(${b.label})` : ''}</span>
                      <span className="font-mono">{String(b.startTime).slice(0, 5)} – {String(b.endTime).slice(0, 5)}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      </div>

      <ConfirmDialog
        isOpen={rejectOpen}
        onClose={() => {
          setRejectOpen(false);
          setRejectDraft('');
        }}
        onConfirm={handleReject}
        initialInputValue={rejectDraft}
        title={`Reject "${shop.name}"`}
        message="Provide a clear reason so the shop owner knows what to update before resubmitting."
        confirmLabel="Reject Shop"
        loading={actionLoading}
        inputLabel="Rejection Reason"
        inputPlaceholder="e.g. Incomplete address, blurry photos, or missing business phone..."
        inputRequired
      />
    </div>
  );
}
