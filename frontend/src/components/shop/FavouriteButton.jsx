import React from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router-dom';
import { Heart } from 'lucide-react';
import { toggleFavourite, selectIsFavourite } from '../../features/favourites/favouritesSlice';
import { useToast } from '../common/ToastContext';

export default function FavouriteButton({ shop, variant = 'icon', className = '' }) {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const toast = useToast();
  const { isAuthenticated, user } = useSelector((state) => state.auth);
  const isSaved = useSelector(selectIsFavourite(shop?.id));

  // Only show save buttons to guests (prompt login) and customers
  if (isAuthenticated && user?.role !== 'CUSTOMER') {
    return null;
  }

  const handleClick = async (e) => {
    e.preventDefault();
    e.stopPropagation();

    if (!isAuthenticated) {
      toast.info('Sign in as a customer to save favourite shops.');
      navigate('/login');
      return;
    }

    const result = await dispatch(toggleFavourite({ shopId: shop.id, shop, wasSaved: isSaved }));
    if (toggleFavourite.fulfilled.match(result)) {
      toast.success(
        result.payload.favourited
          ? `Saved ${shop.name} to favourites.`
          : `Removed ${shop.name} from favourites.`
      );
    } else {
      toast.error(result.payload?.message || 'Could not update saved shops.');
    }
  };

  if (variant === 'pill') {
    return (
      <button
        type="button"
        onClick={handleClick}
        className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-1.5 text-xs font-semibold transition ${
          isSaved
            ? 'border-rose-200 bg-rose-50 text-rose-600 hover:bg-rose-100'
            : 'border-brand-border bg-white text-slate-600 hover:border-rose-200 hover:bg-rose-50 hover:text-rose-600'
        } ${className}`}
        aria-label={isSaved ? 'Remove from favourites' : 'Save to favourites'}
      >
        <Heart className={`h-3.5 w-3.5 ${isSaved ? 'fill-rose-500 text-rose-500' : ''}`} />
        {isSaved ? 'Saved' : 'Add to Favourites'}
      </button>
    );
  }

  return (
    <button
      type="button"
      onClick={handleClick}
      title={isSaved ? 'Remove from favourites' : 'Save to favourites'}
      aria-label={isSaved ? 'Remove from favourites' : 'Save to favourites'}
      className={`flex h-8 w-8 items-center justify-center rounded-full bg-white/95 shadow-sm backdrop-blur transition hover:scale-110 ${
        isSaved ? 'text-rose-500' : 'text-slate-500 hover:text-rose-500'
      } ${className}`}
    >
      <Heart className={`h-4 w-4 ${isSaved ? 'fill-rose-500' : ''}`} />
    </button>
  );
}
