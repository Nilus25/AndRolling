import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api } from '../api/client';
import {
  syncDocumentSeoHead,
  useAppRouter,
  type AppNavSnapshot,
  type MobileTab,
} from './useAppRouter';
import { seedMediaDetailsCache } from './useMediaDetails';
import type { CatalogSearchRequest, DetailsModalSource } from './useModalStack';
import { telemetry } from '../telemetry';
import type {
  CatalogSearchItemResponse,
  MediaItemResponse,
  UserDetailsResponse,
  VirtualWatchlistResponse,
  WatchlistItemResponse,
  WatchlistResponse,
} from '../types/api';
import { getErrorMessage } from '../utils/errors';
import { parseAppRoute, stripLocalePrefix } from '../utils/slug';

const MOBILE_TAB_ORDER = ['profile', 'roulette', 'watchlist'] as const;

export function useAppNavigationShell() {
  const [adminPath, setAdminPath] = useState(() => window.location.pathname);
  const isAdminRoute = adminPath.startsWith('/admin');
  const [parsedInitialRoute] = useState(() =>
    isAdminRoute ? null : parseAppRoute(window.location.pathname, window.location.search),
  );
  const popNavHandlerRef = useRef<(next: AppNavSnapshot) => void>(() => {});
  const router = useAppRouter({
    disabled: isAdminRoute,
    onPopNav: (next) => popNavHandlerRef.current(next),
  });
  const [mobileTab, setMobileTab] = useState<MobileTab>(
    () => router.initialSnapshot.mobileTab,
  );

  useEffect(() => {
    const onPopState = () => setAdminPath(window.location.pathname);
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  const navigateToAdmin = useCallback((subPath: '/admin' | '/admin/telemetry' = '/admin') => {
    if (window.location.pathname !== subPath) {
      window.history.pushState(null, '', subPath);
    }
    setAdminPath(subPath);
  }, []);

  const navigateToHome = useCallback(() => {
    if (window.location.pathname !== '/') {
      window.history.pushState(null, '', '/');
    }
    setAdminPath('/');
  }, []);

  const handleSelectMobileTab = useCallback(
    (nextTab: MobileTab) => {
      setMobileTab(nextTab);
      router.pushNav({ mobileTab: nextTab }, { preserveCurrentPath: true });
    },
    [router],
  );

  const handleSwipeLeft = useCallback(() => {
    const idx = MOBILE_TAB_ORDER.indexOf(mobileTab);
    const nextTab = MOBILE_TAB_ORDER[Math.min(MOBILE_TAB_ORDER.length - 1, idx + 1)];
    if (nextTab !== mobileTab) {
      handleSelectMobileTab(nextTab);
    }
  }, [handleSelectMobileTab, mobileTab]);

  const handleSwipeRight = useCallback(() => {
    const idx = MOBILE_TAB_ORDER.indexOf(mobileTab);
    const nextTab = MOBILE_TAB_ORDER[Math.max(0, idx - 1)];
    if (nextTab !== mobileTab) {
      handleSelectMobileTab(nextTab);
    }
  }, [handleSelectMobileTab, mobileTab]);

  return useMemo(
    () => ({
      adminPath,
      isAdminRoute,
      parsedInitialRoute,
      mobileTab,
      setMobileTab,
      router,
      popNavHandlerRef,
      navigateToAdmin,
      navigateToHome,
      handleSelectMobileTab,
      handleSwipeLeft,
      handleSwipeRight,
    }),
    [
      adminPath,
      handleSelectMobileTab,
      handleSwipeLeft,
      handleSwipeRight,
      isAdminRoute,
      mobileTab,
      navigateToAdmin,
      navigateToHome,
      parsedInitialRoute,
      router,
    ],
  );
}

interface UseAppRouteEffectsOptions {
  isAdminRoute: boolean;
  router: ReturnType<typeof useAppRouter>;
  popNavHandlerRef: { current: (next: AppNavSnapshot) => void };
  authChecked: boolean;
  userDetails: UserDetailsResponse | null;
  effectiveWatchRegion: string;
  watchlists: WatchlistResponse[];
  publicWatchlists: WatchlistResponse[];
  virtualLists: VirtualWatchlistResponse[];
  selectedWatchlistId: string | null;
  setSelectedWatchlistId: (id: string | null) => void;
  refreshPublicOnly: () => Promise<void>;
  items: WatchlistItemResponse[];
  picked: MediaItemResponse | null;
  setPicked: (item: MediaItemResponse | null) => void;
  detailsModalItem: MediaItemResponse | null;
  catalogModalOpen: boolean;
  setCatalogModalOpen: (open: boolean, initialQuery?: string) => void;
  setCatalogSearchRequest: (req: CatalogSearchRequest | null) => void;
  setDetailsModal: (item: MediaItemResponse | null, source?: DetailsModalSource | null) => void;
  setMobileTab: (tab: MobileTab) => void;
  setGuestMode: (guest: boolean) => void;
  pendingDeepWatchlistIdRef: { current: string | null };
  setError: (error: string | null) => void;
  catalogModalItems: CatalogSearchItemResponse[];
}

export function useAppNavigationSync({
  isAdminRoute,
  router,
  popNavHandlerRef,
  authChecked,
  userDetails,
  effectiveWatchRegion,
  watchlists,
  publicWatchlists,
  virtualLists,
  selectedWatchlistId,
  setSelectedWatchlistId,
  refreshPublicOnly,
  items,
  picked,
  setPicked,
  detailsModalItem,
  catalogModalOpen,
  setCatalogModalOpen,
  setCatalogSearchRequest,
  setDetailsModal,
  setMobileTab,
  setGuestMode,
  pendingDeepWatchlistIdRef,
  setError,
}: UseAppRouteEffectsOptions) {
  const initialWatchlistSyncedRef = useRef(false);
  const entryIntentHandledRef = useRef(false);
  const activePopTitleReqRef = useRef(0);

  const resolveWatchlistName = useCallback(
    (id: string | null) => {
      if (!id) return null;
      return (
        watchlists.find((w) => w.id === id)?.name ??
        publicWatchlists.find((w) => w.id === id)?.name ??
        virtualLists.find((v) => v.id === id)?.kind ??
        null
      );
    },
    [publicWatchlists, virtualLists, watchlists],
  );

  useEffect(() => {
    if (initialWatchlistSyncedRef.current || !selectedWatchlistId || isAdminRoute) {
      return;
    }
    initialWatchlistSyncedRef.current = true;
    router.replaceNav(
      { watchlistId: selectedWatchlistId },
      { watchlistName: resolveWatchlistName(selectedWatchlistId), preserveCurrentPath: true },
    );
  }, [isAdminRoute, resolveWatchlistName, router, selectedWatchlistId]);

  useEffect(() => {
    const activeName = resolveWatchlistName(selectedWatchlistId);
    const { lang } = stripLocalePrefix(window.location.pathname || '/');
    syncDocumentSeoHead({
      titleItem: detailsModalItem,
      browseOpen: catalogModalOpen,
      watchlist: selectedWatchlistId && activeName ? { id: selectedWatchlistId, name: activeName } : null,
      lang,
    });
  }, [catalogModalOpen, detailsModalItem, resolveWatchlistName, selectedWatchlistId]);

  useEffect(() => {
    if (entryIntentHandledRef.current || !authChecked || isAdminRoute) return;
    entryIntentHandledRef.current = true;
    const params = new URLSearchParams(window.location.search);
    const wantsGuest = params.get('guest') === '1';
    const wantsRegister = params.get('mode') === 'register';
    const deepTitleId = params.get('title');
    const deepTmdbIdRaw = params.get('tmdbId');
    const deepTmdbType = params.get('tmdbType');
    const route = parseAppRoute(window.location.pathname, window.location.search);
    const locale = route.lang;
    const entry = wantsGuest
      ? 'guest_param'
      : wantsRegister
        ? 'register_param'
        : route.kind === 'title'
          ? 'clean_title_route'
          : route.kind === 'watchlist'
            ? 'clean_watchlist_route'
            : route.kind === 'browse'
              ? 'clean_browse_route'
              : 'direct';
    telemetry.trackEvent('landing_entry', { entry, locale });
    if (wantsGuest) {
      telemetry.trackEvent('guest_pass_activated');
    }

    if (route.kind === 'title') {
      if (!userDetails) {
        void refreshPublicOnly();
      }
      void api
        .getMediaDetails(route.mediaId, effectiveWatchRegion)
        .then((resolved) => {
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          setDetailsModal(resolved.item, 'profile');
          router.replaceNav(
            { titleId: resolved.item.id },
            { titleName: resolved.item.title, releaseYear: resolved.item.releaseYear },
          );
        })
        .catch((err) => {
          setError(getErrorMessage(err));
        });
      return;
    }

    if (route.kind === 'browse') {
      if (!userDetails) {
        void refreshPublicOnly();
      }
      router.replaceNav({
        browseOpen: true,
        browseQuery: route.query,
        browseType: route.type,
      });
      return;
    }

    if (route.kind === 'watchlist') {
      if (userDetails) {
        setSelectedWatchlistId(route.watchlistId);
        router.replaceNav(
          { watchlistId: route.watchlistId, mobileTab: 'watchlist' },
          { watchlistName: resolveWatchlistName(route.watchlistId), preserveCurrentPath: true },
        );
      } else if (
        !route.watchlistId.startsWith('virtual:') &&
        !route.watchlistId.startsWith('virtual-')
      ) {
        void api
          .listPublicWatchlists(undefined, true)
          .then((pub) => {
            if (pub.some((w) => w.id === route.watchlistId)) {
              setGuestMode(true);
              void refreshPublicOnly();
              setSelectedWatchlistId(route.watchlistId);
              setMobileTab('watchlist');
              router.replaceNav(
                { watchlistId: route.watchlistId, mobileTab: 'watchlist' },
                { preserveCurrentPath: true },
              );
            } else {
              pendingDeepWatchlistIdRef.current = route.watchlistId;
            }
          })
          .catch(() => {
            pendingDeepWatchlistIdRef.current = route.watchlistId;
          });
      } else {
        pendingDeepWatchlistIdRef.current = route.watchlistId;
      }
      return;
    }

    const cleanPath = window.location.pathname || '/';
    const validUuid =
      deepTitleId &&
      /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(deepTitleId);
    const parsedTmdbId = deepTmdbIdRaw ? Number(deepTmdbIdRaw) : NaN;
    const validTmdb =
      !validUuid &&
      Boolean(userDetails) &&
      Number.isInteger(parsedTmdbId) &&
      parsedTmdbId > 0 &&
      Boolean(deepTmdbType);
    const canOpenDeepTitle = (validUuid && (Boolean(userDetails) || wantsGuest)) || validTmdb;

    if (!wantsGuest && !wantsRegister && !canOpenDeepTitle) return;
    window.history.replaceState(window.history.state, '', cleanPath);
    if (wantsGuest && !userDetails) {
      void refreshPublicOnly();
    }
    if (validUuid && (userDetails || wantsGuest) && deepTitleId) {
      void api
        .getMediaDetails(deepTitleId, effectiveWatchRegion)
        .then((resolved) => {
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          setDetailsModal(resolved.item, 'profile');
          router.replaceNav(
            { titleId: resolved.item.id },
            { titleName: resolved.item.title, releaseYear: resolved.item.releaseYear },
          );
        })
        .catch((err) => {
          setError(getErrorMessage(err));
        });
    } else if (validTmdb && deepTmdbType) {
      void api
        .resolveTmdbMedia(parsedTmdbId, deepTmdbType, effectiveWatchRegion)
        .then((resolved) => {
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          setDetailsModal(resolved.item, 'profile');
          router.replaceNav(
            { titleId: resolved.item.id },
            { titleName: resolved.item.title, releaseYear: resolved.item.releaseYear },
          );
        })
        .catch((err) => {
          setError(getErrorMessage(err));
        });
    }
  }, [
    authChecked,
    effectiveWatchRegion,
    isAdminRoute,
    pendingDeepWatchlistIdRef,
    refreshPublicOnly,
    resolveWatchlistName,
    router,
    setDetailsModal,
    setError,
    setGuestMode,
    setMobileTab,
    setSelectedWatchlistId,
    userDetails,
  ]);

  useEffect(() => {
    popNavHandlerRef.current = (next: AppNavSnapshot) => {
      setMobileTab(next.mobileTab);
      if (next.watchlistId !== selectedWatchlistId) {
        setSelectedWatchlistId(next.watchlistId);
        setPicked(null);
      }
      if (next.browseOpen) {
        if (catalogModalOpen && next.browseQuery) {
          setCatalogSearchRequest({
            query: next.browseQuery,
            disableFilters: true,
            nonce: Date.now(),
          });
        }
        setCatalogModalOpen(true, next.browseQuery);
      } else {
        setCatalogModalOpen(false);
        setCatalogSearchRequest(null);
      }
      if (next.titleId === null) {
        activePopTitleReqRef.current += 1;
        setDetailsModal(null, null);
        return;
      }
      if (detailsModalItem?.id === next.titleId) {
        return;
      }
      const reqId = activePopTitleReqRef.current + 1;
      activePopTitleReqRef.current = reqId;
      const localMatch =
        items.find((row) => row.item.id === next.titleId)?.item ??
        (picked?.id === next.titleId ? picked : null) ??
        userDetails?.seenItems?.find((entry) => entry.id === next.titleId) ??
        userDetails?.inProgressItems?.find((entry) => entry.id === next.titleId) ??
        null;
      if (localMatch) {
        setDetailsModal(localMatch, next.browseOpen ? 'search' : 'cinematheque');
        return;
      }
      void api
        .getMediaDetails(next.titleId, effectiveWatchRegion)
        .then((resolved) => {
          if (activePopTitleReqRef.current !== reqId) return;
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          setDetailsModal(resolved.item, next.browseOpen ? 'search' : 'profile');
        })
        .catch((err) => {
          if (activePopTitleReqRef.current !== reqId) return;
          setError(getErrorMessage(err));
        });
    };
  }, [
    catalogModalOpen,
    detailsModalItem?.id,
    effectiveWatchRegion,
    items,
    picked,
    popNavHandlerRef,
    selectedWatchlistId,
    setCatalogModalOpen,
    setCatalogSearchRequest,
    setDetailsModal,
    setError,
    setMobileTab,
    setPicked,
    setSelectedWatchlistId,
    userDetails?.inProgressItems,
    userDetails?.seenItems,
  ]);

  return resolveWatchlistName;
}
