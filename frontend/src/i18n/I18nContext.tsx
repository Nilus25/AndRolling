import { useCallback, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { CA_GENRES, CA_MEDIA_TYPES, CA_OFFICIAL_WATCHLISTS, CA_TRANSLATIONS } from './ca';
import { EN_GENRES, EN_MEDIA_TYPES, EN_OFFICIAL_WATCHLISTS, EN_TRANSLATIONS } from './en';
import {
  I18nContext,
  LOCALE_STORAGE_KEY,
  getDateFormatter,
  getNumberFormatter,
  interpolate,
  parseLocale,
  resolveInitialLocale,
  type I18nContextValue,
} from './i18nHelpers';
import type { InterpolationParams, Locale, TranslationKey } from './types';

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
    (value: number, options?: Intl.NumberFormatOptions) =>
      getNumberFormatter(locale, options).format(value),
    [locale],
  );

  const formatDate = useCallback(
    (value: Date | number | string, options?: Intl.DateTimeFormatOptions) => {
      const date = value instanceof Date ? value : new Date(value);
      return getDateFormatter(locale, options).format(date);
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
