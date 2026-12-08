export function formatRuntime(mins: number): string {
  if (mins < 60) {
    return `${mins}m`;
  }
  const hours = Math.floor(mins / 60);
  const remainder = mins % 60;
  return remainder === 0 ? `${hours}h` : `${hours}h ${remainder}m`;
}

export function formatVotes(votes: number): string {
  if (votes >= 1_000_000) {
    return `${(votes / 1_000_000).toFixed(1)}M`;
  }
  if (votes >= 1_000) {
    return `${(votes / 1_000).toFixed(votes >= 100_000 ? 0 : 1)}k`;
  }
  return String(votes);
}

export function sanitizeExternalUrl(rawUrl: string | null | undefined): string | null {
  if (!rawUrl || !rawUrl.trim()) {
    return null;
  }
  try {
    const parsed = new URL(rawUrl.trim());
    if (parsed.protocol === 'https:' || parsed.protocol === 'http:') {
      return parsed.toString();
    }
    return null;
  } catch {
    return null;
  }
}

export function isEpisodicMediaType(mediaType: string | null | undefined): boolean {
  if (!mediaType) return false;
  const normalized = mediaType.trim().toLowerCase();
  return (
    normalized === 'tv series' ||
    normalized === 'tv mini series' ||
    normalized === 'tv_series' ||
    normalized === 'tv_mini_series'
  );
}

function resolveIntlDisplayLocale(locale: string): string {
  return locale === 'ca' ? 'ca-ES' : 'en-US';
}

const displayNamesCache = new Map<string, Intl.DisplayNames | null>();

function getDisplayNames(
  locale: string,
  type: 'region' | 'language',
): Intl.DisplayNames | null {
  const intlLocale = resolveIntlDisplayLocale(locale);
  const key = `${intlLocale}:${type}`;
  if (displayNamesCache.has(key)) {
    return displayNamesCache.get(key) ?? null;
  }
  if (typeof Intl === 'undefined' || typeof Intl.DisplayNames !== 'function') {
    displayNamesCache.set(key, null);
    return null;
  }
  try {
    const instance = new Intl.DisplayNames([intlLocale], { type });
    displayNamesCache.set(key, instance);
    return instance;
  } catch {
    displayNamesCache.set(key, null);
    return null;
  }
}

export function formatCountryName(code: string | null | undefined, locale = 'en'): string | null {
  if (!code) return null;
  const normalized = code.trim().toUpperCase();
  if (!/^[A-Z]{2}$/.test(normalized)) return null;
  try {
    const displayNames = getDisplayNames(locale, 'region');
    if (!displayNames) return null;
    const resolved = displayNames.of(normalized);
    if (!resolved || resolved.toUpperCase() === normalized) {
      return null;
    }
    return resolved;
  } catch {
    return null;
  }
}

export function formatLanguageName(code: string | null | undefined, locale = 'en'): string | null {
  if (!code) return null;
  const normalized = code.trim().toLowerCase();
  if (!/^[a-z]{2,3}$/.test(normalized)) return null;
  try {
    const displayNames = getDisplayNames(locale, 'language');
    if (!displayNames) return null;
    const resolved = displayNames.of(normalized);
    if (!resolved || resolved.toLowerCase() === normalized) {
      return null;
    }
    return resolved;
  } catch {
    return null;
  }
}
