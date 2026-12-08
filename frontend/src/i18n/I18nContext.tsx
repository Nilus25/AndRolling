import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { CA_GENRES, CA_MEDIA_TYPES, CA_OFFICIAL_WATCHLISTS, CA_TRANSLATIONS } from './ca';
import { EN_GENRES, EN_MEDIA_TYPES, EN_OFFICIAL_WATCHLISTS, EN_TRANSLATIONS } from './en';
import type { InterpolationParams, Locale, LocaleMeta, TranslationKey } from './types';

export const SUPPORTED_LOCALES: readonly LocaleMeta[] = [
  { code: 'en', shortLabel: 'EN', nativeName: 'English', intlLocale: 'en-US' },
  { code: 'ca', shortLabel: 'CA', nativeName: 'Català', intlLocale: 'ca-ES' },
];

const LOCALE_STORAGE_KEY = 'cr_locale';

const DICTIONARIES: Record<Locale, Record<TranslationKey, string>> = {
  en: EN_TRANSLATIONS,
  ca: CA_TRANSLATIONS,
};

const GENRE_LABELS: Record<Locale, Record<string, string>> = {
  en: EN_GENRES,
  ca: CA_GENRES,
};

const MEDIA_TYPE_LABELS: Record<Locale, Record<string, string>> = {
  en: EN_MEDIA_TYPES,
  ca: CA_MEDIA_TYPES,
};

const OFFICIAL_WATCHLIST_LABELS: Record<Locale, Record<string, string>> = {
  en: EN_OFFICIAL_WATCHLISTS,
  ca: CA_OFFICIAL_WATCHLISTS,
};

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

function interpolate(template: string, params?: InterpolationParams): string {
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

const DEFAULT_NUMBER_FORMATTERS: Record<Locale, Intl.NumberFormat> = {
  en: new Intl.NumberFormat('en-US'),
  ca: new Intl.NumberFormat('ca-ES'),
};

const DEFAULT_DATE_FORMATTERS: Record<Locale, Intl.DateTimeFormat> = {
  en: new Intl.DateTimeFormat('en-US'),
  ca: new Intl.DateTimeFormat('ca-ES'),
};

const DEFAULT_I18N_VALUE: I18nContextValue = {
  locale: 'en',
  setLocale: () => {},
  t: (key, params) => interpolate(EN_TRANSLATIONS[key], params),
  formatNumber: (value, options) =>
    options
      ? new Intl.NumberFormat('en-US', options).format(value)
      : DEFAULT_NUMBER_FORMATTERS.en.format(value),
  formatDate: (value, options) => {
    const date = value instanceof Date ? value : new Date(value);
    return options
      ? new Intl.DateTimeFormat('en-US', options).format(date)
      : DEFAULT_DATE_FORMATTERS.en.format(date);
  },
  translateGenre: (genre) => genre,
  translateMediaType: (mediaType) => mediaType,
  translateWatchlistName: (name) => name,
};

const I18nContext = createContext<I18nContextValue>(DEFAULT_I18N_VALUE);

export function I18nProvider({ children }: { children: ReactNode }) {
  const [locale, setLocaleState] = useState<Locale>(() => resolveInitialLocale());

  useEffect(() => {
    document.documentElement.lang = locale;
    try {
      window.localStorage.setItem(LOCALE_STORAGE_KEY, locale);
    } catch {
      // Ignore storage access errors in restricted environments
    }
  }, [locale]);

  const setLocale = useCallback((next: Locale) => {
    const validated = parseLocale(next);
    if (!validated) return;
    setLocaleState(validated);

    if (typeof window !== 'undefined') {
      const url = new URL(window.location.href);
      if (url.searchParams.has('lang')) {
        url.searchParams.set('lang', validated);
        window.history.replaceState({}, '', url.toString());
      }
    }
  }, []);

  const t = useCallback(
    (key: TranslationKey, params?: InterpolationParams) => {
      const template = DICTIONARIES[locale][key] ?? EN_TRANSLATIONS[key];
      return interpolate(template, params);
    },
    [locale],
  );

  const formatNumber = useCallback(
    (value: number, options?: Intl.NumberFormatOptions) => {
      if (!options) {
        return DEFAULT_NUMBER_FORMATTERS[locale].format(value);
      }
      return new Intl.NumberFormat(locale === 'ca' ? 'ca-ES' : 'en-US', options).format(value);
    },
    [locale],
  );

  const formatDate = useCallback(
    (value: Date | number | string, options?: Intl.DateTimeFormatOptions) => {
      const date = value instanceof Date ? value : new Date(value);
      if (!options) {
        return DEFAULT_DATE_FORMATTERS[locale].format(date);
      }
      return new Intl.DateTimeFormat(locale === 'ca' ? 'ca-ES' : 'en-US', options).format(date);
    },
    [locale],
  );

  const translateGenre = useCallback(
    (genre: string) => GENRE_LABELS[locale][genre] ?? genre,
    [locale],
  );

  const translateMediaType = useCallback(
    (mediaType: string) => MEDIA_TYPE_LABELS[locale][mediaType] ?? mediaType,
    [locale],
  );

  const translateWatchlistName = useCallback(
    (name: string, official = false) =>
      official ? (OFFICIAL_WATCHLIST_LABELS[locale][name] ?? name) : name,
    [locale],
  );

  const value = useMemo<I18nContextValue>(
    () => ({
      locale,
      setLocale,
      t,
      formatNumber,
      formatDate,
      translateGenre,
      translateMediaType,
      translateWatchlistName,
    }),
    [
      locale,
      setLocale,
      t,
      formatNumber,
      formatDate,
      translateGenre,
      translateMediaType,
      translateWatchlistName,
    ],
  );

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18nContextValue {
  return useContext(I18nContext);
}
