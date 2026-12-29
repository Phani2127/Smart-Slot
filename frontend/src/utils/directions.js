/**
 * Builds a Google Maps turn-by-turn directions URL without requiring any API key.
 * Customer origin coordinates stay strictly client-side and are never sent to SmartSlot's backend.
 */
export function buildDirectionsUrl(shop, originCoords = null) {
  if (!shop) return null;

  const hasDestCoords =
    shop.latitude !== null &&
    shop.latitude !== undefined &&
    shop.longitude !== null &&
    shop.longitude !== undefined;

  const destination = hasDestCoords
    ? `${shop.latitude},${shop.longitude}`
    : [shop.name, shop.addressLine, shop.area, shop.city, shop.state, shop.postalCode]
        .filter(Boolean)
        .join(', ');

  if (!destination) return null;

  const params = new URLSearchParams({
    api: '1',
    destination,
  });

  if (
    originCoords &&
    originCoords.lat !== null &&
    originCoords.lat !== undefined &&
    originCoords.lng !== null &&
    originCoords.lng !== undefined
  ) {
    params.set('origin', `${originCoords.lat},${originCoords.lng}`);
  }

  return `https://www.google.com/maps/dir/?${params.toString()}`;
}
