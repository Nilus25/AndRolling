import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { CatalogTypeFilter } from '../types/api';
import {
  buildBrowsePath,
  buildTitlePath,
  buildWatchlistPath,
  parseAppRoute,
  stripLocalePrefix,
  withLocalePrefix,
  type AppLanguage,
} from '../utils/slug';

export type MobileTab = 'profile' | 'roulette' | 'watchlist';

export interface AppNavSnapshot {
  mobileTab: MobileTab;
  watchlistId: string | null;
  browseOpen: boolean;
  browseQuery: string;
  browseType: CatalogTypeFilter;
  titleId: string | null;
  navDepth: number;
}

export interface NavUrlHints {
  titleName?: string | null;
  releaseYear?: number | null;
  watchlistName?: string | null;
  preserveCurrentPath?: boolean;
}

interface UseAppRouterOptions {
  disabled?: boolean;
  onPopNav: (next: AppNavSnapshot) => void;
}

const DEFAULT_BASE_TITLE = 'And... Rolling! — Watchlist Roulette & Movie Night Picker';

export function buildInitialNavSnapshot(
  pathname: string,
  search: string,
): AppNavSnapshot {
  const parsed = parseAppRoute(pathname, search);
  if (parsed.kind === 'title') {
    return {
      mobileTab: 'roulette',
      watchlistId: null,
      browseOpen: false,
      browseQuery: '',
      browseType: 'all',
      titleId: parsed.mediaId,
      navDepth: 0,
    };
  }
  if (parsed.kind === 'watchlist') {
    return {
      mobileTab: 'watchlist',
      watchlistId: parsed.watchlistId,
      browseOpen: false,
      browseQuery: '',
      browseType: 'all',
      titleId: null,
      navDepth: 0,
    };
  }
  if (parsed.kind === 'browse') {
    return {
      mobileTab: 'roulette',
      watchlistId: null,
      browseOpen: true,
      browseQuery: parsed.query,
      browseType: parsed.type,
      titleId: null,
      navDepth: 0,
    };
  }
  return {
    mobileTab: 'roulette',
    watchlistId: null,
    browseOpen: false,
    browseQuery: '',
    browseType: 'all',
    titleId: null,
    navDepth: 0,
  };
}

export function sameAppNavRoute(a: AppNavSnapshot, b: AppNavSnapshot): boolean {
  return (
    a.mobileTab === b.mobileTab &&
    a.watchlistId === b.watchlistId &&
    a.browseOpen === b.browseOpen &&
    a.browseQuery === b.browseQuery &&
    a.browseType === b.browseType &&
    a.titleId === b.titleId
  );
}

function readStoredNav(state: unknown): AppNavSnapshot | null {
  if (!state || typeof state !== 'object') {
    return null;
  }
  const raw = (state as { __arNav?: unknown }).__arNav;
  if (!raw || typeof raw !== 'object') {
    return null;
  }
  const obj = raw as Partial<AppNavSnapshot>;
  const tab: MobileTab =
    obj.mobileTab === 'profile' || obj.mobileTab === 'watchlist' ? obj.mobileTab : 'roulette';
  const browseType: CatalogTypeFilter =
    obj.browseType === 'movie' || obj.browseType === 'tv' ? obj.browseType : 'all';
  return {
    mobileTab: tab,
    watchlistId: typeof obj.watchlistId === 'string' ? obj.watchlistId : null,
    browseOpen: Boolean(obj.browseOpen),
    browseQuery: typeof obj.browseQuery === 'string' ? obj.browseQuery : '',
    browseType,
    titleId: typeof obj.titleId === 'string' ? obj.titleId : null,
    navDepth: typeof obj.navDepth === 'number' && Number.isFinite(obj.navDepth) ? obj.navDepth : 0,
  };
}

export function resolveNavUrl(
  nav: AppNavSnapshot,
  lang: AppLanguage,
  hints?: NavUrlHints,
  currentUrl?: string,
): string {
  if (hints?.preserveCurrentPath && currentUrl) {
    return currentUrl;
  }
  if (nav.titleId) {
    return buildTitlePath({
      mediaId: nav.titleId,
      title: hints?.titleName,
      releaseYear: hints?.releaseYear,
      lang,
    });
  }
  if (nav.browseOpen) {
    return buildBrowsePath({
      query: nav.browseQuery,
      type: nav.browseType,
      lang,
    });
  }
  if (nav.watchlistId) {
    return buildWatchlistPath({
      watchlistId: nav.watchlistId,
      name: hints?.watchlistName,
      lang,
    });
  }
  return withLocalePrefix('/', lang);
}

export function syncDocumentSeoHead(options: {
  titleItem?: { id: string; title: string; releaseYear?: number | null; overview?: string | null } | null;
  browseOpen?: boolean;
  watchlist?: { id: string; name: string } | null;
  lang: AppLanguage;
}): void {
  if (typeof document === 'undefined' || typeof window === 'undefined') {
    return;
  }
  let pageTitle = DEFAULT_BASE_TITLE;
  let description =
    options.lang === 'ca'
      ? 'Descobreix què mirar aquesta nit amb la ruleta de llistes d’IMDb i TMDB a And... Rolling!'
      : 'Spin your watchlists and discover what to watch tonight on And... Rolling!';
  let canonicalPath = withLocalePrefix('/', options.lang);

  if (options.titleItem) {
    const yearSuffix = options.titleItem.releaseYear ? ` (${options.titleItem.releaseYear})` : '';
    pageTitle = `${options.titleItem.title}${yearSuffix} | And... Rolling!`;
    if (options.titleItem.overview && options.titleItem.overview.trim()) {
      const trimmed = options.titleItem.overview.trim();
      description = trimmed.length > 160 ? `${trimmed.slice(0, 157).trim()}...` : trimmed;
    }
    canonicalPath = buildTitlePath({
      mediaId: options.titleItem.id,
      title: options.titleItem.title,
      releaseYear: options.titleItem.releaseYear,
      lang: options.lang,
    });
  } else if (options.browseOpen) {
    pageTitle =
      options.lang === 'ca' ? 'Explorar catàleg | And... Rolling!' : 'Browse Catalog | And... Rolling!';
    canonicalPath = buildBrowsePath({ lang: options.lang });
  } else if (options.watchlist && window.location.pathname.includes('/watchlist/')) {
    pageTitle = `${options.watchlist.name} | And... Rolling!`;
    canonicalPath = buildWatchlistPath({
      watchlistId: options.watchlist.id,
      name: options.watchlist.name,
      lang: options.lang,
    });
  }

  document.title = pageTitle;
  const canonicalUrl = `${window.location.origin}${canonicalPath}`;
  const canonicalLink = document.querySelector<HTMLLinkElement>('link[rel="canonical"]');
  if (canonicalLink) {
    canonicalLink.href = canonicalUrl;
  }
  const metaDesc = document.querySelector<HTMLMetaElement>('meta[name="description"]');
  if (metaDesc) {
    metaDesc.content = description;
  }
}

export function useAppRouter({ disabled = false, onPopNav }: UseAppRouterOptions) {
  const [initialSnapshot] = useState<AppNavSnapshot>(() => {
    if (typeof window !== 'undefined') {
      return (
        readStoredNav(window.history.state) ??
        buildInitialNavSnapshot(window.location.pathname, window.location.search)
      );
    }
    return {
      mobileTab: 'roulette',
      watchlistId: null,
      browseOpen: false,
      browseQuery: '',
      browseType: 'all',
      titleId: null,
      navDepth: 0,
    };
  });
  const currentNavRef = useRef<AppNavSnapshot>(initialSnapshot);
  const onPopNavRef = useRef(onPopNav);
  const disabledRef = useRef(disabled);

  useEffect(() => {
    onPopNavRef.current = onPopNav;
  }, [onPopNav]);

  useEffect(() => {
    disabledRef.current = disabled;
  }, [disabled]);

  const currentLang = useCallback((): AppLanguage => {
    if (typeof window === 'undefined') {
      return 'en';
    }
    return stripLocalePrefix(window.location.pathname).lang;
  }, []);

  const commitState = useCallback(
    (
      mode: 'push' | 'replace',
      patch: Partial<AppNavSnapshot>,
      hints?: NavUrlHints,
    ) => {
      if (typeof window === 'undefined' || disabledRef.current) {
        return;
      }
      const prev = currentNavRef.current;
      const nextBase: AppNavSnapshot = {
        ...prev,
        ...patch,
        navDepth: prev.navDepth,
      };
      if (mode === 'push' && sameAppNavRoute(prev, nextBase)) {
        return;
      }
      const next: AppNavSnapshot = {
        ...nextBase,
        navDepth: mode === 'push' ? prev.navDepth + 1 : prev.navDepth,
      };
      const baseState =
        window.history.state && typeof window.history.state === 'object'
          ? (window.history.state as Record<string, unknown>)
          : {};
      const nextHistoryState = {
        ...baseState,
        __arNav: next,
      };
      const nextUrl = resolveNavUrl(
        next,
        currentLang(),
        hints,
        `${window.location.pathname}${window.location.search}`,
      );
      currentNavRef.current = next;
      if (mode === 'push') {
        window.history.pushState(nextHistoryState, '', nextUrl);
      } else {
        window.history.replaceState(nextHistoryState, '', nextUrl);
      }
    },
    [currentLang],
  );

  const pushNav = useCallback(
    (patch: Partial<AppNavSnapshot>, hints?: NavUrlHints) => {
      commitState('push', patch, hints);
    },
    [commitState],
  );

  const replaceNav = useCallback(
    (patch: Partial<AppNavSnapshot>, hints?: NavUrlHints) => {
      commitState('replace', patch, hints);
    },
    [commitState],
  );

  const navigateBackOrFallback = useCallback(
    (patch: Partial<AppNavSnapshot>, hints?: NavUrlHints) => {
      if (typeof window === 'undefined') {
        return;
      }
      if (currentNavRef.current.navDepth > 0) {
        window.history.back();
        return;
      }
      commitState('push', patch, hints);
    },
    [commitState],
  );

  useEffect(() => {
    if (typeof window === 'undefined') {
      return;
    }
    const existing = readStoredNav(window.history.state);
    if (!existing) {
      const baseState =
        window.history.state && typeof window.history.state === 'object'
          ? (window.history.state as Record<string, unknown>)
          : {};
      window.history.replaceState(
        {
          ...baseState,
          __arNav: currentNavRef.current,
        },
        '',
        `${window.location.pathname}${window.location.search}`,
      );
    }
    const onPopState = (event: PopStateEvent) => {
      if (disabledRef.current) {
        return;
      }
      const next =
        readStoredNav(event.state) ??
        buildInitialNavSnapshot(window.location.pathname, window.location.search);
      if (sameAppNavRoute(next, currentNavRef.current)) {
        currentNavRef.current = next;
        return;
      }
      currentNavRef.current = next;
      onPopNavRef.current(next);
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  return useMemo(
    () => ({
      initialSnapshot,
      pushNav,
      replaceNav,
      navigateBackOrFallback,
    }),
    [initialSnapshot, pushNav, replaceNav, navigateBackOrFallback],
  );
}
