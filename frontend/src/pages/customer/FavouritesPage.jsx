import React, { useEffect } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Link } from 'react-router-dom';
import { Heart, Compass } from 'lucide-react';
import { fetchFavourites } from '../../features/favourites/favouritesSlice';
import ShopCard from '../../components/shop/ShopCard';
import { ShopCardSkeleton } from '../../components/common/LoadingSkeleton';
import ErrorBanner from '../../components/common/ErrorBanner';
import EmptyState from '../../components/common/EmptyState';

export default function FavouritesPage() {
  const dispatch = useDispatch();
  const { items, loading, error } = useSelector((state) => state.favourites);

  useEffect(() => {
    dispatch(fetchFavourites());
  }, [dispatch]);

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <div className="inline-flex items-center gap-1.5 rounded-full border border-rose-200 bg-rose-50 px-3 py-1 text-xs font-semibold text-rose-600">
            <Heart className="h-3.5 w-3.5 fill-rose-500" />
            Quick Access
          </div>
          <h1 className="mt-2 text-2xl font-extrabold text-slate-900 sm:text-3xl">
            Saved Shops
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Your favourite salons, spas, clinics, and service providers in one place.
          </p>
        </div>

        <Link to="/" className="btn-secondary inline-flex items-center gap-2 text-sm">
          <Compass className="h-4 w-4 text-brand-violet" />
          Discover More Shops
        </Link>
      </div>

      <ErrorBanner message={error} onRetry={() => dispatch(fetchFavourites())} />

      {loading ? (
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3].map((n) => (
            <ShopCardSkeleton key={n} />
          ))}
        </div>
      ) : items.length === 0 ? (
        <EmptyState
          icon={Heart}
          title="No saved shops yet"
          description="Tap the heart icon on any salon, spa, or shop in Discover to keep it here for quick booking."
          action={
            <Link to="/" className="btn-primary">
              Browse Shops
            </Link>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {items.map((shop) => (
            <ShopCard key={shop.id} shop={shop} />
          ))}
        </div>
      )}
    </div>
  );
}
