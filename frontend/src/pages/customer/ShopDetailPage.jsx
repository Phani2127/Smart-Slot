import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  Calendar,
  CheckCircle2,
  Clock,
  FileWarning,
  MapPin,
  Navigation,
  Phone,
  Briefcase,
  Store,
  User,
  Users,
} from 'lucide-react';
import { shopApi } from '../../api/shopApi';
import { appointmentApi } from '../../api/appointmentApi';
import { resolveAssetUrl } from '../../api/axiosInstance';
import RatingStars from '../../components/common/RatingStars';
import Button from '../../components/common/Button';
import ErrorBanner from '../../components/common/ErrorBanner';
import EmptyState from '../../components/common/EmptyState';
import Spinner from '../../components/common/Spinner';
import ComplaintModal from '../../components/appointment/ComplaintModal';
import FavouriteButton from '../../components/shop/FavouriteButton';
import { useToast } from '../../components/common/ToastContext';
import { formatCurrency, formatDistance } from '../../utils/currency';
import { buildDirectionsUrl } from '../../utils/directions';
import { formatDate, formatDuration, formatTime, toInputDate } from '../../utils/dateTime';
import { extractErrorMessage } from '../../utils/errorUtils';

export default function ShopDetailPage() {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const toast = useToast();
  const { isAuthenticated, user } = useSelector((state) => state.auth);
  const fromRange = location.state?.fromRange || null;

  const [shop, setShop] = useState(null);
  const [services, setServices] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [reviews, setReviews] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [activeTab, setActiveTab] = useState('book');
  const [selectedImage, setSelectedImage] = useState(0);

  // Booking flow state (supports selecting multiple services in one appointment)
  const [selectedServiceIds, setSelectedServiceIds] = useState([]);
  const [selectedEmployeeId, setSelectedEmployeeId] = useState('');
  const [selectedDate, setSelectedDate] = useState(toInputDate());
  const [slots, setSlots] = useState([]);
  const [slotsLoading, setSlotsLoading] = useState(false);
  const [slotsError, setSlotsError] = useState(null);
  const [selectedSlot, setSelectedSlot] = useState(null);
  const [customerNotes, setCustomerNotes] = useState('');
  const [bookingLoading, setBookingLoading] = useState(false);
  const [bookingError, setBookingError] = useState(null);
  const [confirmedBooking, setConfirmedBooking] = useState(null);
  const [complaintOpen, setComplaintOpen] = useState(false);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);

    Promise.all([
      shopApi.getById(id),
      shopApi.getServices(id),
      shopApi.getEmployees(id),
      shopApi.getReviews(id, { page: 0, size: 20 }).catch(() => ({ content: [] })),
    ])
      .then(([shopData, svcData, empData, revData]) => {
        if (!active) return;
        setShop(shopData);
        const svcList = Array.isArray(svcData) ? svcData : svcData?.content || [];
        const empList = Array.isArray(empData) ? empData : empData?.content || [];
        const revList = Array.isArray(revData) ? revData : revData?.content || [];
        setServices(svcList);
        setEmployees(empList);
        setReviews(revList);
        if (svcList.length > 0) setSelectedServiceIds([svcList[0].id]);
      })
      .catch((err) => {
        if (!active) return;
        setError(extractErrorMessage(err, 'Failed to load shop details.'));
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [id]);

  const selectedServiceKey = selectedServiceIds.join(',');

  // Fetch live availability slots for the combined duration of all selected services
  useEffect(() => {
    if (!id || selectedServiceIds.length === 0 || !selectedDate) {
      setSlots([]);
      return;
    }
    let active = true;
    setSlotsLoading(true);
    setSlotsError(null);
    setSelectedSlot(null);

    shopApi
      .getAvailability(id, {
        serviceIds: selectedServiceKey,
        date: selectedDate,
        employeeId: selectedEmployeeId || undefined,
      })
      .then((data) => {
        if (!active) return;
        const list = Array.isArray(data) ? data : data?.slots || data?.availableSlots || [];
        setSlots(list);
      })
      .catch((err) => {
        if (!active) return;
        setSlotsError(extractErrorMessage(err, 'Availability could not be loaded for this date.'));
        setSlots([]);
      })
      .finally(() => {
        if (active) setSlotsLoading(false);
      });

    return () => {
      active = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id, selectedServiceKey, selectedEmployeeId, selectedDate]);

  const selectedServices = selectedServiceIds
    .map((sid) => services.find((s) => s.id === sid))
    .filter(Boolean);
  const totalDuration = selectedServices.reduce((sum, s) => sum + (Number(s.durationMinutes) || 0), 0);
  const totalPrice = selectedServices.reduce((sum, s) => sum + (Number(s.price) || 0), 0);

  const eligibleEmployees =
    selectedServiceIds.length > 0
      ? employees.filter(
          (emp) =>
            !emp.services ||
            emp.services.length === 0 ||
            selectedServiceIds.every((sid) =>
              emp.services.some((s) => s.serviceId === sid && s.available !== false)
            )
        )
      : employees;

  const toggleService = (serviceId) => {
    setSelectedServiceIds((prev) => {
      if (prev.includes(serviceId)) {
        return prev.filter((sid) => sid !== serviceId);
      }
      if (prev.length >= 10) {
        toast.info('You can book up to 10 services in one appointment.');
        return prev;
      }
      return [...prev, serviceId];
    });
    setSelectedEmployeeId('');
  };

  const handleBook = async () => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: { pathname: `/shops/${id}` } } });
      return;
    }
    if (!selectedSlot || selectedServiceIds.length === 0) return;

    setBookingLoading(true);
    setBookingError(null);
    try {
      const startTime = selectedSlot.startTime || selectedSlot.start;
      const employeeId = selectedEmployeeId || selectedSlot.employeeId || undefined;
      const res = await appointmentApi.create({
        shopId: id,
        serviceId: selectedServiceIds[0],
        serviceIds: selectedServiceIds,
        employeeId,
        startTime,
        customerNotes: customerNotes.trim() || undefined,
      });
      setConfirmedBooking(res);
      setCustomerNotes('');
      toast.success('Appointment booked successfully!');
    } catch (err) {
      setBookingError(extractErrorMessage(err, 'Could not complete booking. That slot may have just been taken.'));
    } finally {
      setBookingLoading(false);
    }
  };

  if (loading) return <Spinner fullPage label="Loading shop details..." />;
  if (error || !shop) {
    return (
      <div className="mx-auto max-w-4xl px-4 py-12">
        <ErrorBanner message={error || 'Shop not found.'} />
        <Link to="/" className="btn-secondary mt-4 inline-flex">
          <ArrowLeft className="h-4 w-4" /> Back to discovery
        </Link>
      </div>
    );
  }

  const images = shop.images || [];
  const activeImageUrl = resolveAssetUrl(images[selectedImage]?.imageUrl);

  return (
    <div className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8">
      <Link
        to="/"
        className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-slate-500 transition hover:text-brand-violet"
      >
        <ArrowLeft className="h-4 w-4" /> Back to shops
      </Link>

      {/* Hero Shop Card */}
      <div className="card overflow-hidden">
        <div className="grid grid-cols-1 lg:grid-cols-12">
          <div className="relative h-64 bg-gradient-to-br from-brand-indigo/15 via-brand-violet/10 to-brand-teal/15 lg:col-span-5 lg:h-auto lg:min-h-[300px]">
            {activeImageUrl ? (
              <img src={activeImageUrl} alt={shop.name} className="h-full w-full object-cover" />
            ) : (
              <div className="flex h-full w-full items-center justify-center">
                <Store className="h-16 w-16 text-brand-indigo/25" />
              </div>
            )}
            <div className="absolute right-3 top-3">
              <FavouriteButton shop={shop} variant="icon" />
            </div>
            {images.length > 1 && (
              <div className="absolute bottom-3 left-3 flex gap-1.5">
                {images.map((img, idx) => (
                  <button
                    key={img.id || idx}
                    type="button"
                    onClick={() => setSelectedImage(idx)}
                    className={`h-2.5 w-2.5 rounded-full transition ${
                      selectedImage === idx ? 'bg-white ring-2 ring-brand-violet' : 'bg-white/60'
                    }`}
                    aria-label={`View image ${idx + 1}`}
                  />
                ))}
              </div>
            )}
          </div>

          <div className="flex flex-col justify-between p-6 lg:col-span-7">
            <div>
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  {shop.categoryName && (
                    <span className="inline-flex rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-brand-indigo">
                      {shop.categoryName}
                    </span>
                  )}
                  <h1 className="mt-2 text-2xl font-extrabold text-slate-900 sm:text-3xl">
                    {shop.name}
                  </h1>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <FavouriteButton shop={shop} variant="pill" />
                  <div className="flex items-center gap-2 rounded-xl border border-brand-border bg-slate-50 px-3 py-2">
                    <RatingStars rating={shop.avgRating} count={shop.reviewCount} size="md" />
                  </div>
                </div>
              </div>

              {shop.description && (
                <p className="mt-3 text-sm leading-relaxed text-slate-600">{shop.description}</p>
              )}

              <div className="mt-5 grid grid-cols-1 gap-3 text-sm text-slate-600 sm:grid-cols-2">
                <div className="flex items-start gap-2">
                  <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-brand-violet" />
                  <span>
                    {[shop.addressLine, shop.area, shop.city, shop.state, shop.postalCode]
                      .filter(Boolean)
                      .join(', ')}
                  </span>
                </div>
                {shop.phone && (
                  <div className="flex items-center gap-2">
                    <Phone className="h-4 w-4 shrink-0 text-brand-teal" />
                    <a href={`tel:${shop.phone}`} className="hover:text-brand-violet">
                      {shop.phone}
                    </a>
                  </div>
                )}
              </div>

              {fromRange && (
                <div className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50/80 px-3.5 py-2.5 text-xs text-amber-800 dark:border-amber-700/60 dark:bg-amber-900/25 dark:text-amber-200">
                  <span>
                    This shop is <strong>{formatDistance(fromRange.distanceMeters)}</strong> away
                    (outside your {formatDistance(fromRange.radiusMeters)} range). You can still
                    book any available slot.
                  </span>
                  {buildDirectionsUrl(shop) && (
                    <a
                      href={buildDirectionsUrl(shop)}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="font-semibold underline hover:text-amber-900 dark:hover:text-amber-100"
                    >
                      Get Directions
                    </a>
                  )}
                </div>
              )}
            </div>

            <div className="mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4">
              <div className="flex flex-wrap items-center gap-3 text-xs text-slate-500">
                <span>Slot interval: {shop.slotIntervalMinutes} min</span>
                <span>•</span>
                <span>Book up to {shop.maxAdvanceBookingDays} days ahead</span>
              </div>
              <div className="flex flex-wrap items-center gap-2.5">
                {buildDirectionsUrl(shop) && (
                  <a
                    href={buildDirectionsUrl(shop)}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1.5 rounded-lg border border-teal-200 bg-teal-50 px-3 py-1.5 text-xs font-semibold text-brand-teal-dark transition hover:bg-teal-100"
                  >
                    <Navigation className="h-3.5 w-3.5" /> Get Directions
                  </a>
                )}
                {isAuthenticated && user?.role === 'CUSTOMER' && (
                  <button
                    type="button"
                    onClick={() => setComplaintOpen(true)}
                    className="inline-flex items-center gap-1 text-xs font-medium text-slate-500 hover:text-brand-coral-dark"
                  >
                    <FileWarning className="h-3.5 w-3.5" /> Report shop
                  </button>
                )}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Tabs */}
      <div className="mt-6 flex gap-0.5 overflow-x-auto border-b border-brand-border sm:gap-1">
        {[
          { key: 'book', label: 'Book a Slot' },
          { key: 'services', label: `Services (${services.length})` },
          { key: 'staff', label: `Staff (${employees.length})` },
          { key: 'reviews', label: `Reviews (${reviews.length})` },
        ].map((tab) => (
          <button
            key={tab.key}
            type="button"
            onClick={() => setActiveTab(tab.key)}
            className={`whitespace-nowrap border-b-2 px-2.5 py-2.5 text-xs font-semibold transition sm:px-4 sm:py-3 sm:text-sm ${
              activeTab === tab.key
                ? 'border-brand-violet text-brand-violet'
                : 'border-transparent text-slate-500 hover:text-slate-800'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Tab Content */}
      <div className="mt-6">
        {activeTab === 'book' && (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <div className="space-y-6 lg:col-span-8">
              {confirmedBooking ? (
                <div className="card border-teal-200 bg-teal-50/40 p-6 text-center">
                  <CheckCircle2 className="mx-auto h-12 w-12 text-brand-teal" />
                  <h2 className="mt-3 text-xl font-bold text-slate-900">
                    Your appointment is confirmed!
                  </h2>
                  <p className="mt-1 text-sm text-slate-600">
                    Reference:{' '}
                    <span className="font-mono font-bold text-brand-indigo">
                      {confirmedBooking.bookingReference}
                    </span>
                  </p>
                  <p className="mt-2 text-sm text-slate-700">
                    {formatDate(confirmedBooking.startTime)} at{' '}
                    {formatTime(confirmedBooking.startTime)}
                  </p>
                  {confirmedBooking.serviceName && (
                    <p className="mt-1 text-xs font-medium text-slate-600">
                      Services:{' '}
                      <span className="font-semibold text-slate-900">
                        {confirmedBooking.serviceName}
                      </span>
                      {' '}({formatDuration(confirmedBooking.durationMinutesSnapshot)})
                    </p>
                  )}
                  {confirmedBooking.employeeName && (
                    <p className="mt-1 text-xs font-medium text-slate-600">
                      Assigned to:{' '}
                      <span className="font-semibold text-brand-indigo">
                        {confirmedBooking.employeeName}
                      </span>
                    </p>
                  )}
                  <div className="mt-5 flex justify-center gap-3">
                    <Button variant="secondary" onClick={() => setConfirmedBooking(null)}>
                      Book Another
                    </Button>
                    <Link to="/appointments" className="btn-primary">
                      View My Appointments
                    </Link>
                  </div>
                </div>
              ) : (
                <>
                  <ErrorBanner
                    message={bookingError}
                    onDismiss={() => setBookingError(null)}
                  />

                  {/* Step 1: Services (multi-select) */}
                  <div className="card p-5">
                    <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                      <h2 className="flex items-center gap-2 text-sm font-bold text-slate-900">
                        <span className="flex h-6 w-6 items-center justify-center rounded-full bg-brand-indigo text-xs font-bold text-white">
                          1
                        </span>
                        Choose Services
                        <span className="text-xs font-normal text-slate-500">
                          (select one or more)
                        </span>
                      </h2>
                      {selectedServices.length > 0 && (
                        <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-[11px] font-semibold text-brand-indigo">
                          {selectedServices.length} selected · {formatDuration(totalDuration)} ·{' '}
                          {formatCurrency(totalPrice)}
                        </span>
                      )}
                    </div>
                    {services.length === 0 ? (
                      <p className="text-sm text-slate-500">No active services available yet.</p>
                    ) : (
                      <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                        {services.map((svc) => {
                          const checked = selectedServiceIds.includes(svc.id);
                          return (
                            <button
                              key={svc.id}
                              type="button"
                              onClick={() => toggleService(svc.id)}
                              className={`flex items-center justify-between rounded-xl border-2 p-3.5 text-left transition ${
                                checked
                                  ? 'border-brand-violet bg-indigo-50/50'
                                  : 'border-brand-border bg-white hover:border-indigo-200'
                              }`}
                            >
                              <div className="flex min-w-0 items-center gap-2.5 pr-2">
                                <span
                                  className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-md border text-[11px] font-bold transition ${
                                    checked
                                      ? 'border-brand-violet bg-brand-violet text-white'
                                      : 'border-slate-300 bg-white text-transparent'
                                  }`}
                                >
                                  ✓
                                </span>
                                <div className="min-w-0">
                                  <p className="truncate text-sm font-semibold text-slate-900">
                                    {svc.name}
                                  </p>
                                  <p className="mt-0.5 text-xs text-slate-500">
                                    {formatDuration(svc.durationMinutes)}
                                  </p>
                                </div>
                              </div>
                              <span className="shrink-0 text-sm font-bold text-brand-indigo">
                                {formatCurrency(svc.price)}
                              </span>
                            </button>
                          );
                        })}
                      </div>
                    )}
                  </div>

                  {/* Step 2: Staff & Date */}
                  <div className="card grid grid-cols-1 gap-4 p-5 sm:grid-cols-2">
                    <div>
                      <h2 className="mb-2.5 flex items-center gap-2 text-sm font-bold text-slate-900">
                        <span className="flex h-6 w-6 items-center justify-center rounded-full bg-brand-indigo text-xs font-bold text-white">
                          2
                        </span>
                        Staff Preference
                      </h2>
                      <select
                        value={selectedEmployeeId}
                        onChange={(e) => setSelectedEmployeeId(e.target.value)}
                        className="input-field pr-8"
                      >
                        <option value="">Auto-assign (any staff)</option>
                        {eligibleEmployees.map((emp) => (
                          <option key={emp.id} value={emp.id}>
                            {emp.fullName}
                            {emp.title ? ` — ${emp.title}` : ''}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div>
                      <h2 className="mb-2.5 flex items-center gap-2 text-sm font-bold text-slate-900">
                        <span className="flex h-6 w-6 items-center justify-center rounded-full bg-brand-indigo text-xs font-bold text-white">
                          3
                        </span>
                        Pick a Date
                      </h2>
                      <input
                        type="date"
                        min={toInputDate()}
                        value={selectedDate}
                        onChange={(e) => setSelectedDate(e.target.value)}
                        className="input-field"
                      />
                    </div>
                  </div>

                  {/* Step 3: Live Slot Grid */}
                  <div className="card p-5">
                    <h2 className="mb-3 flex items-center gap-2 text-sm font-bold text-slate-900">
                      <span className="flex h-6 w-6 items-center justify-center rounded-full bg-brand-teal text-xs font-bold text-white">
                        4
                      </span>
                      Select an Available Time Slot
                    </h2>
                    {slotsError && <ErrorBanner message={slotsError} className="mb-3" />}
                    {slotsLoading ? (
                      <Spinner label="Fetching real-time availability..." />
                    ) : selectedServiceIds.length === 0 ? (
                      <p className="text-sm text-slate-500">
                        Select at least one service to view slots.
                      </p>
                    ) : slots.length === 0 ? (
                      <div className="rounded-xl border border-dashed border-slate-300 bg-slate-50 px-4 py-8 text-center text-sm text-slate-500">
                        No open slots on {formatDate(selectedDate)}. Try another date or staff
                        member.
                      </div>
                    ) : (
                      <div className="grid grid-cols-2 gap-2 min-[380px]:grid-cols-3 sm:grid-cols-4 sm:gap-2.5 md:grid-cols-5">
                        {slots.map((slot, idx) => {
                          const startVal = slot.startTime || slot.start;
                          const available = slot.available !== false;
                          const isSelected =
                            selectedSlot &&
                            (selectedSlot.startTime || selectedSlot.start) === startVal &&
                            (selectedSlot.employeeId || '') === (slot.employeeId || '');
                          return (
                            <button
                              key={`${startVal}-${slot.employeeId || idx}`}
                              type="button"
                              disabled={!available}
                              onClick={() => setSelectedSlot(slot)}
                              className={`flex flex-col items-center rounded-lg border px-2 py-2.5 text-xs font-semibold transition ${
                                isSelected
                                  ? 'border-brand-violet bg-brand-violet text-white shadow-sm'
                                  : available
                                  ? 'border-teal-200 bg-teal-50/70 text-teal-800 hover:border-brand-teal hover:bg-teal-100'
                                  : 'cursor-not-allowed border-slate-200 bg-slate-100 text-slate-400 line-through'
                              }`}
                            >
                              <span>{formatTime(startVal)}</span>
                              {slot.employeeName && !selectedEmployeeId && (
                                <span
                                  className={`mt-0.5 max-w-full truncate text-[10px] font-normal ${
                                    isSelected ? 'text-indigo-100' : 'text-teal-700/80'
                                  }`}
                                >
                                  {slot.employeeName}
                                </span>
                              )}
                            </button>
                          );
                        })}
                      </div>
                    )}
                  </div>
                </>
              )}
            </div>

            {/* Summary Sidebar */}
            <div className="lg:col-span-4">
              <div className="card sticky top-24 p-5">
                <h3 className="text-base font-bold text-slate-900">Booking Summary</h3>
                <div className="mt-4 space-y-3 border-b border-slate-100 pb-4 text-sm">
                  <div>
                    <span className="text-slate-500">
                      {selectedServices.length > 1 ? `Services (${selectedServices.length})` : 'Service'}
                    </span>
                    {selectedServices.length === 0 ? (
                      <p className="mt-0.5 font-semibold text-slate-400">None selected</p>
                    ) : (
                      <div className="mt-1.5 space-y-1">
                        {selectedServices.map((svc) => (
                          <div key={svc.id} className="flex justify-between gap-2 text-xs">
                            <span className="truncate font-semibold text-slate-900">
                              {svc.name}{' '}
                              <span className="font-normal text-slate-400">
                                ({formatDuration(svc.durationMinutes)})
                              </span>
                            </span>
                            <span className="shrink-0 text-slate-700">
                              {formatCurrency(svc.price)}
                            </span>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-slate-500">Total Duration</span>
                    <span className="font-medium text-slate-700">
                      {selectedServices.length > 0 ? formatDuration(totalDuration) : '—'}
                    </span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-slate-500">Date</span>
                    <span className="text-slate-700">{formatDate(selectedDate)}</span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-slate-500">Time</span>
                    <span className="font-semibold text-brand-teal-dark">
                      {selectedSlot ? formatTime(selectedSlot.startTime || selectedSlot.start) : '—'}
                    </span>
                  </div>
                  <div className="flex justify-between gap-2">
                    <span className="text-slate-500">Staff</span>
                    <span className="text-slate-700">
                      {selectedSlot?.employeeName ||
                        eligibleEmployees.find((e) => e.id === selectedEmployeeId)?.fullName ||
                        'Any available'}
                    </span>
                  </div>
                </div>

                <div className="mt-4 flex items-center justify-between">
                  <span className="text-sm font-semibold text-slate-700">Total Price</span>
                  <span className="text-xl font-extrabold text-brand-indigo">
                    {selectedServices.length > 0 ? formatCurrency(totalPrice) : '—'}
                  </span>
                </div>

                <div className="mt-4">
                  <label className="mb-1 block text-xs font-medium text-slate-600">
                    Notes for shop (optional)
                  </label>
                  <textarea
                    rows={2}
                    value={customerNotes}
                    onChange={(e) => setCustomerNotes(e.target.value)}
                    placeholder="Any special requests..."
                    className="input-field resize-none text-xs"
                  />
                </div>

                <Button
                  className="mt-5 w-full"
                  size="lg"
                  disabled={!selectedSlot || selectedServiceIds.length === 0}
                  loading={bookingLoading}
                  onClick={handleBook}
                  icon={Calendar}
                >
                  {isAuthenticated ? 'Confirm Booking' : 'Sign in to Book'}
                </Button>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'services' && (
          services.length === 0 ? (
            <EmptyState icon={Briefcase} title="No services listed yet" />
          ) : (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
              {services.map((svc) => (
                <div key={svc.id} className="card flex items-start justify-between gap-4 p-5">
                  <div>
                    <h3 className="text-base font-bold text-slate-900">{svc.name}</h3>
                    {svc.description && (
                      <p className="mt-1 text-sm text-slate-600">{svc.description}</p>
                    )}
                    <p className="mt-2 inline-flex items-center gap-1 text-xs font-medium text-slate-500">
                      <Clock className="h-3.5 w-3.5" /> {formatDuration(svc.durationMinutes)}
                    </p>
                  </div>
                  <div className="text-right">
                    <p className="text-lg font-extrabold text-brand-indigo">
                      {formatCurrency(svc.price)}
                    </p>
                    <Button
                      size="sm"
                      className="mt-2"
                      onClick={() => {
                        setSelectedServiceIds((prev) =>
                          prev.includes(svc.id) ? prev : [...prev, svc.id].slice(0, 10)
                        );
                        setSelectedEmployeeId('');
                        setActiveTab('book');
                      }}
                    >
                      Book
                    </Button>
                  </div>
                </div>
              ))}
            </div>
          )
        )}

        {activeTab === 'staff' && (
          employees.length === 0 ? (
            <EmptyState icon={Users} title="No staff profiles listed yet" />
          ) : (
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {employees.map((emp) => (
                <div key={emp.id} className="card p-5">
                  <div className="flex items-center gap-3">
                    {emp.avatarUrl ? (
                      <img
                        src={resolveAssetUrl(emp.avatarUrl)}
                        alt={emp.fullName}
                        className="h-12 w-12 rounded-full object-cover"
                      />
                    ) : (
                      <div className="flex h-12 w-12 items-center justify-center rounded-full bg-indigo-50 text-brand-indigo">
                        <User className="h-6 w-6" />
                      </div>
                    )}
                    <div>
                      <h3 className="text-sm font-bold text-slate-900">{emp.fullName}</h3>
                      <p className="text-xs text-slate-500">{emp.title || 'Specialist'}</p>
                    </div>
                  </div>
                  {emp.services && emp.services.length > 0 && (
                    <div className="mt-3 flex flex-wrap gap-1.5">
                      {emp.services.map((s) => (
                        <span
                          key={s.serviceId}
                          className="rounded-full bg-slate-100 px-2.5 py-0.5 text-[11px] font-medium text-slate-600"
                        >
                          {s.serviceName}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
              ))}
            </div>
          )
        )}

        {activeTab === 'reviews' && (
          reviews.length === 0 ? (
            <EmptyState
              title="No reviews yet"
              description="Be the first to review after completing an appointment."
            />
          ) : (
            <div className="space-y-4">
              {reviews.map((rev) => (
                <div key={rev.id} className="card p-5">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <p className="text-sm font-bold text-slate-900">
                        {rev.customerName || 'Verified Customer'}
                      </p>
                      <p className="text-xs text-slate-400">{formatDate(rev.createdAt)}</p>
                    </div>
                    <RatingStars rating={rev.rating} />
                  </div>
                  {rev.comment && <p className="mt-3 text-sm text-slate-700">{rev.comment}</p>}
                  {rev.ownerReply && (
                    <div className="mt-3 rounded-lg border-l-4 border-brand-violet bg-indigo-50/50 p-3">
                      <p className="text-xs font-bold text-brand-indigo">Owner Reply</p>
                      <p className="mt-1 text-xs text-slate-700">{rev.ownerReply}</p>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )
        )}
      </div>

      <ComplaintModal
        isOpen={complaintOpen}
        onClose={() => setComplaintOpen(false)}
        shopId={shop.id}
        shopName={shop.name}
        onSuccess={() => toast.success('Report submitted for admin review.')}
      />
    </div>
  );
}
