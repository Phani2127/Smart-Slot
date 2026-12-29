import { useCallback, useEffect, useState } from 'react';

/**
 * Requests browser geolocation on mount (optional).
 * Exposes status: 'idle' | 'loading' | 'granted' | 'denied' | 'unsupported' | 'error'.
 */
export function useGeolocation({ autoRequest = true } = {}) {
  const [coords, setCoords] = useState(null);
  const [status, setStatus] = useState(() =>
    typeof navigator !== 'undefined' && navigator.geolocation ? 'idle' : 'unsupported'
  );
  const [error, setError] = useState(null);

  const requestLocation = useCallback(() => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setStatus('unsupported');
      setError('Geolocation is not supported by your browser.');
      return;
    }

    setStatus('loading');
    setError(null);

    navigator.geolocation.getCurrentPosition(
      (position) => {
        setCoords({
          lat: Number(position.coords.latitude.toFixed(6)),
          lng: Number(position.coords.longitude.toFixed(6)),
        });
        setStatus('granted');
      },
      (geoErr) => {
        if (geoErr.code === geoErr.PERMISSION_DENIED) {
          setStatus('denied');
          setError('Location access was denied. Use area, city, or pincode search instead.');
        } else {
          setStatus('error');
          setError('Unable to determine your location. Use area, city, or pincode search.');
        }
        setCoords(null);
      },
      {
        enableHighAccuracy: false,
        timeout: 8000,
        maximumAge: 300000,
      }
    );
  }, []);

  useEffect(() => {
    if (autoRequest && status === 'idle') {
      requestLocation();
    }
  }, [autoRequest, status, requestLocation]);

  return { coords, status, error, requestLocation };
}
