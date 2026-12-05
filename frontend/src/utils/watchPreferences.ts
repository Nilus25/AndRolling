import type { UserSubscription } from '../types/api';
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

export function loadGuestSubscriptions(fallbackRegion = 'ES'): UserSubscription[] {
  try {
    const raw = localStorage.getItem(STORAGE_SUBSCRIPTIONS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as unknown;
    if (!Array.isArray(parsed)) return [];
    const out: UserSubscription[] = [];
    const seen = new Set<string>();
    for (const entry of parsed) {
      if (typeof entry === 'number' && Number.isInteger(entry) && entry > 0) {
        const key = `${entry}:${fallbackRegion}`;
        if (!seen.has(key)) {
          seen.add(key);
          out.push({ providerId: entry, regionCode: fallbackRegion });
        }
      } else if (
        entry &&
        typeof entry === 'object' &&
        typeof (entry as UserSubscription).providerId === 'number' &&
        Number.isInteger((entry as UserSubscription).providerId) &&
        (entry as UserSubscription).providerId > 0 &&
        typeof (entry as UserSubscription).regionCode === 'string' &&
        /^[A-Z]{2}$/.test((entry as UserSubscription).regionCode.trim().toUpperCase())
      ) {
        const providerId = (entry as UserSubscription).providerId;
        const regionCode = (entry as UserSubscription).regionCode.trim().toUpperCase();
        const key = `${providerId}:${regionCode}`;
        if (!seen.has(key)) {
          seen.add(key);
          out.push({
            providerId,
            regionCode,
            ...((entry as UserSubscription).providerName ? { providerName: (entry as UserSubscription).providerName } : {}),
          });
        }
      }
    }
    return out;
  } catch {
    return [];
  }
}

export function saveGuestSubscriptions(subscriptions: UserSubscription[]): void {
  try {
    localStorage.setItem(STORAGE_SUBSCRIPTIONS_KEY, JSON.stringify(subscriptions));
  } catch {
    // Ignore storage quota errors in restricted contexts
  }
}
