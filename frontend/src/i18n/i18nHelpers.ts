import { createContext, useContext } from 'react';
import { EN_TRANSLATIONS } from './en';
import type { InterpolationParams, Locale, LocaleMeta, TranslationKey } from './types';

export const SUPPORTED_LOCALES: readonly LocaleMeta[] = [
  { code: 'en', shortLabel: 'EN', nativeName: 'English', intlLocale: 'en-US' },
  { code: 'ca', shortLabel: 'CA', nativeName: 'Català', intlLocale: 'ca-ES' },
];

export const LOCALE_STORAGE_KEY = 'cr_locale';

const MAX_INTL_CACHE_ENTRIES = 32;
const numberFormatterCache = new Map<string, Intl.NumberFormat>();
const dateFormatterCache = new Map<string, Intl.DateTimeFormat>();

const DEFAULT_NUMBER_FORMATTERS: Record<Locale, Intl.NumberFormat> = {
  en: new Intl.NumberFormat('en-US'),
  ca: new Intl.NumberFormat('ca-ES'),
};

const DEFAULT_DATE_FORMATTERS: Record<Locale, Intl.DateTimeFormat> = {
  en: new Intl.DateTimeFormat('en-US'),
  ca: new Intl.DateTimeFormat('ca-ES'),
};

function stableOptionsKey(options: object): string {
  const keys = Object.keys(options).sort();
  return keys.map((k) => `${k}:${String((options as Record<string, unknown>)[k])}`).join('|');
}

export function getNumberFormatter(
  locale: Locale,
  options?: Intl.NumberFormatOptions,
): Intl.NumberFormat {
  if (!options) {
    return DEFAULT_NUMBER_FORMATTERS[locale];
  }
  const intlLocale = locale === 'ca' ? 'ca-ES' : 'en-US';
  const cacheKey = `${intlLocale}:${stableOptionsKey(options)}`;
  const cached = numberFormatterCache.get(cacheKey);
  if (cached) {
    numberFormatterCache.delete(cacheKey);
    numberFormatterCache.set(cacheKey, cached);
    return cached;
  }
  const created = new Intl.NumberFormat(intlLocale, options);
  numberFormatterCache.set(cacheKey, created);
  if (numberFormatterCache.size > MAX_INTL_CACHE_ENTRIES) {
    const oldestKey = numberFormatterCache.keys().next().value;
    if (oldestKey !== undefined) {
      numberFormatterCache.delete(oldestKey);
    }
  }
  return created;
}

export function getDateFormatter(
  locale: Locale,
  options?: Intl.DateTimeFormatOptions,
): Intl.DateTimeFormat {
  if (!options) {
    return DEFAULT_DATE_FORMATTERS[locale];
  }
  const intlLocale = locale === 'ca' ? 'ca-ES' : 'en-US';
  const cacheKey = `${intlLocale}:${stableOptionsKey(options)}`;
  const cached = dateFormatterCache.get(cacheKey);
  if (cached) {
    dateFormatterCache.delete(cacheKey);
    dateFormatterCache.set(cacheKey, cached);
    return cached;
  }
  const created = new Intl.DateTimeFormat(intlLocale, options);
  dateFormatterCache.set(cacheKey, created);
  if (dateFormatterCache.size > MAX_INTL_CACHE_ENTRIES) {
    const oldestKey = dateFormatterCache.keys().next().value;
    if (oldestKey !== undefined) {
      dateFormatterCache.delete(oldestKey);
    }
  }
  return created;
}

export function parseLocale(raw: string | null | undefined): Locale | null {
  if (!raw) return null;
  const normalized = raw.trim().toLowerCase();
  if (normalized === 'en' || normalized === 'ca') {
    return normalized;
  }
  return null;
}

export function resolveInitialLocale(): Locale {
  if (typeof window === 'undefined') {
    return 'en';
  }

  const params = new URLSearchParams(window.location.search);
  const fromQuery = parseLocale(params.get('lang'));
  if (fromQuery) {
    return fromQuery;
  }

  if (window.location.pathname === '/ca' || window.location.pathname.startsWith('/ca/')) {
    return 'ca';
  }

  try {
    const fromStorage = parseLocale(window.localStorage.getItem(LOCALE_STORAGE_KEY));
    if (fromStorage) {
      return fromStorage;
    }
  } catch {
    // Ignore storage access errors in restricted environments
  }

  const navLang = window.navigator.language?.toLowerCase() ?? '';
  if (navLang === 'ca' || navLang.startsWith('ca-')) {
    return 'ca';
  }

  return 'en';
}

export function withLangParam(path: string, locale: Locale): string {
  const [base, hash] = path.split('#');
  const separator = base.includes('?') ? '&' : '?';
  const withParam = `${base}${separator}lang=${locale}`;
  return hash ? `${withParam}#${hash}` : withParam;
}

export function interpolate(template: string, params?: InterpolationParams): string {
  if (!params) return template;
  return template.replace(/\{(\w+)\}/g, (_, key: string) => {
    const value = params[key];
    return value !== undefined ? String(value) : `{${key}}`;
  });
}

export interface I18nContextValue {
  locale: Locale;
  setLocale: (next: Locale) => void;
  t: (key: TranslationKey, params?: InterpolationParams) => string;
  formatNumber: (value: number, options?: Intl.NumberFormatOptions) => string;
  formatDate: (value: Date | number | string, options?: Intl.DateTimeFormatOptions) => string;
  translateGenre: (genre: string) => string;
  translateMediaType: (mediaType: string) => string;
  translateWatchlistName: (name: string, official?: boolean) => string;
}

const DEFAULT_I18N_VALUE: I18nContextValue = {
  locale: 'en',
  setLocale: () => {},
  t: (key, params) => interpolate(EN_TRANSLATIONS[key], params),
  formatNumber: (value, options) => getNumberFormatter('en', options).format(value),
  formatDate: (value, options) => {
    const date = value instanceof Date ? value : new Date(value);
    return getDateFormatter('en', options).format(date);
  },
  translateGenre: (genre) => genre,
  translateMediaType: (mediaType) => mediaType,
  translateWatchlistName: (name) => name,
};

export const I18nContext = createContext<I18nContextValue>(DEFAULT_I18N_VALUE);

export function useI18n(): I18nContextValue {
  return useContext(I18nContext);
}
