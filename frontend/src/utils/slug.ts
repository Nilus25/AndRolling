import type { CatalogTypeFilter } from '../types/api';

export type AppLanguage = 'en' | 'ca';

const UUID_PATTERN =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const UUID_LENGTH = 36;
const MAX_SLUG_LENGTH = 80;

export function slugifyText(raw: string | null | undefined, fallback: string): string {
  if (!raw || !raw.trim()) {
    return fallback;
  }
  const slug = raw
    .trim()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, MAX_SLUG_LENGTH)
    .replace(/-+$/g, '');
  return slug || fallback;
}

export function slugifyTitle(title: string | null | undefined, releaseYear?: number | null): string {
  const base = slugifyText(title, 'title');
  if (typeof releaseYear === 'number' && Number.isFinite(releaseYear)) {
    const yearSuffix = `-${Math.trunc(releaseYear)}`;
    return base.endsWith(yearSuffix) ? base : `${base}${yearSuffix}`;
  }
  return base;
}

export function slugifyWatchlist(name: string | null | undefined): string {
  return slugifyText(name, 'watchlist');
}

export function extractUuidSuffix(slugOrId: string | null | undefined): string | null {
  if (!slugOrId) {
    return null;
  }
  const trimmed = decodeUriComponentSafe(slugOrId).trim();
  if (trimmed.length === UUID_LENGTH && UUID_PATTERN.test(trimmed)) {
    return trimmed.toLowerCase();
  }
  if (trimmed.length > UUID_LENGTH + 1 && trimmed[trimmed.length - UUID_LENGTH - 1] === '-') {
    const candidate = trimmed.slice(trimmed.length - UUID_LENGTH);
    if (UUID_PATTERN.test(candidate)) {
      return candidate.toLowerCase();
    }
  }
  return null;
}

export function stripLocalePrefix(pathname: string): { lang: AppLanguage; path: string } {
  const clean = pathname || '/';
  if (clean === '/ca' || clean === '/ca/') {
    return { lang: 'ca', path: '/' };
  }
  if (clean.startsWith('/ca/')) {
    return { lang: 'ca', path: clean.slice(3) || '/' };
  }
  return { lang: 'en', path: clean };
}

export function withLocalePrefix(path: string, lang: AppLanguage): string {
  const normalized = path.startsWith('/') ? path : `/${path}`;
  if (lang === 'ca') {
    return normalized === '/' ? '/ca/' : `/ca${normalized}`;
  }
  return normalized;
}

export function buildTitlePath(options: {
  mediaId: string;
  title?: string | null;
  releaseYear?: number | null;
  lang?: AppLanguage;
}): string {
  const lang = options.lang ?? 'en';
  const cleanId = options.mediaId.trim();
  const segment = options.title
    ? `${slugifyTitle(options.title, options.releaseYear)}-${cleanId}`
    : cleanId;
  return withLocalePrefix(`/title/${segment}`, lang);
}

export function buildWatchlistPath(options: {
  watchlistId: string;
  name?: string | null;
  lang?: AppLanguage;
}): string {
  const lang = options.lang ?? 'en';
  const cleanId = options.watchlistId.trim();
  const isVirtual = cleanId.startsWith('virtual-') || cleanId.startsWith('virtual:');
  const segment =
    isVirtual || !options.name
      ? encodeURIComponent(cleanId)
      : `${slugifyWatchlist(options.name)}-${cleanId}`;
  return withLocalePrefix(`/watchlist/${segment}`, lang);
}

export function buildBrowsePath(options?: {
  query?: string | null;
  type?: CatalogTypeFilter;
  filtersOpen?: boolean;
  lang?: AppLanguage;
}): string {
  const lang = options?.lang ?? 'en';
  const params = new URLSearchParams();
  const query = options?.query?.trim();
  if (query) {
    params.set('q', query);
  }
  if (options?.type && options.type !== 'all') {
    params.set('type', options.type);
  }
  if (options?.filtersOpen) {
    params.set('filters', '1');
  }
  const basePath = withLocalePrefix('/browse', lang);
  const qs = params.toString();
  return qs ? `${basePath}?${qs}` : basePath;
}

export type ParsedAppRoute =
  | { kind: 'home'; lang: AppLanguage }
  | { kind: 'title'; lang: AppLanguage; mediaId: string }
  | { kind: 'watchlist'; lang: AppLanguage; watchlistId: string }
  | {
      kind: 'browse';
      lang: AppLanguage;
      query: string;
      type: CatalogTypeFilter;
      filtersOpen: boolean;
    };

export function parseAppRoute(pathname: string, search = ''): ParsedAppRoute {
  const { lang, path } = stripLocalePrefix(pathname);
  const normalizedPath = path.length > 1 && path.endsWith('/') ? path.slice(0, -1) : path;

  if (normalizedPath.startsWith('/title/')) {
    const segment = normalizedPath.slice('/title/'.length);
    const mediaId = extractUuidSuffix(segment);
    if (mediaId) {
      return { kind: 'title', lang, mediaId };
    }
  }

  if (normalizedPath.startsWith('/watchlist/')) {
    const rawSegment = decodeUriComponentSafe(normalizedPath.slice('/watchlist/'.length)).trim();
    if (
      (rawSegment.startsWith('virtual:') && rawSegment.length > 'virtual:'.length) ||
      (rawSegment.startsWith('virtual-') && rawSegment.length > 'virtual-'.length)
    ) {
      return { kind: 'watchlist', lang, watchlistId: rawSegment };
    }
    const watchlistId = extractUuidSuffix(rawSegment);
    if (watchlistId) {
      return { kind: 'watchlist', lang, watchlistId };
    }
  }

  if (normalizedPath === '/browse') {
    const params = new URLSearchParams(search);
    const rawType = (params.get('type') ?? '').toLowerCase();
    const type: CatalogTypeFilter =
      rawType === 'movie' || rawType === 'tv' ? rawType : 'all';
    return {
      kind: 'browse',
      lang,
      query: params.get('q') ?? '',
      type,
      filtersOpen: params.get('filters') === '1',
    };
  }

  return { kind: 'home', lang };
}

function decodeUriComponentSafe(value: string): string {
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}
