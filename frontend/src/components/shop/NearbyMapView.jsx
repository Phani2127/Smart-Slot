import React, { useEffect } from 'react';
import { Link } from 'react-router-dom';
import { Circle, CircleMarker, MapContainer, Marker, Popup, TileLayer, useMap } from 'react-leaflet';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { Star, Navigation } from 'lucide-react';
import { formatCurrency, formatDistance } from '../../utils/currency';
import { buildDirectionsUrl } from '../../utils/directions';

const shopPinIcon = L.icon({
  iconUrl: '/brand/smartslot-icon.svg',
  iconSize: [36, 36],
  iconAnchor: [18, 35],
  popupAnchor: [0, -32],
});

function RecenterMap({ center, shops, userCoords, fitAll }) {
  const map = useMap();
  useEffect(() => {
    if (fitAll) {
      const points = shops
        .filter((s) => s.latitude != null && s.longitude != null)
        .map((s) => [Number(s.latitude), Number(s.longitude)]);
      if (userCoords) points.push([userCoords.lat, userCoords.lng]);
      if (points.length >= 2) {
        map.fitBounds(points, { padding: [40, 40], maxZoom: 14 });
        return;
      }
      if (points.length === 1) {
        map.setView(points[0], 13, { animate: true });
        return;
      }
    }
    if (center) {
      map.setView(center, map.getZoom(), { animate: true });
    }
  }, [center, shops, userCoords, fitAll, map]);
  return null;
}

export default function NearbyMapView({
  shops,
  userCoords,
  radiusMeters = 1000,
  showRadiusCircle = true,
  rangeLimitMeters = null,
}) {
  const fallbackCenter = shops.length > 0 && shops[0].latitude && shops[0].longitude
    ? [Number(shops[0].latitude), Number(shops[0].longitude)]
    : [12.9716, 77.5946]; // Bengaluru default if no coordinates available yet

  const center = userCoords ? [userCoords.lat, userCoords.lng] : fallbackCenter;

  return (
    <div className="card overflow-hidden">
      <div className="h-[460px] w-full">
        <MapContainer center={center} zoom={radiusMeters <= 1500 ? 15 : radiusMeters <= 5000 ? 13 : 12} className="h-full w-full z-0">
          <TileLayer
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          <RecenterMap
            center={center}
            shops={shops}
            userCoords={userCoords}
            fitAll={!showRadiusCircle}
          />

          {userCoords && (
            <>
              {showRadiusCircle && (
                <Circle
                  center={[userCoords.lat, userCoords.lng]}
                  radius={radiusMeters}
                  pathOptions={{ color: '#4F46E5', fillColor: '#4F46E5', fillOpacity: 0.08, weight: 2 }}
                />
              )}
              <CircleMarker
                center={[userCoords.lat, userCoords.lng]}
                radius={7}
                pathOptions={{ color: '#FFFFFF', weight: 2, fillColor: '#14B8A6', fillOpacity: 1 }}
              >
                <Popup>
                  <div className="text-xs font-semibold text-slate-800">You are here</div>
                </Popup>
              </CircleMarker>
            </>
          )}

          {shops
            .filter((s) => s.latitude != null && s.longitude != null)
            .map((shop) => (
              <Marker
                key={shop.id}
                position={[Number(shop.latitude), Number(shop.longitude)]}
                icon={shopPinIcon}
              >
                <Popup>
                  <div className="min-w-[180px] space-y-1.5 text-xs">
                    <div className="font-bold text-slate-900">{shop.name}</div>
                    <div className="text-slate-500">
                      {shop.categoryName} · {shop.area}
                    </div>
                    {rangeLimitMeters !== null &&
                      shop.distanceMeters != null &&
                      Number(shop.distanceMeters) > Number(rangeLimitMeters) && (
                        <div className="inline-block rounded-full bg-amber-50 px-2 py-0.5 text-[10px] font-medium text-amber-700">
                          Outside {formatDistance(rangeLimitMeters)} range · Bookable
                        </div>
                      )}
                    <div className="flex items-center gap-2 text-slate-700">
                      <span className="inline-flex items-center gap-0.5 font-semibold">
                        <Star className="h-3 w-3 fill-amber-400 text-amber-400" />
                        {Number(shop.avgRating || 0).toFixed(1)}
                      </span>
                      {shop.distanceMeters != null && (
                        <span>
                          {shop.distanceMeters >= 1000
                            ? `${(shop.distanceMeters / 1000).toFixed(1)} km`
                            : `${shop.distanceMeters} m`}
                        </span>
                      )}
                      {shop.minPrice != null && (
                        <span className="font-semibold text-brand-indigo">
                          From {formatCurrency(shop.minPrice)}
                        </span>
                      )}
                    </div>
                    <div className="mt-1.5 flex items-center gap-1.5">
                      <Link
                        to={`/shops/${shop.id}`}
                        state={
                          rangeLimitMeters !== null &&
                          shop.distanceMeters != null &&
                          Number(shop.distanceMeters) > Number(rangeLimitMeters)
                            ? {
                                fromRange: {
                                  distanceMeters: shop.distanceMeters,
                                  radiusMeters: rangeLimitMeters,
                                },
                              }
                            : undefined
                        }
                        className="inline-block rounded-md bg-brand-violet px-2.5 py-1 text-center font-semibold text-white hover:bg-brand-indigo"
                      >
                        View Slots →
                      </Link>
                      <a
                        href={buildDirectionsUrl(shop, userCoords)}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-2 py-1 font-semibold text-slate-700 hover:border-teal-300 hover:bg-teal-50"
                      >
                        <Navigation className="h-3 w-3 text-teal-600" /> Route
                      </a>
                    </div>
                  </div>
                </Popup>
              </Marker>
            ))}
        </MapContainer>
      </div>
    </div>
  );
}
