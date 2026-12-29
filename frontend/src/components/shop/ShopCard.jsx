import React from 'react';
import { Link } from 'react-router-dom';
import { MapPin, Navigation, Store } from 'lucide-react';
import RatingStars from '../common/RatingStars';
import FavouriteButton from './FavouriteButton';
import { resolveAssetUrl } from '../../api/axiosInstance';
import { formatCurrency, formatDistance } from '../../utils/currency';
import { buildDirectionsUrl } from '../../utils/directions';

export default function ShopCard({ shop, userCoords = null, rangeLimitMeters = null }) {
  const imageUrl = resolveAssetUrl(shop.primaryImageUrl);
  const distanceLabel = formatDistance(shop.distanceMeters);
  const directionsUrl = buildDirectionsUrl(shop, userCoords);
  const isOutOfRange =
    rangeLimitMeters !== null &&
    shop.distanceMeters !== null &&
    shop.distanceMeters !== undefined &&
    Number(shop.distanceMeters) > Number(rangeLimitMeters);

  return (
    <Link
      to={`/shops/${shop.id}`}
      state={
        isOutOfRange
          ? { fromRange: { distanceMeters: shop.distanceMeters, radiusMeters: rangeLimitMeters } }
          : undefined
      }
      className="card group flex flex-col overflow-hidden transition-all duration-200 hover:-translate-y-0.5 hover:border-indigo-200 hover:shadow-card-hover"
    >
      <div className="relative h-44 w-full overflow-hidden bg-gradient-to-br from-brand-indigo/10 via-brand-violet/10 to-brand-teal/15">
        {imageUrl ? (
          <img
            src={imageUrl}
            alt={shop.name}
            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
            loading="lazy"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center">
            <Store className="h-12 w-12 text-brand-indigo/30" />
          </div>
        )}

        <div className="absolute left-3 top-3 flex flex-wrap gap-1.5">
          {shop.categoryName && (
            <span className="rounded-full bg-white/95 px-2.5 py-0.5 text-[11px] font-semibold text-brand-indigo shadow-sm backdrop-blur">
              {shop.categoryName}
            </span>
          )}
        </div>

        <div className="absolute right-3 top-3">
          <FavouriteButton shop={shop} variant="icon" />
        </div>

        {distanceLabel && (
          <span className="absolute bottom-3 right-3 inline-flex items-center gap-1 rounded-full bg-slate-900/75 px-2.5 py-0.5 text-[11px] font-medium text-white backdrop-blur">
            <Navigation className="h-3 w-3 text-brand-teal" />
            {distanceLabel}
          </span>
        )}
      </div>

      <div className="flex flex-1 flex-col p-4">
        <div className="flex items-start justify-between gap-2">
          <h3 className="line-clamp-1 text-base font-bold text-slate-900 group-hover:text-brand-violet">
            {shop.name}
          </h3>
          <RatingStars rating={shop.avgRating} count={shop.reviewCount} />
        </div>

        <p className="mt-1.5 flex items-center gap-1.5 text-xs text-slate-500">
          <MapPin className="h-3.5 w-3.5 shrink-0 text-slate-400" />
          <span className="truncate">
            {[shop.area, shop.city].filter(Boolean).join(', ') || shop.addressLine}
          </span>
        </p>

        {isOutOfRange && (
          <p className="mt-1.5 inline-flex w-fit items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-700 dark:bg-amber-900/30 dark:text-amber-300">
            Outside {formatDistance(rangeLimitMeters)} range · Bookable
          </p>
        )}

        {shop.description && (
          <p className="mt-2 line-clamp-2 text-xs text-slate-600">{shop.description}</p>
        )}

        <div className="mt-auto flex items-center justify-between border-t border-slate-100 pt-3.5">
          <div>
            {shop.minPrice !== null && shop.minPrice !== undefined ? (
              <p className="text-xs text-slate-500">
                From{' '}
                <span className="text-sm font-bold text-slate-900">
                  {formatCurrency(shop.minPrice)}
                </span>
              </p>
            ) : (
              <p className="text-xs font-medium text-brand-teal-dark">View services</p>
            )}
          </div>
          <div className="flex items-center gap-1.5">
            {directionsUrl && (
              <button
                type="button"
                onClick={(e) => {
                  e.preventDefault();
                  e.stopPropagation();
                  window.open(directionsUrl, '_blank', 'noopener,noreferrer');
                }}
                title="Open route in Google Maps"
                className="inline-flex items-center gap-1 rounded-lg border border-brand-border bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-600 transition hover:border-teal-300 hover:bg-teal-50 hover:text-brand-teal-dark"
              >
                <Navigation className="h-3 w-3" />
                Route
              </button>
            )}
            <span className="rounded-lg bg-indigo-50 px-3 py-1.5 text-xs font-semibold text-brand-violet transition group-hover:bg-brand-violet group-hover:text-white">
              Book Slot
            </span>
          </div>
        </div>
      </div>
    </Link>
  );
}
