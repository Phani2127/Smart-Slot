import React, { useEffect } from 'react';
import { MapContainer, Marker, TileLayer, useMap, useMapEvents } from 'react-leaflet';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';

const pinIcon = L.icon({
  iconUrl: '/brand/smartslot-icon.svg',
  iconSize: [38, 38],
  iconAnchor: [19, 37],
});

function ClickToPlace({ onChange }) {
  useMapEvents({
    click(e) {
      onChange(Number(e.latlng.lat.toFixed(6)), Number(e.latlng.lng.toFixed(6)));
    },
  });
  return null;
}

function SyncCenter({ lat, lng }) {
  const map = useMap();
  useEffect(() => {
    if (Number.isFinite(lat) && Number.isFinite(lng)) {
      map.setView([lat, lng], map.getZoom(), { animate: true });
    }
  }, [lat, lng, map]);
  return null;
}

export default function LocationPickerMap({ latitude, longitude, onChange }) {
  const parsedLat = Number(latitude);
  const parsedLng = Number(longitude);
  const hasCoords =
    latitude !== '' &&
    longitude !== '' &&
    Number.isFinite(parsedLat) &&
    Number.isFinite(parsedLng) &&
    parsedLat >= -90 &&
    parsedLat <= 90 &&
    parsedLng >= -180 &&
    parsedLng <= 180;

  const center = hasCoords ? [parsedLat, parsedLng] : [12.9716, 77.5946];

  return (
    <div className="overflow-hidden rounded-xl border border-brand-border">
      <div className="h-56 w-full">
        <MapContainer center={center} zoom={hasCoords ? 15 : 12} className="h-full w-full z-0">
          <TileLayer
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          <ClickToPlace onChange={onChange} />
          {hasCoords && <SyncCenter lat={parsedLat} lng={parsedLng} />}
          {hasCoords && (
            <Marker
              position={[parsedLat, parsedLng]}
              icon={pinIcon}
              draggable
              eventHandlers={{
                dragend: (e) => {
                  const pos = e.target.getLatLng();
                  onChange(Number(pos.lat.toFixed(6)), Number(pos.lng.toFixed(6)));
                },
              }}
            />
          )}
        </MapContainer>
      </div>
      <div className="bg-slate-50 px-3 py-1.5 text-[11px] text-slate-500">
        Click anywhere on the map or drag the SmartSlot pin to set exact shop coordinates.
      </div>
    </div>
  );
}
