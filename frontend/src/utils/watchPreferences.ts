import { STORAGE_SUBSCRIPTIONS_KEY, STORAGE_WATCH_REGION_KEY } from './constants';

export const SUPPORTED_WATCH_REGIONS = [
  'ES',
  'US',
  'GB',
  'CA',
  'FR',
  'DE',
  'IT',
  'PT',
  'MX',
  'AR',
] as const;

export const DEFAULT_FALLBACK_REGION = 'ES';

export function detectBrowserWatchRegion(): string {
  if (typeof navigator === 'undefined') {
    return DEFAULT_FALLBACK_REGION;
  }
  const candidates =
    Array.isArray(navigator.languages) && navigator.languages.length > 0
      ? navigator.languages
      : navigator.language
        ? [navigator.language]
        : [];

  for (const locale of candidates) {
    const parts = locale.split(/[-_]/);
    if (parts.length >= 2) {
      const region = parts[1].toUpperCase();
      if ((SUPPORTED_WATCH_REGIONS as readonly string[]).includes(region)) {
        return region;
      }
    }
  }
  return DEFAULT_FALLBACK_REGION;
}

export function loadGuestWatchRegion(): string | null {
  try {
    const raw = localStorage.getItem(STORAGE_WATCH_REGION_KEY);
    if (!raw) return null;
    const upper = raw.trim().toUpperCase();
    return /^[A-Z]{2}$/.test(upper) ? upper : null;
  } catch {
    return null;
  }
}

export function saveGuestWatchRegion(region: string | null): void {
  try {
    if (!region) {
      localStorage.removeItem(STORAGE_WATCH_REGION_KEY);
    } else {
      localStorage.setItem(STORAGE_WATCH_REGION_KEY, region.trim().toUpperCase());
    }
  } catch {
    // Ignore storage quota errors in restricted contexts
  }
}

export function loadGuestSubscriptions(): number[] {
  try {
    const raw = localStorage.getItem(STORAGE_SUBSCRIPTIONS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as unknown;
    if (!Array.isArray(parsed)) return [];
    return parsed.filter((id): id is number => typeof id === 'number' && Number.isInteger(id) && id > 0);
  } catch {
    return [];
  }
}

export function saveGuestSubscriptions(providerIds: number[]): void {
  try {
    localStorage.setItem(STORAGE_SUBSCRIPTIONS_KEY, JSON.stringify(providerIds));
  } catch {
    // Ignore storage quota errors in restricted contexts
  }
}
