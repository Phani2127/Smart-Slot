import React, { Suspense, lazy, useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import {
  LayoutGrid,
  LocateFixed,
  Map as MapIcon,
  MapPin,
  Search,
  SlidersHorizontal,
  Store,
  X,
} from 'lucide-react';
import { fetchCategories, fetchPublicShops } from '../../features/shops/shopsSlice';
import { useGeolocation } from '../../hooks/useGeolocation';
import { useDebounce } from '../../hooks/useDebounce';
import ShopCard from '../../components/shop/ShopCard';
import { ShopCardSkeleton } from '../../components/common/LoadingSkeleton';
import ErrorBanner from '../../components/common/ErrorBanner';
import EmptyState from '../../components/common/EmptyState';
import Pagination from '../../components/common/Pagination';
import Button from '../../components/common/Button';
import Spinner from '../../components/common/Spinner';

const NearbyMapView = lazy(() => import('../../components/shop/NearbyMapView'));

const RADIUS_OPTIONS = [
  { value: 1000, label: 'Within 1 km' },
  { value: 3000, label: 'Within 3 km' },
  { value: 5000, label: 'Within 5 km' },
  { value: 10000, label: 'Within 10 km' },
  { value: 25000, label: 'Within 25 km' },
  { value: 50000, label: 'Within 50 km' },
];

function formatRangeLabel(meters) {
  return meters >= 1000 ? `${meters / 1000} km` : `${meters} m`;
}

export default function DiscoveryPage() {
  const dispatch = useDispatch();
  const { categories, items, page, totalElements, totalPages, loading, error, searchMode } =
    useSelector((state) => state.shops);
  const { coords, status: geoStatus, error: geoError, requestLocation } = useGeolocation({
    autoRequest: true,
  });

  const [query, setQuery] = useState('');
  const [area, setArea] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [minRating, setMinRating] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const [radiusMeters, setRadiusMeters] = useState(5000);
  const [useNearby, setUseNearby] = useState(true);
  const [includeOutOfRange, setIncludeOutOfRange] = useState(false);
  const [showFilters, setShowFilters] = useState(false);
  const [viewMode, setViewMode] = useState('list');
  const [currentPage, setCurrentPage] = useState(0);

  const debouncedQuery = useDebounce(query, 350);
  const debouncedArea = useDebounce(area, 350);
  const debouncedMaxPrice = useDebounce(maxPrice, 350);

  useEffect(() => {
    dispatch(fetchCategories());
  }, [dispatch]);

  const effectiveNearby = useNearby && geoStatus === 'granted' && Boolean(coords) && !debouncedArea.trim();
  const waitingForGeo = useNearby && !debouncedArea.trim() && (geoStatus === 'idle' || geoStatus === 'loading');

  useEffect(() => {
    // Wait until geolocation resolves (idle -> loading -> granted/denied) before firing
    // so we never issue an unfiltered "search" request that races with "nearby"
    if (waitingForGeo) {
      return;
    }

    if (effectiveNearby) {
      dispatch(
        fetchPublicShops({
          mode: 'nearby',
          params: {
            lat: coords.lat,
            lng: coords.lng,
            radiusMeters,
            anyDistance: includeOutOfRange ? true : undefined,
            categoryId: categoryId || undefined,
            minRating: minRating || undefined,
            maxPrice: debouncedMaxPrice || undefined,
            q: debouncedQuery.trim() || undefined,
            page: currentPage,
            size: 12,
          },
        })
      );
    } else {
      dispatch(
        fetchPublicShops({
          mode: 'search',
          params: {
            categoryId: categoryId || undefined,
            minRating: minRating || undefined,
            maxPrice: debouncedMaxPrice || undefined,
            area: debouncedArea.trim() || undefined,
            q: debouncedQuery.trim() || undefined,
            page: currentPage,
            size: 12,
          },
        })
      );
    }
  }, [
    dispatch,
    waitingForGeo,
    useNearby,
    geoStatus,
    effectiveNearby,
    coords,
    radiusMeters,
    includeOutOfRange,
    categoryId,
    minRating,
    debouncedMaxPrice,
    debouncedArea,
    debouncedQuery,
    currentPage,
  ]);

  const resetFilters = () => {
    setQuery('');
    setArea('');
    setCategoryId('');
    setMinRating('');
    setMaxPrice('');
    setRadiusMeters(5000);
    setIncludeOutOfRange(false);
    setCurrentPage(0);
  };

  const showAllShopsAnyDistance = () => {
    setUseNearby(true);
    setIncludeOutOfRange(true);
    setArea('');
    setCurrentPage(0);
  };

  const showShopsWithinRange = () => {
    setUseNearby(true);
    setIncludeOutOfRange(false);
    setArea('');
    setCurrentPage(0);
  };

  const hasActiveFilters = Boolean(query || area || categoryId || minRating || maxPrice);

  return (
    <div>
      {/* Hero Discovery Header */}
      <section className="relative overflow-hidden bg-brand-indigo text-white">
        <div className="pointer-events-none absolute -right-24 -top-24 h-80 w-80 rounded-full bg-brand-violet/35 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-24 left-12 h-64 w-64 rounded-full bg-brand-teal/20 blur-3xl" />

        <div className="relative mx-auto max-w-7xl px-4 py-12 sm:px-6 sm:py-16 lg:px-8">
          <div className="max-w-2xl">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-white/10 px-3 py-1 text-xs font-semibold text-indigo-100 backdrop-blur">
              <span className="h-2 w-2 rounded-full bg-brand-coral" />
              Live slot availability near you
            </span>
            <h1 className="mt-4 text-3xl font-extrabold tracking-tight sm:text-4xl lg:text-5xl">
              Discover &amp; book local appointments instantly
            </h1>
            <p className="mt-3 text-base text-indigo-100/90 sm:text-lg">
              Salons, barbershops, clinics, spas, and more — pick your service, staff, and exact
              time slot without waiting on calls.
            </p>
          </div>

          {/* Search bar */}
          <div className="mt-8 rounded-2xl border border-white/15 bg-white p-2 shadow-xl">
            <div className="grid grid-cols-1 gap-2 md:grid-cols-12">
              <div className="relative md:col-span-5">
                <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  type="text"
                  value={query}
                  onChange={(e) => {
                    setQuery(e.target.value);
                    setCurrentPage(0);
                  }}
                  placeholder="Search shops or services..."
                  className="w-full rounded-xl bg-slate-50 py-3 pl-10 pr-4 text-sm text-slate-900 placeholder-slate-400 focus:bg-white focus:outline-none focus:ring-2 focus:ring-brand-violet/30"
                />
              </div>

              <div className="relative md:col-span-4">
                <MapPin className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  type="text"
                  value={area}
                  onChange={(e) => {
                    setArea(e.target.value);
                    setCurrentPage(0);
                    if (e.target.value.trim()) setUseNearby(false);
                  }}
                  placeholder="Area, city, or pincode"
                  className="w-full rounded-xl bg-slate-50 py-3 pl-10 pr-4 text-sm text-slate-900 placeholder-slate-400 focus:bg-white focus:outline-none focus:ring-2 focus:ring-brand-violet/30"
                />
              </div>

              <div className="flex gap-2 md:col-span-3">
                <button
                  type="button"
                  onClick={() => {
                    setArea('');
                    setUseNearby(true);
                    setCurrentPage(0);
                    requestLocation();
                  }}
                  title="Use my current location"
                  className={`inline-flex items-center justify-center rounded-xl border px-3 text-sm font-medium transition ${
                    effectiveNearby
                      ? 'border-teal-300 bg-teal-50 text-brand-teal-dark'
                      : 'border-brand-border bg-slate-50 text-slate-600 hover:bg-slate-100'
                  }`}
                >
                  <LocateFixed className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => setShowFilters((p) => !p)}
                  className="btn-primary flex-1 rounded-xl"
                >
                  <SlidersHorizontal className="h-4 w-4" />
                  Filters
                </button>
              </div>
            </div>
          </div>

          {/* Geolocation status hint */}
          <div className="mt-3 flex flex-wrap items-center gap-3 text-xs text-indigo-100">
            {geoStatus === 'loading' && <span>Detecting your location...</span>}
            {effectiveNearby && !includeOutOfRange && (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-brand-teal/20 px-2.5 py-0.5 font-medium text-teal-100">
                <LocateFixed className="h-3 w-3" /> Showing shops within{' '}
                {formatRangeLabel(radiusMeters)} of you
              </span>
            )}
            {effectiveNearby && includeOutOfRange && (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-white/15 px-2.5 py-0.5 font-medium text-indigo-50">
                <LocateFixed className="h-3 w-3 text-brand-teal" /> Showing all shops (including
                outside your {formatRangeLabel(radiusMeters)} range)
              </span>
            )}
            {(geoStatus === 'denied' || geoStatus === 'error' || geoStatus === 'unsupported') && (
              <span className="text-indigo-200">{geoError}</span>
            )}
          </div>
        </div>
      </section>

      <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
        {/* Category Pills */}
        {categories.length > 0 && (
          <div className="mb-6 flex items-center gap-2 overflow-x-auto pb-2">
            <button
              type="button"
              onClick={() => {
                setCategoryId('');
                setCurrentPage(0);
              }}
              className={`shrink-0 rounded-full border px-4 py-1.5 text-xs font-semibold transition ${
                categoryId === ''
                  ? 'border-brand-indigo bg-brand-indigo text-white shadow-sm'
                  : 'border-brand-border bg-white text-slate-600 hover:border-indigo-200 hover:text-brand-indigo'
              }`}
            >
              All Categories
            </button>
            {categories
              .filter((c) => c.active !== false)
              .map((cat) => (
                <button
                  key={cat.id}
                  type="button"
                  onClick={() => {
                    setCategoryId(cat.id);
                    setCurrentPage(0);
                  }}
                  className={`shrink-0 rounded-full border px-4 py-1.5 text-xs font-semibold transition ${
                    categoryId === cat.id
                      ? 'border-brand-violet bg-brand-violet text-white shadow-sm'
                      : 'border-brand-border bg-white text-slate-600 hover:border-indigo-200 hover:text-brand-violet'
                  }`}
                >
                  {cat.name}
                </button>
              ))}
          </div>
        )}

        {/* Expandable Filter Panel */}
        {showFilters && (
          <div className="card mb-6 p-4 sm:p-5">
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <div>
                <label className="mb-1.5 block text-xs font-semibold text-slate-600">
                  Minimum Rating
                </label>
                <select
                  value={minRating}
                  onChange={(e) => {
                    setMinRating(e.target.value);
                    setCurrentPage(0);
                  }}
                  className="input-field py-2"
                >
                  <option value="">Any rating</option>
                  <option value="4.5">4.5+ stars</option>
                  <option value="4">4.0+ stars</option>
                  <option value="3.5">3.5+ stars</option>
                  <option value="3">3.0+ stars</option>
                </select>
              </div>
              <div>
                <label className="mb-1.5 block text-xs font-semibold text-slate-600">
                  Max Starting Price
                </label>
                <input
                  type="number"
                  min="0"
                  placeholder="e.g. 1000"
                  value={maxPrice}
                  onChange={(e) => {
                    setMaxPrice(e.target.value);
                    setCurrentPage(0);
                  }}
                  className="input-field py-2"
                />
              </div>
              <div>
                <label className="mb-1.5 block text-xs font-semibold text-slate-600">
                  Search Radius
                </label>
                <select
                  value={includeOutOfRange ? 'any' : radiusMeters}
                  disabled={!coords}
                  onChange={(e) => {
                    const val = e.target.value;
                    if (val === 'any') {
                      setIncludeOutOfRange(true);
                    } else {
                      setRadiusMeters(Number(val));
                      setIncludeOutOfRange(false);
                    }
                    setUseNearby(true);
                    setArea('');
                    setCurrentPage(0);
                  }}
                  className="input-field py-2"
                >
                  {RADIUS_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                  <option value="any">Any distance (All shops)</option>
                </select>
              </div>
              <div className="flex items-end">
                <Button
                  variant="secondary"
                  onClick={resetFilters}
                  disabled={!hasActiveFilters}
                  className="w-full"
                  icon={X}
                >
                  Reset Filters
                </Button>
              </div>
            </div>
          </div>
        )}

        {/* Results header */}
        <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-lg font-bold text-slate-900">
              {searchMode === 'nearby'
                ? includeOutOfRange
                  ? 'All Shops (Any Distance)'
                  : 'Shops Near You'
                : 'Explore Shops'}
            </h2>
            {!loading && (
              <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-slate-500">
                <span>
                  {totalElements} {totalElements === 1 ? 'shop' : 'shops'} found
                </span>
                {effectiveNearby && !includeOutOfRange && (
                  <>
                    <span>•</span>
                    <button
                      type="button"
                      onClick={showAllShopsAnyDistance}
                      className="font-semibold text-brand-violet hover:text-brand-indigo hover:underline"
                    >
                      Include shops outside your {formatRangeLabel(radiusMeters)} range
                    </button>
                  </>
                )}
              </div>
            )}
          </div>
          <div className="flex flex-wrap items-center gap-3">
            {geoStatus === 'granted' && coords && !debouncedArea.trim() && (
              <div className="inline-flex rounded-lg border border-brand-border bg-white p-0.5 text-xs font-semibold">
                <button
                  type="button"
                  onClick={showShopsWithinRange}
                  className={`rounded-md px-2.5 py-1 transition ${
                    useNearby && !includeOutOfRange
                      ? 'bg-brand-indigo text-white'
                      : 'text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  Near Me ({formatRangeLabel(radiusMeters)})
                </button>
                <button
                  type="button"
                  onClick={showAllShopsAnyDistance}
                  className={`rounded-md px-2.5 py-1 transition ${
                    useNearby && includeOutOfRange
                      ? 'bg-brand-indigo text-white'
                      : 'text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  All Shops
                </button>
              </div>
            )}
            {hasActiveFilters && (
              <button
                type="button"
                onClick={resetFilters}
                className="text-xs font-semibold text-brand-violet hover:text-brand-indigo"
              >
                Clear all filters
              </button>
            )}
            <div className="inline-flex rounded-lg border border-brand-border bg-white p-0.5 text-xs font-semibold">
              <button
                type="button"
                onClick={() => setViewMode('list')}
                className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 transition ${
                  viewMode === 'list' ? 'bg-brand-violet text-white' : 'text-slate-600 hover:bg-slate-50'
                }`}
              >
                <LayoutGrid className="h-3.5 w-3.5" /> List
              </button>
              <button
                type="button"
                onClick={() => setViewMode('map')}
                className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 transition ${
                  viewMode === 'map' ? 'bg-brand-violet text-white' : 'text-slate-600 hover:bg-slate-50'
                }`}
              >
                <MapIcon className="h-3.5 w-3.5" /> Map
              </button>
            </div>
          </div>
        </div>

        <ErrorBanner
          message={error}
          onRetry={() =>
            dispatch(
              fetchPublicShops({
                mode: effectiveNearby ? 'nearby' : 'search',
                params: effectiveNearby
                  ? {
                      lat: coords.lat,
                      lng: coords.lng,
                      radiusMeters,
                      anyDistance: includeOutOfRange ? true : undefined,
                      categoryId: categoryId || undefined,
                      minRating: minRating || undefined,
                      maxPrice: debouncedMaxPrice || undefined,
                      q: debouncedQuery.trim() || undefined,
                      page: currentPage,
                      size: 12,
                    }
                  : {
                      categoryId: categoryId || undefined,
                      minRating: minRating || undefined,
                      maxPrice: debouncedMaxPrice || undefined,
                      area: debouncedArea.trim() || undefined,
                      q: debouncedQuery.trim() || undefined,
                      page: currentPage,
                      size: 12,
                    },
              })
            )
          }
          className="mb-6"
        />

        {loading || waitingForGeo ? (
          <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
            {Array.from({ length: 8 }).map((_, idx) => (
              <ShopCardSkeleton key={idx} />
            ))}
          </div>
        ) : items.length === 0 ? (
          <EmptyState
            icon={Store}
            title="No shops matched your search"
            description={
              effectiveNearby && !includeOutOfRange
                ? `No shops found within ${formatRangeLabel(radiusMeters)}. You can expand your radius or view all shops outside your range to book any slot.`
                : 'Try adjusting your search keywords, area, or filters to see more approved shops.'
            }
            action={
              <div className="flex flex-wrap items-center justify-center gap-2.5">
                {effectiveNearby && !includeOutOfRange && (
                  <Button variant="primary" onClick={showAllShopsAnyDistance}>
                    Show All Shops (Any Distance)
                  </Button>
                )}
                {hasActiveFilters && (
                  <Button variant="secondary" onClick={resetFilters}>
                    Clear Filters
                  </Button>
                )}
              </div>
            }
          />
        ) : viewMode === 'map' ? (
          <div className="space-y-4">
            <Suspense
              fallback={
                <div className="card flex h-[460px] items-center justify-center">
                  <Spinner size="lg" />
                </div>
              }
            >
              <NearbyMapView
                shops={items}
                userCoords={effectiveNearby ? coords : null}
                radiusMeters={radiusMeters}
                showRadiusCircle={effectiveNearby && !includeOutOfRange}
                rangeLimitMeters={effectiveNearby && includeOutOfRange ? radiusMeters : null}
              />
            </Suspense>
            <Pagination
              page={page}
              totalPages={totalPages}
              totalElements={totalElements}
              onPageChange={(nextPage) => setCurrentPage(nextPage)}
            />
          </div>
        ) : (
          <>
            <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
              {items.map((shop) => (
                <ShopCard
                  key={shop.id}
                  shop={shop}
                  userCoords={effectiveNearby ? coords : null}
                  rangeLimitMeters={effectiveNearby && includeOutOfRange ? radiusMeters : null}
                />
              ))}
            </div>
            <Pagination
              page={page}
              totalPages={totalPages}
              totalElements={totalElements}
              onPageChange={(nextPage) => {
                setCurrentPage(nextPage);
                window.scrollTo({ top: 0, behavior: 'smooth' });
              }}
            />
          </>
        )}
      </div>
    </div>
  );
}
