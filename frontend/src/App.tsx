import { Suspense, lazy, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Film, ListVideo, User } from 'lucide-react';
import { api } from './api/client';
import { AuthPanel } from './components/AuthPanel';
import { CatalogSearchBar, getSearchItemKey } from './components/CatalogSearchBar';
import { FilterPanel } from './components/FilterPanel';
import { WatchlistMembershipModal } from './components/WatchlistMembershipPicker';
import type { WatchlistMixerPreset } from './components/WatchlistMixerTab';
import { GuestInfoPanel } from './components/GuestInfoPanel';
import { PickCard } from './components/PickCard';
import { ProfileBar } from './components/ProfileBar';
import { WatchlistBar } from './components/WatchlistBar';
import { UndoToast } from './components/UndoToast';
import { WatchlistBrowser } from './components/WatchlistBrowser';
import { BrandHeader } from './components/ui/BrandHeader';
import { ErrorBanner } from './components/ui/ErrorBanner';
import { PwaUpdateToast } from './components/ui/PwaUpdateToast';
import { GlobalFooter } from './components/GlobalFooter';
import { useAuth } from './hooks/useAuth';
import { clearCatalogBrowseCache, syncCatalogBrowseWatchlists } from './hooks/useCatalogSearch';
import {
  clearMediaDetailsCache,
  getCachedMediaDetails,
  seedMediaDetailsCache,
  updateCachedContainingWatchlists,
} from './hooks/useMediaDetails';
import { usePwa } from './hooks/usePwa';
import { useRoulette } from './hooks/useRoulette';
import { useUndoShortcuts } from './hooks/useUndoShortcuts';
import { useUndoStack } from './hooks/useUndoStack';
import { useSwipeTabs } from './hooks/useSwipeTabs';
import {
  syncDocumentSeoHead,
  useAppRouter,
  type AppNavSnapshot,
  type MobileTab,
} from './hooks/useAppRouter';
import { useWatchlistItems } from './hooks/useWatchlistItems';
import { useWatchlists } from './hooks/useWatchlists';
import { useI18n } from './i18n';
import { telemetry } from './telemetry';
import { initWebVitals } from './telemetry/webVitals';
import type {
  CatalogSearchItemResponse,
  MediaItemResponse,
  UserSubscription,
  WatchlistOperationApplyResponse,
  WatchlistOperationRequest,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
} from './types/api';
import { triggerBlobDownload } from './utils/download';
import { ApiError, getErrorMessage, isAbortError } from './utils/errors';
import { parseAppRoute, stripLocalePrefix } from './utils/slug';
import {
  detectBrowserWatchRegion,
  loadGuestSubscriptions,
  loadGuestWatchRegion,
} from './utils/watchPreferences';

const AccountModal = lazy(() =>
  import('./components/AccountModal').then((m) => ({ default: m.AccountModal })),
);
const UpdateDiffModal = lazy(() =>
  import('./components/UpdateDiffModal').then((m) => ({ default: m.UpdateDiffModal })),
);
const ReviewModal = lazy(() =>
  import('./components/ReviewModal').then((m) => ({ default: m.ReviewModal })),
);
const TitleViewerModal = lazy(() =>
  import('./components/TitleViewerModal').then((m) => ({ default: m.TitleViewerModal })),
);
const LibraryModal = lazy(() =>
  import('./components/LibraryModal').then((m) => ({ default: m.LibraryModal })),
);
const ImportModal = lazy(() =>
  import('./components/ImportModal').then((m) => ({ default: m.ImportModal })),
);
const CatalogSearchModal = lazy(() =>
  import('./components/CatalogSearchModal').then((m) => ({ default: m.CatalogSearchModal })),
);
const AdminPage = lazy(() =>
  import('./components/AdminPage').then((m) => ({ default: m.AdminPage })),
);

const MOBILE_TAB_ORDER = ['profile', 'roulette', 'watchlist'] as const;
const EMPTY_SUBSCRIPTIONS: UserSubscription[] = [];

export function App() {
  const { t } = useI18n();
  const [adminPath, setAdminPath] = useState(() => window.location.pathname);
  const isAdminRoute = adminPath.startsWith('/admin');
  const parsedInitialRoute = useMemo(
    () => (isAdminRoute ? null : parseAppRoute(window.location.pathname, window.location.search)),
    // Run once for initial URL bootstrap; router manages subsequent transitions.
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  );
  const popNavHandlerRef = useRef<(next: AppNavSnapshot) => void>(() => {});
  const router = useAppRouter({
    disabled: isAdminRoute,
    onPopNav: (next) => popNavHandlerRef.current(next),
  });

  const [error, setError] = useState<string | null>(null);
  const [accountModalOpen, setAccountModalOpen] = useState(false);
  const [importModalSource, setImportModalSource] = useState<'letterboxd' | 'imdb' | 'androlling' | null>(null);
  const [libraryModalOpen, setLibraryModalOpen] = useState(false);
  const [libraryInitialTab, setLibraryInitialTab] = useState<'tree' | 'search' | 'mixer'>('tree');
  const [libraryMixerPreset, setLibraryMixerPreset] = useState<WatchlistMixerPreset | null>(null);
  const [reviewModalItem, setReviewModalItem] = useState<MediaItemResponse | null>(null);
  const [detailsModalItem, setDetailsModalItem] = useState<MediaItemResponse | null>(null);
  const [detailsModalSource, setDetailsModalSource] = useState<'pick_card' | 'cinematheque' | 'search' | 'profile' | null>(null);
  const [catalogModalOpen, setCatalogModalOpen] = useState(
    () => parsedInitialRoute?.kind === 'browse',
  );
  const [catalogModalInitialQuery, setCatalogModalInitialQuery] = useState(() =>
    parsedInitialRoute?.kind === 'browse' ? parsedInitialRoute.query : '',
  );
  const [catalogClearQueryNonce, setCatalogClearQueryNonce] = useState(0);
  const [catalogSearchRequest, setCatalogSearchRequest] = useState<{
    query: string;
    disableFilters?: boolean;
    nonce: number;
  } | null>(null);
  const [catalogModalItems, setCatalogModalItems] = useState<CatalogSearchItemResponse[]>([]);
  const [catalogWatchlistOverrides, setCatalogWatchlistOverrides] = useState<Record<string, string[]>>({});
  const [watchlistPickerTarget, setWatchlistPickerTarget] = useState<{
    mediaId: string;
    title: string;
    containingWatchlistIds: string[];
  } | null>(null);
  const [resolvingSearchKey, setResolvingSearchKey] = useState<string | null>(null);
  const openingPickerMediaIdRef = useRef<string | null>(null);
  const watchlistItemsRef = useRef<typeof itemsState.items>([]);
  const [mobileTab, setMobileTab] = useState<MobileTab>(
    () => router.initialSnapshot.mobileTab,
  );
  const [guestWatchRegion, setGuestWatchRegion] = useState<string | null>(() => loadGuestWatchRegion());
  const [guestSubscriptions, setGuestSubscriptions] = useState(() =>
    loadGuestSubscriptions(loadGuestWatchRegion() ?? detectBrowserWatchRegion()),
  );
  const [guestMode, setGuestMode] = useState(
    () =>
      !window.location.pathname.startsWith('/admin') &&
      (new URLSearchParams(window.location.search).get('guest') === '1' ||
        parsedInitialRoute?.kind === 'title' ||
        parsedInitialRoute?.kind === 'browse'),
  );
  const [authInitialMode, setAuthInitialMode] = useState<'login' | 'register'>(() =>
    !window.location.pathname.startsWith('/admin') && new URLSearchParams(window.location.search).get('mode') === 'register'
      ? 'register'
      : 'login',
  );
  const [exportingCsv, setExportingCsv] = useState(false);
  const pwa = usePwa();
  const pendingDeepWatchlistIdRef = useRef<string | null>(null);
  const initialWatchlistSyncedRef = useRef(false);

  const handleOpenDetails = useCallback(
    (item: MediaItemResponse, surface: 'pick_card' | 'cinematheque' | 'profile') => {
      telemetry.trackEvent('title_action', { action: 'open_details', surface });
      setDetailsModalSource(surface);
      setDetailsModalItem(item);
      router.pushNav(
        { titleId: item.id },
        { titleName: item.title, releaseYear: item.releaseYear },
      );
    },
    [router],
  );

  const clearSessionCaches = useCallback(() => {
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    setCatalogWatchlistOverrides({});
    setWatchlistPickerTarget(null);
    setCatalogModalItems([]);
    setDetailsModalItem(null);
    setDetailsModalSource(null);
    setReviewModalItem(null);
  }, []);

  const resolveSearchAbortRef = useRef<AbortController | null>(null);
  useEffect(() => {
    return () => {
      resolveSearchAbortRef.current?.abort();
    };
  }, []);

  useEffect(() => {
    initWebVitals(telemetry);
  }, []);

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

  const sessionLoadedRef = useRef<(loadedUserId: string) => Promise<void>>(async () => {});
  const unauthorizedRef = useRef<() => void>(() => {});
  const afterSpinRef = useRef<() => void>(() => {});

  const handleSessionLoaded = useCallback(async (loadedUserId: string) => {
    await sessionLoadedRef.current(loadedUserId);
  }, []);

  const handleUnauthorized = useCallback(() => {
    unauthorizedRef.current();
  }, []);

  const handleAfterSpinComplete = useCallback(() => {
    afterSpinRef.current();
  }, []);

  const auth = useAuth({
    onError: setError,
    onSessionLoaded: handleSessionLoaded,
  });

  const isGuest = !auth.userDetails && guestMode;

  const watchlistsState = useWatchlists({
    userId: auth.userId,
    isGuest,
    onError: setError,
    onUnauthorized: handleUnauthorized,
  });

  const undoStack = useUndoStack({ enabled: !isGuest && auth.userId !== null });
  useUndoShortcuts(undoStack);
  const { clear: clearUndoStack, push: pushUndo } = undoStack;

  useEffect(() => {
    clearUndoStack();
  }, [auth.userId, isGuest, clearUndoStack]);

  const buildSeenLabel = useCallback(
    (targetSeen: boolean, title: string | null): string => {
      if (title) {
        return t(targetSeen ? 'undo.markedSeen' : 'undo.markedUnseen', { title });
      }
      return t(targetSeen ? 'undo.markedSeenGeneric' : 'undo.markedUnseenGeneric');
    },
    [t],
  );

  const buildProgressLabel = useCallback(
    (targetStarted: boolean, title: string | null): string => {
      if (title) {
        return t(targetStarted ? 'undo.startedProgress' : 'undo.clearedProgress', { title });
      }
      return t(targetStarted ? 'undo.startedProgressGeneric' : 'undo.clearedProgressGeneric');
    },
    [t],
  );

  const buildReviewAction = useCallback(
    (item: MediaItemResponse) => ({
      label: t('review.promptAction'),
      onClick: () => setReviewModalItem(item),
    }),
    [t],
  );

  const effectiveWatchRegion = isGuest
    ? (guestWatchRegion ?? detectBrowserWatchRegion())
    : (auth.userDetails?.watchRegion ?? detectBrowserWatchRegion());
  const effectiveSubscriptions = isGuest
    ? guestSubscriptions
    : (auth.userDetails?.subscriptions ?? EMPTY_SUBSCRIPTIONS);
  const filterSubscriptionRegionLabel = useMemo(() => {
    if (effectiveSubscriptions.length === 0) return effectiveWatchRegion;
    const regions = Array.from(new Set(effectiveSubscriptions.map((s) => s.regionCode)));
    return regions.join(', ');
  }, [effectiveSubscriptions, effectiveWatchRegion]);

  const itemsState = useWatchlistItems({
    userId: auth.userId,
    isGuest,
    watchRegion: effectiveWatchRegion,
    subscriptions: effectiveSubscriptions,
    selectedWatchlistId: watchlistsState.selectedWatchlistId,
    metadata: auth.metadata,
    onError: setError,
    onUnauthorized: handleUnauthorized,
    onMeUpdated: auth.refreshMe,
    registerUndo: undoStack.push,
    buildSeenLabel,
    buildProgressLabel,
    buildReviewAction,
  });

  useEffect(() => {
    watchlistItemsRef.current = itemsState.items;
  }, [itemsState.items]);

  const rouletteFilter = useMemo(
    () => ({
      ...itemsState.filter,
      watchRegion: effectiveWatchRegion,
      subscriptions: effectiveSubscriptions,
    }),
    [effectiveSubscriptions, effectiveWatchRegion, itemsState.filter],
  );

  const roulette = useRoulette({
    selectedWatchlistId: watchlistsState.selectedWatchlistId,
    filter: rouletteFilter,
    isGuest,
    onError: setError,
    onUnauthorized: handleUnauthorized,
    onAfterSpinComplete: handleAfterSpinComplete,
  });

  const { hydrateFilterForUser, resetItemsAndFilters } = itemsState;
  const { refreshWatchlists, refreshPublicOnly, resetWatchlists } = watchlistsState;
  const { clearAuthError, clearLocalSession, refreshMe, setLastGeneratedPrompt } = auth;
  const { resetRoulette } = roulette;

  useEffect(() => {
    sessionLoadedRef.current = async (loadedUserId: string) => {
      clearSessionCaches();
      setGuestMode(false);
      hydrateFilterForUser(loadedUserId);
      await refreshWatchlists();
      if (pendingDeepWatchlistIdRef.current) {
        const deepListId = pendingDeepWatchlistIdRef.current;
        pendingDeepWatchlistIdRef.current = null;
        watchlistsState.setSelectedWatchlistId(deepListId);
        setMobileTab('watchlist');
        router.replaceNav(
          { watchlistId: deepListId, mobileTab: 'watchlist' },
          { preserveCurrentPath: true },
        );
      }
    };
  }, [clearSessionCaches, hydrateFilterForUser, refreshWatchlists, router, watchlistsState]);

  useEffect(() => {
    unauthorizedRef.current = () => {
      clearSessionCaches();
      setGuestMode(false);
      clearLocalSession();
      resetWatchlists();
      resetItemsAndFilters();
      resetRoulette();
      setAccountModalOpen(false);
    };
  }, [clearLocalSession, clearSessionCaches, resetItemsAndFilters, resetRoulette, resetWatchlists]);

  useEffect(() => {
    afterSpinRef.current = () => {
      if (isGuest) return;
      setLastGeneratedPrompt(null);
      void refreshMe();
    };
  }, [isGuest, refreshMe, setLastGeneratedPrompt]);

  const handleDeleteWatchlistWithUndo = useCallback(
    async (id: string, name: string) => {
      const ok = await watchlistsState.deleteWatchlist(id, () => resetRoulette());
      if (ok && !isGuest) {
        pushUndo({
          label: t('library.undoDelete', { name }),
          undo: async () => {
            await watchlistsState.restoreWatchlist(id);
          },
          redo: async () => {
            await watchlistsState.deleteWatchlist(id, () => resetRoulette());
          },
        });
      }
      return ok;
    },
    [isGuest, pushUndo, resetRoulette, t, watchlistsState],
  );

  const handleRenameWatchlistWithUndo = useCallback(
    async (id: string, oldName: string, newName: string) => {
      const ok = await watchlistsState.renameWatchlist(id, newName);
      if (ok && !isGuest) {
        pushUndo({
          label: t('library.undoRename', { name: newName }),
          undo: async () => {
            await watchlistsState.renameWatchlist(id, oldName);
          },
          redo: async () => {
            await watchlistsState.renameWatchlist(id, newName);
          },
        });
      }
      return ok;
    },
    [isGuest, pushUndo, t, watchlistsState],
  );

  const handlePinWatchlistWithUndo = useCallback(
    async (id: string, currentlyPinned: boolean) => {
      const target =
        watchlistsState.watchlists.find((w) => w.id === id) ??
        watchlistsState.publicWatchlists.find((w) => w.id === id);
      const name = target?.name ?? 'Watchlist';
      const ok = currentlyPinned
        ? await watchlistsState.unpinWatchlist(id)
        : await watchlistsState.pinWatchlist(id);
      if (ok && !isGuest) {
        pushUndo({
          label: t(currentlyPinned ? 'library.undoUnpin' : 'library.undoPin', { name }),
          undo: async () => {
            if (currentlyPinned) {
              await watchlistsState.pinWatchlist(id);
            } else {
              await watchlistsState.unpinWatchlist(id);
            }
          },
          redo: async () => {
            if (currentlyPinned) {
              await watchlistsState.unpinWatchlist(id);
            } else {
              await watchlistsState.pinWatchlist(id);
            }
          },
        });
      }
      return ok;
    },
    [isGuest, pushUndo, t, watchlistsState],
  );

  const handleSetTagsWithUndo = useCallback(
    async (
      id: string,
      name: string,
      previousTags: WatchlistTagResponse[],
      nextTags: WatchlistTagResponse[],
      previousLinks: WatchlistTagLinkResponse[] = [],
      nextLinks: WatchlistTagLinkResponse[] = [],
    ) => {
      const prevSlugs = previousTags.map((tag) => tag.slug);
      const nextSlugs = nextTags.map((tag) => tag.slug);
      const ok = await watchlistsState.setWatchlistTags(id, nextSlugs, nextLinks);
      if (ok && !isGuest) {
        pushUndo({
          label: t('library.undoTags', { name }),
          undo: async () => {
            await watchlistsState.setWatchlistTags(id, prevSlugs, previousLinks);
          },
          redo: async () => {
            await watchlistsState.setWatchlistTags(id, nextSlugs, nextLinks);
          },
        });
      }
      return ok;
    },
    [isGuest, pushUndo, t, watchlistsState],
  );

  const handleEnterAsGuest = useCallback(() => {
    setError(null);
    clearSessionCaches();
    clearAuthError();
    resetWatchlists();
    resetItemsAndFilters();
    resetRoulette();
    setMobileTab('roulette');
    setGuestMode(true);
    telemetry.trackEvent('guest_pass_activated');
    void refreshPublicOnly();
  }, [clearAuthError, clearSessionCaches, refreshPublicOnly, resetItemsAndFilters, resetRoulette, resetWatchlists]);

  const handleExitGuestToAuth = useCallback(
    (mode: 'login' | 'register') => {
      setError(null);
      clearSessionCaches();
      clearAuthError();
      resetWatchlists();
      resetItemsAndFilters();
      resetRoulette();
      setAuthInitialMode(mode);
      setGuestMode(false);
    },
    [clearAuthError, clearSessionCaches, resetItemsAndFilters, resetRoulette, resetWatchlists],
  );

  const handleLogout = useCallback(async () => {
    await auth.logout();
    clearSessionCaches();
    setGuestMode(false);
    watchlistsState.resetWatchlists();
    itemsState.resetItemsAndFilters();
    roulette.resetRoulette();
    setAccountModalOpen(false);
  }, [auth, clearSessionCaches, itemsState, roulette, watchlistsState]);

  const handleMarkLastSeen = useCallback(
    async (imdbId: string) => {
      auth.setLastGeneratedPrompt(null);
      telemetry.trackEvent('title_action', { action: 'mark_seen', surface: 'last_session' });
      const previousPrompt: MediaItemResponse | null = auth.lastGeneratedPrompt;
      await itemsState.toggleSeen(imdbId, false, {
        title: previousPrompt?.title ?? null,
        item: previousPrompt,
        onUndone: () => auth.setLastGeneratedPrompt(previousPrompt),
        onRedone: () => auth.setLastGeneratedPrompt(null),
      });
    },
    [auth, itemsState],
  );

  const handleExportCsv = useCallback(async () => {
    if (isGuest || !watchlistsState.selectedWatchlistId) {
      return;
    }
    setError(null);
    setExportingCsv(true);
    try {
      const { blob, filename } = await api.exportWatchlistCsv(
        watchlistsState.selectedWatchlistId,
        itemsState.filter,
        itemsState.sortBy,
        itemsState.sortDir,
        itemsState.quickSearch,
      );
      triggerBlobDownload(blob, filename);
    } catch (err: unknown) {
      if (isAbortError(err)) return;
      if (err instanceof ApiError && err.status === 401) {
        handleUnauthorized();
        return;
      }
      setError(getErrorMessage(err));
    } finally {
      setExportingCsv(false);
    }
  }, [
    handleUnauthorized,
    isGuest,
    itemsState.filter,
    itemsState.quickSearch,
    itemsState.sortBy,
    itemsState.sortDir,
    watchlistsState.selectedWatchlistId,
  ]);

  const entryIntentHandledRef = useRef(false);

  const resolveWatchlistName = useCallback(
    (id: string | null) => {
      if (!id) return null;
      return (
        watchlistsState.watchlists.find((w) => w.id === id)?.name ??
        watchlistsState.publicWatchlists.find((w) => w.id === id)?.name ??
        watchlistsState.virtualLists.find((v) => v.id === id)?.kind ??
        null
      );
    },
    [
      watchlistsState.publicWatchlists,
      watchlistsState.virtualLists,
      watchlistsState.watchlists,
    ],
  );

  useEffect(() => {
    if (
      initialWatchlistSyncedRef.current ||
      !watchlistsState.selectedWatchlistId ||
      isAdminRoute
    ) {
      return;
    }
    initialWatchlistSyncedRef.current = true;
    const activeId = watchlistsState.selectedWatchlistId;
    router.replaceNav(
      { watchlistId: activeId },
      { watchlistName: resolveWatchlistName(activeId), preserveCurrentPath: true },
    );
  }, [isAdminRoute, resolveWatchlistName, router, watchlistsState.selectedWatchlistId]);

  useEffect(() => {
    const activeId = watchlistsState.selectedWatchlistId;
    const activeName = resolveWatchlistName(activeId);
    const { lang } = stripLocalePrefix(window.location.pathname || '/');
    syncDocumentSeoHead({
      titleItem: detailsModalItem,
      browseOpen: catalogModalOpen,
      watchlist: activeId && activeName ? { id: activeId, name: activeName } : null,
      lang,
    });
  }, [catalogModalOpen, detailsModalItem, resolveWatchlistName, watchlistsState.selectedWatchlistId]);

  useEffect(() => {
    if (entryIntentHandledRef.current || !auth.authChecked || isAdminRoute) return;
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
      if (!auth.userDetails) {
        setGuestMode(true);
        void refreshPublicOnly();
      }
      void api
        .getMediaDetails(route.mediaId, effectiveWatchRegion)
        .then((resolved) => {
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          setDetailsModalSource('profile');
          setDetailsModalItem(resolved.item);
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
      if (!auth.userDetails) {
        setGuestMode(true);
        void refreshPublicOnly();
      }
      setCatalogModalInitialQuery(route.query);
      setCatalogModalOpen(true);
      router.replaceNav({
        browseOpen: true,
        browseQuery: route.query,
        browseType: route.type,
      });
      return;
    }

    if (route.kind === 'watchlist') {
      if (auth.userDetails) {
        watchlistsState.setSelectedWatchlistId(route.watchlistId);
        setMobileTab('watchlist');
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
              watchlistsState.setSelectedWatchlistId(route.watchlistId);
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
      Boolean(auth.userDetails) &&
      Number.isInteger(parsedTmdbId) &&
      parsedTmdbId > 0 &&
      Boolean(deepTmdbType);
    const canOpenDeepTitle = (validUuid && (Boolean(auth.userDetails) || wantsGuest)) || validTmdb;

    if (!wantsGuest && !wantsRegister && !canOpenDeepTitle) return;
    window.history.replaceState(window.history.state, '', cleanPath);
    if (wantsGuest && !auth.userDetails) {
      setGuestMode(true);
      void refreshPublicOnly();
    }
    if (validUuid && (auth.userDetails || wantsGuest) && deepTitleId) {
      void api
        .getMediaDetails(deepTitleId, effectiveWatchRegion)
        .then((resolved) => {
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          setDetailsModalSource('profile');
          setDetailsModalItem(resolved.item);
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
          setDetailsModalSource('profile');
          setDetailsModalItem(resolved.item);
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
    auth.authChecked,
    auth.userDetails,
    effectiveWatchRegion,
    isAdminRoute,
    refreshPublicOnly,
    resolveWatchlistName,
    router,
    watchlistsState,
  ]);

  const lastTrackedWatchlistRef = useRef<string | null>(null);
  useEffect(() => {
    const selectedId = watchlistsState.selectedWatchlistId;
    if (!selectedId || lastTrackedWatchlistRef.current === selectedId) {
      return;
    }
    const selected =
      watchlistsState.watchlists.find((w) => w.id === selectedId) ??
      watchlistsState.publicWatchlists.find((w) => w.id === selectedId);
    if (!selected) {
      return;
    }
    lastTrackedWatchlistRef.current = selected.id;
    telemetry.trackEvent('watchlist_loaded', {
      mode: isGuest ? 'guest' : 'auth',
      official: String(selected.official),
    });
  }, [isGuest, watchlistsState.publicWatchlists, watchlistsState.selectedWatchlistId, watchlistsState.watchlists]);

  const activeWatchlist = watchlistsState.selectedWatchlistId
    ? (watchlistsState.watchlists.find((w) => w.id === watchlistsState.selectedWatchlistId) ??
      watchlistsState.publicWatchlists.find((w) => w.id === watchlistsState.selectedWatchlistId) ??
      null)
    : null;
  const activeVirtualList =
    !activeWatchlist && watchlistsState.selectedWatchlistId
      ? (watchlistsState.virtualLists.find((v) => v.id === watchlistsState.selectedWatchlistId) ??
        null)
      : null;
  const activeWatchlistTitle = activeWatchlist
    ? activeWatchlist.name
    : activeVirtualList
      ? activeVirtualList.kind === 'SEEN'
        ? t('watchlist.virtualSeen')
        : activeVirtualList.kind === 'IN_PROGRESS'
          ? t('watchlist.virtualInProgress')
          : t('watchlist.virtualReviewed')
      : undefined;
  const activeWatchlistOwner = activeWatchlist?.ownerName || undefined;

  const ownedWatchlists = useMemo(
    () => watchlistsState.watchlists.filter((w) => w.owned && !w.official),
    [watchlistsState.watchlists],
  );
  const selectedOwnedWatchlist = useMemo(
    () => ownedWatchlists.find((w) => w.id === watchlistsState.selectedWatchlistId) ?? null,
    [ownedWatchlists, watchlistsState.selectedWatchlistId],
  );

  const reloadActiveWatchlistIfAffected = useCallback(
    (affectedIds: string[]) => {
      if (
        watchlistsState.selectedWatchlistId &&
        affectedIds.includes(watchlistsState.selectedWatchlistId)
      ) {
        void itemsState.loadItems();
      }
    },
    [itemsState, watchlistsState.selectedWatchlistId],
  );

  const applyWatchlistUpdateToCaches = useCallback(
    (mediaId: string, updater: (prev: string[]) => string[]) => {
      let nextIds: string[] = [];
      let hadCached = false;
      updateCachedContainingWatchlists(mediaId, (prev) => {
        hadCached = true;
        nextIds = updater(prev);
        return nextIds;
      });
      setCatalogWatchlistOverrides((prev) => {
        const rowFallback = watchlistItemsRef.current.find(
          (row) => row.item.id === mediaId,
        )?.inOwnedWatchlistIds;
        const base = prev[mediaId] ?? (hadCached ? nextIds : (rowFallback ?? nextIds));
        const updated = updater(base);
        syncCatalogBrowseWatchlists(mediaId, updated);
        return { ...prev, [mediaId]: updated };
      });
    },
    [],
  );

  const handleToggleItemInWatchlistWithUndo = useCallback(
    async (
      watchlist: WatchlistResponse,
      mediaId: string,
      title: string,
      currentlyInList: boolean,
    ): Promise<boolean> => {
      const ok = currentlyInList
        ? await watchlistsState.removeWatchlistItem(watchlist.id, mediaId)
        : await watchlistsState.addWatchlistItem(watchlist.id, mediaId);
      if (!ok) return false;
      applyWatchlistUpdateToCaches(mediaId, (prev) =>
        currentlyInList
          ? prev.filter((id) => id !== watchlist.id)
          : prev.includes(watchlist.id)
            ? prev
            : [...prev, watchlist.id],
      );
      reloadActiveWatchlistIfAffected([watchlist.id]);
      telemetry.trackEvent('title_action', {
        action: currentlyInList ? 'remove_from_watchlist' : 'add_to_watchlist',
        surface: 'title_viewer',
      });
      if (!isGuest) {
        pushUndo({
          label: t(currentlyInList ? 'undo.removedFromWatchlist' : 'undo.addedToWatchlist', {
            title,
            name: watchlist.name,
          }),
          undo: async () => {
            if (currentlyInList) {
              await watchlistsState.addWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.includes(watchlist.id) ? prev : [...prev, watchlist.id],
              );
            } else {
              await watchlistsState.removeWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.filter((id) => id !== watchlist.id),
              );
            }
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
          redo: async () => {
            if (currentlyInList) {
              await watchlistsState.removeWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.filter((id) => id !== watchlist.id),
              );
            } else {
              await watchlistsState.addWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.includes(watchlist.id) ? prev : [...prev, watchlist.id],
              );
            }
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
        });
      }
      return true;
    },
    [applyWatchlistUpdateToCaches, isGuest, pushUndo, reloadActiveWatchlistIfAffected, t, watchlistsState],
  );

  const handleSaveWatchlistMembershipWithUndo = useCallback(
    async (
      mediaId: string,
      title: string,
      previousIds: string[],
      nextIds: string[],
    ): Promise<string[] | null> => {
      const updated = await watchlistsState.syncMediaWatchlists(mediaId, nextIds);
      if (!updated) return null;
      applyWatchlistUpdateToCaches(mediaId, () => updated);
      const touched = Array.from(new Set([...previousIds, ...updated]));
      reloadActiveWatchlistIfAffected(touched);
      telemetry.trackEvent('title_action', {
        action: 'sync_watchlists',
        surface: 'title_viewer',
      });
      if (!isGuest) {
        pushUndo({
          label: t('undo.updatedWatchlists', { title }),
          undo: async () => {
            const reverted = await watchlistsState.syncMediaWatchlists(mediaId, previousIds);
            if (reverted) {
              applyWatchlistUpdateToCaches(mediaId, () => reverted);
            }
            reloadActiveWatchlistIfAffected(touched);
          },
          redo: async () => {
            const reapplied = await watchlistsState.syncMediaWatchlists(mediaId, nextIds);
            if (reapplied) {
              applyWatchlistUpdateToCaches(mediaId, () => reapplied);
            }
            reloadActiveWatchlistIfAffected(touched);
          },
        });
      }
      return updated;
    },
    [applyWatchlistUpdateToCaches, isGuest, pushUndo, reloadActiveWatchlistIfAffected, t, watchlistsState],
  );

  const handleRemoveWatchlistItemWithUndo = useCallback(
    async (item: MediaItemResponse) => {
      if (!selectedOwnedWatchlist) return;
      const watchlist = selectedOwnedWatchlist;
      const ok = await watchlistsState.removeWatchlistItem(watchlist.id, item.id);
      if (!ok) return;
      applyWatchlistUpdateToCaches(item.id, (prev) =>
        prev.filter((id) => id !== watchlist.id),
      );
      reloadActiveWatchlistIfAffected([watchlist.id]);
      telemetry.trackEvent('title_action', {
        action: 'remove_from_watchlist',
        surface: 'cinematheque',
      });
      if (!isGuest) {
        pushUndo({
          label: t('undo.removedFromWatchlist', { title: item.title, name: watchlist.name }),
          undo: async () => {
            await watchlistsState.addWatchlistItem(watchlist.id, item.id);
            applyWatchlistUpdateToCaches(item.id, (prev) =>
              prev.includes(watchlist.id) ? prev : [...prev, watchlist.id],
            );
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
          redo: async () => {
            await watchlistsState.removeWatchlistItem(watchlist.id, item.id);
            applyWatchlistUpdateToCaches(item.id, (prev) =>
              prev.filter((id) => id !== watchlist.id),
            );
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
        });
      }
    },
    [applyWatchlistUpdateToCaches, isGuest, pushUndo, reloadActiveWatchlistIfAffected, selectedOwnedWatchlist, t, watchlistsState],
  );

  const openWatchlistPickerForMedia = useCallback(
    async (mediaId: string, title: string) => {
      if (isGuest) return;
      const overrideIds = catalogWatchlistOverrides[mediaId];
      if (overrideIds !== undefined) {
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: overrideIds,
        });
        return;
      }
      const cached = getCachedMediaDetails(mediaId, effectiveWatchRegion);
      const cachedIds = cached?.userState?.containingWatchlistIds;
      if (cachedIds !== undefined) {
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: cachedIds,
        });
        return;
      }
      const rowOwnedIds = watchlistItemsRef.current.find(
        (row) => row.item.id === mediaId,
      )?.inOwnedWatchlistIds;
      if (rowOwnedIds !== undefined) {
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: rowOwnedIds,
        });
        return;
      }
      if (openingPickerMediaIdRef.current === mediaId) return;
      openingPickerMediaIdRef.current = mediaId;
      try {
        const details = await api.getMediaDetails(mediaId, effectiveWatchRegion);
        seedMediaDetailsCache(details, effectiveWatchRegion);
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: details.userState?.containingWatchlistIds ?? [],
        });
      } catch (err) {
        setError(getErrorMessage(err));
      } finally {
        if (openingPickerMediaIdRef.current === mediaId) {
          openingPickerMediaIdRef.current = null;
        }
      }
    },
    [catalogWatchlistOverrides, effectiveWatchRegion, isGuest],
  );

  const handleOpenMediaWatchlistPicker = useCallback(
    (item: MediaItemResponse) => {
      void openWatchlistPickerForMedia(item.id, item.title);
    },
    [openWatchlistPickerForMedia],
  );

  const handleOpenCatalogWatchlistPicker = useCallback(
    async (
      item: CatalogSearchItemResponse,
      options?: { resolveMembership?: boolean },
    ) => {
      if (isGuest) return;
      let mediaId = item.mediaId;
      let containingIds: string[];
      if (mediaId) {
        if (options?.resolveMembership) {
          await openWatchlistPickerForMedia(mediaId, item.title);
          return;
        }
        containingIds = catalogWatchlistOverrides[mediaId] ?? item.inOwnedWatchlistIds;
      } else {
        if (!item.tmdbId) return;
        const key = getSearchItemKey(item);
        setResolvingSearchKey(key);
        try {
          telemetry.trackEvent('title_action', { action: 'resolve_tmdb', surface: 'catalog_search' });
          const resolved = await api.resolveTmdbMedia(
            item.tmdbId,
            item.mediaType,
            effectiveWatchRegion,
          );
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          mediaId = resolved.item.id;
          containingIds =
            catalogWatchlistOverrides[mediaId] ??
            resolved.userState?.containingWatchlistIds ??
            [];
          setCatalogModalItems((prev) =>
            prev.map((entry) =>
              entry.mediaId === null &&
              entry.tmdbId === item.tmdbId &&
              entry.mediaType === item.mediaType
                ? {
                    ...entry,
                    mediaId,
                    inLocalCatalog: true,
                    inOwnedWatchlistIds: containingIds,
                  }
                : entry,
            ),
          );
        } catch (err) {
          setError(getErrorMessage(err));
          return;
        } finally {
          setResolvingSearchKey(null);
        }
      }
      setWatchlistPickerTarget({
        mediaId,
        title: item.title,
        containingWatchlistIds: containingIds,
      });
    },
    [catalogWatchlistOverrides, effectiveWatchRegion, isGuest, openWatchlistPickerForMedia],
  );

  const handleToggleCatalogItemInWatchlist = useCallback(
    async (item: CatalogSearchItemResponse): Promise<CatalogSearchItemResponse | null> => {
      if (isGuest || !selectedOwnedWatchlist) return null;
      let mediaId = item.mediaId;
      if (!mediaId) {
        if (!item.tmdbId) return null;
        try {
          telemetry.trackEvent('title_action', { action: 'resolve_tmdb', surface: 'catalog_search' });
          const resolved = await api.resolveTmdbMedia(
            item.tmdbId,
            item.mediaType,
            effectiveWatchRegion,
          );
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          mediaId = resolved.item.id;
        } catch (err) {
          setError(getErrorMessage(err));
          return null;
        }
      }
      const existingIds = catalogWatchlistOverrides[mediaId] ?? item.inOwnedWatchlistIds;
      const currentlyIn = existingIds.includes(selectedOwnedWatchlist.id);
      const ok = await handleToggleItemInWatchlistWithUndo(
        selectedOwnedWatchlist,
        mediaId,
        item.title,
        currentlyIn,
      );
      if (!ok) return null;
      const nextIds = currentlyIn
        ? existingIds.filter((id: string) => id !== selectedOwnedWatchlist.id)
        : existingIds.includes(selectedOwnedWatchlist.id)
          ? existingIds
          : [...existingIds, selectedOwnedWatchlist.id];
      return {
        ...item,
        mediaId,
        inLocalCatalog: true,
        inOwnedWatchlistIds: nextIds,
      };
    },
    [
      catalogWatchlistOverrides,
      effectiveWatchRegion,
      handleToggleItemInWatchlistWithUndo,
      isGuest,
      selectedOwnedWatchlist,
    ],
  );

  const handleToggleCatalogItemSeen = useCallback(
    async (
      item: CatalogSearchItemResponse,
      currentlySeen: boolean,
    ): Promise<CatalogSearchItemResponse | null> => {
      if (isGuest) return null;
      let mediaId = item.mediaId;
      let targetItem: MediaItemResponse;
      if (!mediaId) {
        if (!item.tmdbId) return null;
        try {
          telemetry.trackEvent('title_action', { action: 'resolve_tmdb', surface: 'catalog_search' });
          const resolved = await api.resolveTmdbMedia(
            item.tmdbId,
            item.mediaType,
            effectiveWatchRegion,
          );
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          mediaId = resolved.item.id;
          targetItem = resolved.item;
        } catch (err) {
          setError(getErrorMessage(err));
          return null;
        }
      } else {
        targetItem = {
          id: mediaId,
          imdbId: null,
          tmdbId: item.tmdbId,
          title: item.title,
          originalTitle: null,
          director: '',
          releaseYear: item.releaseYear,
          rating: item.rating,
          runtimeMinutes: null,
          numVotes: null,
          posterPath: item.posterPath,
          mediaType: item.mediaType,
          imdbUrl: null,
          genres: item.genres,
        };
      }
      await itemsState.toggleSeen(mediaId, currentlySeen, {
        title: item.title,
        item: targetItem,
        wasInProgress:
          auth.userDetails?.inProgressItems?.some((entry) => entry.id === mediaId) ?? false,
      });
      return {
        ...item,
        mediaId,
        inLocalCatalog: true,
      };
    },
    [auth.userDetails?.inProgressItems, effectiveWatchRegion, isGuest, itemsState],
  );

  const handleSelectSearchResult = useCallback(
    async (result: CatalogSearchItemResponse) => {
      setError(null);
      resolveSearchAbortRef.current?.abort();
      resolveSearchAbortRef.current = null;
      if (result.mediaId) {
        const nextItem: MediaItemResponse = {
          id: result.mediaId,
          imdbId: null,
          tmdbId: result.tmdbId,
          title: result.title,
          originalTitle: result.originalTitle,
          director: '',
          releaseYear: result.releaseYear,
          rating: result.rating,
          runtimeMinutes: result.runtimeMinutes ?? null,
          numVotes: null,
          imdbRating: result.imdbRating,
          tmdbRating: result.tmdbRating,
          appRating: result.appRating,
          appRatingCount: result.appRatingCount ?? undefined,
          userRating: result.userRating ?? null,
          posterPath: result.posterPath,
          overview: result.overview,
          mediaType: result.mediaType,
          imdbUrl: null,
          genres: result.genres ?? [],
        };
        setDetailsModalSource('search');
        setDetailsModalItem(nextItem);
        router.pushNav(
          { titleId: nextItem.id, browseOpen: true },
          { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
        );
        return;
      }
      if (isGuest || !result.tmdbId) {
        return;
      }
      const key = getSearchItemKey(result);
      const controller = new AbortController();
      resolveSearchAbortRef.current = controller;
      setResolvingSearchKey(key);
      try {
        telemetry.trackEvent('title_action', { action: 'resolve_tmdb', surface: 'catalog_search' });
        const resolved = await api.resolveTmdbMedia(
          result.tmdbId,
          result.mediaType,
          effectiveWatchRegion,
          controller.signal,
        );
        if (controller.signal.aborted) {
          return;
        }
        seedMediaDetailsCache(resolved, effectiveWatchRegion);
        setDetailsModalSource('search');
        setDetailsModalItem(resolved.item);
        router.pushNav(
          { titleId: resolved.item.id, browseOpen: true },
          { titleName: resolved.item.title, releaseYear: resolved.item.releaseYear },
        );
      } catch (err: unknown) {
        if (!isAbortError(err) && !controller.signal.aborted) {
          setError(getErrorMessage(err));
        }
      } finally {
        if (resolveSearchAbortRef.current === controller) {
          resolveSearchAbortRef.current = null;
          setResolvingSearchKey(null);
        }
      }
    },
    [effectiveWatchRegion, isGuest, router],
  );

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

  const anyModalOpen = Boolean(
    accountModalOpen ||
      libraryModalOpen ||
      reviewModalItem ||
      detailsModalItem ||
      catalogModalOpen ||
      watchlistPickerTarget ||
      watchlistsState.pendingUpdate,
  );

  const { swipeHandlers } = useSwipeTabs({
    onSwipeLeft: handleSwipeLeft,
    onSwipeRight: handleSwipeRight,
    disabled: roulette.reelSpinning || anyModalOpen,
  });

  const seenItemsList = auth.userDetails?.seenItems;
  const inProgressItemsList = auth.userDetails?.inProgressItems;

  const seenSet = useMemo(
    () => new Set(seenItemsList?.map((item) => item.id) ?? []),
    [seenItemsList],
  );
  const inProgressSet = useMemo(
    () => new Set(inProgressItemsList?.map((item) => item.id) ?? []),
    [inProgressItemsList],
  );
  const recentSeen = useMemo(() => seenItemsList?.slice(0, 5) ?? [], [seenItemsList]);

  const totalSeenCount = seenItemsList?.length ?? 0;
  const profileStats = useMemo(
    () => ({
      totalSeen: totalSeenCount,
      seenInWatchlist: Math.max(0, itemsState.totalItems - itemsState.unseenCount),
      watchlistTotal: itemsState.totalItems,
      topGenre: itemsState.topGenre,
    }),
    [itemsState.topGenre, itemsState.totalItems, itemsState.unseenCount, totalSeenCount],
  );

  const watchlistBarStats = useMemo(
    () =>
      watchlistsState.selectedWatchlistId
        ? {
            total: itemsState.totalItems,
            unseenCount: itemsState.unseenCount,
            avgRating: itemsState.avgRating !== null ? itemsState.avgRating.toFixed(1) : null,
            topGenre: itemsState.topGenre,
          }
        : null,
    [
      itemsState.avgRating,
      itemsState.topGenre,
      itemsState.totalItems,
      itemsState.unseenCount,
      watchlistsState.selectedWatchlistId,
    ],
  );

  const fallbackCandidates = useMemo(
    () => itemsState.items.map((row) => row.item),
    [itemsState.items],
  );
  const pickCardCandidates =
    roulette.reelCandidates.length > 0 ? roulette.reelCandidates : fallbackCandidates;

  const detailsWatchlistIndex = useMemo(
    () =>
      detailsModalItem && detailsModalSource === 'cinematheque'
        ? itemsState.items.findIndex((row) => row.item.id === detailsModalItem.id)
        : -1,
    [detailsModalItem, detailsModalSource, itemsState.items],
  );
  const detailsCatalogIndex = useMemo(
    () =>
      detailsModalItem && detailsModalSource === 'search'
        ? catalogModalItems.findIndex(
            (entry) =>
              (entry.mediaId && entry.mediaId === detailsModalItem.id) ||
              (entry.tmdbId !== null &&
                detailsModalItem.tmdbId !== null &&
                entry.tmdbId === detailsModalItem.tmdbId &&
                entry.mediaType === detailsModalItem.mediaType),
          )
        : -1,
    [catalogModalItems, detailsModalItem, detailsModalSource],
  );
  const detailsHasPrev = detailsWatchlistIndex > 0 || detailsCatalogIndex > 0;
  const detailsHasNext =
    (detailsWatchlistIndex >= 0 && detailsWatchlistIndex < itemsState.items.length - 1) ||
    (detailsCatalogIndex >= 0 && detailsCatalogIndex < catalogModalItems.length - 1);

  const detailsPrefetchIds = useMemo(() => {
    if (detailsWatchlistIndex >= 0) {
      return itemsState.items
        .slice(Math.max(0, detailsWatchlistIndex - 1), detailsWatchlistIndex + 2)
        .filter((row) => row.item.id !== detailsModalItem?.id)
        .map((row) => row.item.id);
    }
    if (detailsCatalogIndex >= 0) {
      return catalogModalItems
        .slice(Math.max(0, detailsCatalogIndex - 1), detailsCatalogIndex + 2)
        .map((entry) => entry.mediaId)
        .filter((id): id is string => Boolean(id) && id !== detailsModalItem?.id);
    }
    return [];
  }, [catalogModalItems, detailsCatalogIndex, detailsModalItem?.id, detailsWatchlistIndex, itemsState.items]);

  const handleOpenProfileDetails = useCallback(
    (item: MediaItemResponse) => handleOpenDetails(item, 'profile'),
    [handleOpenDetails],
  );
  const handleOpenPickDetails = useCallback(
    (item: MediaItemResponse) => handleOpenDetails(item, 'pick_card'),
    [handleOpenDetails],
  );
  const handleOpenCinemathequeDetails = useCallback(
    (item: MediaItemResponse) => handleOpenDetails(item, 'cinematheque'),
    [handleOpenDetails],
  );
  const handleDismissError = useCallback(() => setError(null), []);
  const handleOpenAccountModal = useCallback(() => {
    setAccountModalOpen(true);
  }, []);
  const handleOpenLibraryImport = useCallback(() => {
    setImportModalSource('letterboxd');
  }, []);
  const handleOpenSettingsImport = useCallback(() => {
    setImportModalSource('androlling');
  }, []);
  const handleOpenLibraryModal = useCallback(() => {
    setLibraryInitialTab('tree');
    setLibraryMixerPreset(null);
    setLibraryModalOpen(true);
  }, []);
  const handleSaveFilteredSlice = useCallback(() => {
    if (isGuest || !watchlistsState.selectedWatchlistId) return;
    setLibraryInitialTab('mixer');
    setLibraryMixerPreset({
      mode: 'FILTER_SLICE',
      sourceAId: watchlistsState.selectedWatchlistId,
      autoPreview: true,
    });
    setLibraryModalOpen(true);
  }, [isGuest, watchlistsState.selectedWatchlistId]);
  const handleApplyWatchlistOperationWithUndo = useCallback(
    async (req: WatchlistOperationRequest): Promise<WatchlistOperationApplyResponse | null> => {
      if (isGuest) return null;
      setError(null);
      try {
        const res = await api.applyWatchlistOperation(req);
        clearMediaDetailsCache();
        clearCatalogBrowseCache();
        setCatalogWatchlistOverrides({});
        await watchlistsState.refreshWatchlists();
        const targetId = res.watchlist.id;
        const targetName = res.watchlist.name;

        if (res.createdNewWatchlist) {
          watchlistsState.setSelectedWatchlistId(targetId);
          roulette.setPicked(null);
          router.pushNav({ watchlistId: targetId }, { watchlistName: targetName });
          pushUndo({
            label: t('undo.mixerCreated', { name: targetName, count: res.watchlist.itemCount }),
            undo: async () => {
              await watchlistsState.deleteWatchlist(targetId, () => roulette.setPicked(null));
              clearMediaDetailsCache();
              clearCatalogBrowseCache();
              setCatalogWatchlistOverrides({});
            },
            redo: async () => {
              await watchlistsState.restoreWatchlist(targetId);
              clearMediaDetailsCache();
              clearCatalogBrowseCache();
              setCatalogWatchlistOverrides({});
            },
          });
        } else {
          reloadActiveWatchlistIfAffected([targetId]);
          if (res.addedMediaIds.length > 0) {
            const addedIds = res.addedMediaIds;
            pushUndo({
              label: t('undo.mixerAdded', { count: addedIds.length, name: targetName }),
              undo: async () => {
                await api.patchWatchlistItems(targetId, { remove: addedIds });
                clearMediaDetailsCache();
                clearCatalogBrowseCache();
                setCatalogWatchlistOverrides({});
                await watchlistsState.refreshWatchlists();
                reloadActiveWatchlistIfAffected([targetId]);
              },
              redo: async () => {
                await api.patchWatchlistItems(targetId, { add: addedIds });
                clearMediaDetailsCache();
                clearCatalogBrowseCache();
                setCatalogWatchlistOverrides({});
                await watchlistsState.refreshWatchlists();
                reloadActiveWatchlistIfAffected([targetId]);
              },
            });
          }
        }
        return res;
      } catch (err: unknown) {
        if (err instanceof ApiError && err.status === 401) {
          handleUnauthorized();
          return null;
        }
        setError(getErrorMessage(err));
        return null;
      }
    },
    [
      handleUnauthorized,
      isGuest,
      pushUndo,
      reloadActiveWatchlistIfAffected,
      roulette,
      router,
      t,
      watchlistsState,
    ],
  );
  const handleDismissPrompt = useCallback(() => setLastGeneratedPrompt(null), [setLastGeneratedPrompt]);
  const handleOpenCatalogModal = useCallback(
    (initialQ: string) => {
      setCatalogModalInitialQuery(initialQ);
      setCatalogModalOpen(true);
      router.pushNav({ browseOpen: true, browseQuery: initialQ, titleId: null });
    },
    [router],
  );
  const handleClearCatalogQuery = useCallback(() => {
    setCatalogModalInitialQuery('');
    setCatalogClearQueryNonce((n) => n + 1);
    router.replaceNav({ browseQuery: '' });
  }, [router]);
  const handleCloseCatalogModal = useCallback(() => {
    setCatalogModalOpen(false);
    setCatalogSearchRequest(null);
    const activeId = watchlistsState.selectedWatchlistId;
    router.navigateBackOrFallback(
      { browseOpen: false, browseQuery: '', titleId: null },
      { watchlistName: resolveWatchlistName(activeId) },
    );
  }, [resolveWatchlistName, router, watchlistsState.selectedWatchlistId]);
  const handleSelectWatchlistFromBar = useCallback(
    (id: string | null) => {
      watchlistsState.setSelectedWatchlistId(id);
      roulette.setPicked(null);
      router.pushNav({ watchlistId: id }, { watchlistName: resolveWatchlistName(id) });
    },
    [resolveWatchlistName, roulette, router, watchlistsState],
  );
  const handleUnsubscribeFromBar = useCallback(
    (id: string) => watchlistsState.unsubscribe(id, () => roulette.setPicked(null)),
    [roulette, watchlistsState],
  );
  const handleSelectCatalogResultSync = useCallback(
    (result: CatalogSearchItemResponse) => {
      void handleSelectSearchResult(result);
    },
    [handleSelectSearchResult],
  );

  const pickedIsSeen = roulette.picked ? seenSet.has(roulette.picked.id) : false;
  const pickedIsInProgress = roulette.picked ? inProgressSet.has(roulette.picked.id) : false;

  const handlePickToggleSeen = useCallback(
    (id: string, currentlySeen: boolean) =>
      itemsState.toggleSeen(id, currentlySeen, {
        title: roulette.picked?.title,
        item: roulette.picked,
        wasInProgress: pickedIsInProgress,
      }),
    [itemsState, pickedIsInProgress, roulette.picked],
  );
  const handlePickToggleProgress = useCallback(
    (id: string, currentlyInProgress: boolean) =>
      itemsState.toggleProgress(id, currentlyInProgress, {
        title: roulette.picked?.title,
      }),
    [itemsState, roulette.picked?.title],
  );

  const handleCloseDetails = useCallback(() => {
    setDetailsModalItem(null);
    setDetailsModalSource(null);
    const activeId = watchlistsState.selectedWatchlistId;
    router.navigateBackOrFallback(
      { titleId: null },
      { watchlistName: resolveWatchlistName(activeId) },
    );
  }, [resolveWatchlistName, router, watchlistsState.selectedWatchlistId]);
  const handlePrevWatchlistDetails = useCallback(() => {
    if (detailsWatchlistIndex > 0) {
      const nextItem = itemsState.items[detailsWatchlistIndex - 1].item;
      setDetailsModalItem(nextItem);
      router.replaceNav(
        { titleId: nextItem.id },
        { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
      );
    }
  }, [detailsWatchlistIndex, itemsState.items, router]);
  const handleNextWatchlistDetails = useCallback(() => {
    if (detailsWatchlistIndex >= 0 && detailsWatchlistIndex < itemsState.items.length - 1) {
      const nextItem = itemsState.items[detailsWatchlistIndex + 1].item;
      setDetailsModalItem(nextItem);
      router.replaceNav(
        { titleId: nextItem.id },
        { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
      );
    }
  }, [detailsWatchlistIndex, itemsState.items, router]);
  const replaceDetailsFromCatalog = useCallback(
    async (result: CatalogSearchItemResponse) => {
      if (result.mediaId) {
        const nextItem: MediaItemResponse = {
          id: result.mediaId,
          imdbId: null,
          tmdbId: result.tmdbId,
          title: result.title,
          originalTitle: result.originalTitle,
          director: '',
          releaseYear: result.releaseYear,
          rating: result.rating,
          runtimeMinutes: result.runtimeMinutes ?? null,
          numVotes: null,
          imdbRating: result.imdbRating,
          tmdbRating: result.tmdbRating,
          appRating: result.appRating,
          appRatingCount: result.appRatingCount ?? undefined,
          userRating: result.userRating ?? null,
          posterPath: result.posterPath,
          overview: result.overview,
          mediaType: result.mediaType,
          imdbUrl: null,
          genres: result.genres ?? [],
        };
        setDetailsModalItem(nextItem);
        router.replaceNav(
          { titleId: nextItem.id, browseOpen: true },
          { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
        );
        return;
      }
      if (!isGuest && result.tmdbId) {
        const resolved = await api.resolveTmdbMedia(
          result.tmdbId,
          result.mediaType,
          effectiveWatchRegion,
        );
        seedMediaDetailsCache(resolved, effectiveWatchRegion);
        setDetailsModalItem(resolved.item);
        router.replaceNav(
          { titleId: resolved.item.id, browseOpen: true },
          { titleName: resolved.item.title, releaseYear: resolved.item.releaseYear },
        );
      }
    },
    [effectiveWatchRegion, isGuest, router],
  );
  const handlePrevCatalogDetails = useCallback(() => {
    if (detailsCatalogIndex > 0) {
      void replaceDetailsFromCatalog(catalogModalItems[detailsCatalogIndex - 1]);
    }
  }, [catalogModalItems, detailsCatalogIndex, replaceDetailsFromCatalog]);
  const handleNextCatalogDetails = useCallback(() => {
    if (detailsCatalogIndex >= 0 && detailsCatalogIndex < catalogModalItems.length - 1) {
      void replaceDetailsFromCatalog(catalogModalItems[detailsCatalogIndex + 1]);
    }
  }, [catalogModalItems, detailsCatalogIndex, replaceDetailsFromCatalog]);

  const handleDetailsToggleSeen = useCallback(
    (mediaId: string, currentlySeen: boolean) =>
      itemsState.toggleSeen(mediaId, currentlySeen, {
        title: detailsModalItem?.title,
        item: detailsModalItem,
        wasInProgress: detailsModalItem ? inProgressSet.has(detailsModalItem.id) : false,
      }),
    [detailsModalItem, inProgressSet, itemsState],
  );
  const handleDetailsToggleProgress = useCallback(
    (mediaId: string, currentlyInProgress: boolean) =>
      itemsState.toggleProgress(mediaId, currentlyInProgress, {
        title: detailsModalItem?.title,
      }),
    [detailsModalItem?.title, itemsState],
  );
  const handleSelectTagFromViewer = useCallback(
    (slug: string) => {
      itemsState.setFilter((prev) => ({ ...prev, query: `tag:${slug}` }));
      setCatalogModalOpen(false);
      router.replaceNav(
        { browseOpen: false, browseQuery: '', titleId: null },
        { watchlistName: resolveWatchlistName(watchlistsState.selectedWatchlistId) },
      );
    },
    [itemsState, resolveWatchlistName, router, watchlistsState.selectedWatchlistId],
  );
  const handleSearchCatalogFieldFromViewer = useCallback(
    (fieldQuery: string) => {
      setDetailsModalItem(null);
      setDetailsModalSource(null);
      setCatalogSearchRequest({
        query: fieldQuery,
        disableFilters: true,
        nonce: Date.now(),
      });
      setCatalogModalOpen(true);
      router.pushNav({ titleId: null, browseOpen: true, browseQuery: fieldQuery });
    },
    [router],
  );

  const activePopTitleReqRef = useRef(0);
  useEffect(() => {
    popNavHandlerRef.current = (next: AppNavSnapshot) => {
      setMobileTab(next.mobileTab);
      if (next.watchlistId !== watchlistsState.selectedWatchlistId) {
        watchlistsState.setSelectedWatchlistId(next.watchlistId);
        roulette.setPicked(null);
      }
      if (next.browseOpen) {
        setCatalogModalInitialQuery(next.browseQuery);
        if (catalogModalOpen && next.browseQuery) {
          setCatalogSearchRequest({
            query: next.browseQuery,
            disableFilters: true,
            nonce: Date.now(),
          });
        }
        setCatalogModalOpen(true);
      } else {
        setCatalogModalOpen(false);
        setCatalogSearchRequest(null);
      }
      if (next.titleId === null) {
        activePopTitleReqRef.current += 1;
        setDetailsModalItem(null);
        setDetailsModalSource(null);
        return;
      }
      if (detailsModalItem?.id === next.titleId) {
        return;
      }
      const reqId = activePopTitleReqRef.current + 1;
      activePopTitleReqRef.current = reqId;
      const localMatch =
        itemsState.items.find((row) => row.item.id === next.titleId)?.item ??
        (roulette.picked?.id === next.titleId ? roulette.picked : null) ??
        auth.userDetails?.seenItems?.find((entry) => entry.id === next.titleId) ??
        auth.userDetails?.inProgressItems?.find((entry) => entry.id === next.titleId) ??
        null;
      if (localMatch) {
        setDetailsModalSource(next.browseOpen ? 'search' : 'cinematheque');
        setDetailsModalItem(localMatch);
        return;
      }
      void api
        .getMediaDetails(next.titleId, effectiveWatchRegion)
        .then((resolved) => {
          if (activePopTitleReqRef.current !== reqId) return;
          seedMediaDetailsCache(resolved, effectiveWatchRegion);
          setDetailsModalSource(next.browseOpen ? 'search' : 'profile');
          setDetailsModalItem(resolved.item);
        })
        .catch((err) => {
          if (activePopTitleReqRef.current !== reqId) return;
          setError(getErrorMessage(err));
        });
    };
  }, [
    auth.userDetails?.inProgressItems,
    auth.userDetails?.seenItems,
    catalogModalOpen,
    detailsModalItem?.id,
    effectiveWatchRegion,
    itemsState.items,
    roulette,
    watchlistsState,
  ]);

  if (!auth.authChecked) {
    return (
      <div className="min-h-screen flex items-center justify-center text-sm font-bold text-[#FF8DC7]">
        Loading And... Rolling!...
      </div>
    );
  }

  if (isAdminRoute) {
    return (
      <Suspense
        fallback={
          <div className="min-h-screen flex items-center justify-center text-sm font-bold text-[#00E5FF]">
            Loading Admin...
          </div>
        }
      >
        <AdminPage
          userDetails={auth.userDetails}
          authLoading={!auth.authChecked}
          onBackToApp={navigateToHome}
          initialTab={adminPath.startsWith('/admin/telemetry') ? 'telemetry' : 'operations'}
          onTabChange={(tab) => navigateToAdmin(tab === 'telemetry' ? '/admin/telemetry' : '/admin')}
        />
      </Suspense>
    );
  }

  if (!auth.userDetails && !guestMode) {
    return (
      <AuthPanel
        key={authInitialMode}
        initialMode={authInitialMode}
        onLogin={auth.login}
        onRegister={auth.register}
        onClearError={auth.clearAuthError}
        onEnterAsGuest={handleEnterAsGuest}
        error={auth.authError}
      />
    );
  }

  return (
    <div className="min-h-dvh touch-pan-y lg:touch-auto" {...swipeHandlers}>
      <div className="mx-auto max-w-[1680px] px-4 sm:px-6 lg:px-8 pt-[calc(env(safe-area-inset-top)+1rem)] sm:pt-6 pb-[calc(env(safe-area-inset-bottom)+5.5rem)] lg:pb-6 space-y-4">
        {error && <ErrorBanner message={error} onDismiss={handleDismissError} />}
        {watchlistsState.lastImportReport && (
          <div className="flex items-start justify-between gap-3 rounded-md border-2 border-[#FF7A00] bg-[#240D02] px-4 py-3 text-xs text-orange-100 shadow-[4px_4px_0px_#FF7A00]">
            <div className="space-y-1">
              <p className="font-bold text-[#FFE600]">
                Import summary: {watchlistsState.lastImportReport.linkedCount} linked,{' '}
                {watchlistsState.lastImportReport.newlyCatalogedCount} newly cataloged
                {(watchlistsState.lastImportReport.seenApplied ?? 0) > 0 &&
                  `, ${watchlistsState.lastImportReport.seenApplied} marked seen`}
                {(watchlistsState.lastImportReport.ratingsApplied ?? 0) > 0 &&
                  `, ${watchlistsState.lastImportReport.ratingsApplied} ratings`}
                {(watchlistsState.lastImportReport.reviewsAdded ?? 0) > 0 &&
                  `, ${watchlistsState.lastImportReport.reviewsAdded} diary entries`}
                {`, ${watchlistsState.lastImportReport.skippedItems.length} skipped`}
              </p>
              {watchlistsState.lastImportReport.skippedItems.length > 0 && (
                <ul className="list-disc pl-4 space-y-0.5 text-orange-200/90">
                  {watchlistsState.lastImportReport.skippedItems.slice(0, 8).map((s, idx) => (
                    <li key={`${s.imdbId}-${idx}`}>
                      <span className="font-mono">{s.imdbId || 'N/A'}</span>{' '}
                      {s.title ? `(${s.title})` : ''} ({s.reason})
                    </li>
                  ))}
                  {watchlistsState.lastImportReport.skippedItems.length > 8 && (
                    <li>
                      +{watchlistsState.lastImportReport.skippedItems.length - 8} more skipped
                    </li>
                  )}
                </ul>
              )}
            </div>
            <button
              type="button"
              onClick={watchlistsState.dismissImportReport}
              className="shrink-0 rounded border border-[#FF7A00]/60 px-2 py-1 font-bold text-orange-200 hover:border-[#FFE600] hover:text-[#FFE600]"
            >
              Dismiss
            </button>
          </div>
        )}

        <CatalogSearchBar
          isGuest={isGuest}
          resolvingKey={resolvingSearchKey}
          selectedOwnedWatchlist={selectedOwnedWatchlist}
          watchlistOverrides={catalogWatchlistOverrides}
          seenSet={seenSet}
          onToggleInActiveWatchlist={handleToggleCatalogItemInWatchlist}
          onOpenWatchlistPicker={handleOpenCatalogWatchlistPicker}
          onToggleSeen={handleToggleCatalogItemSeen}
          onSelectResult={handleSelectCatalogResultSync}
          onOpenModal={handleOpenCatalogModal}
          clearQueryNonce={catalogClearQueryNonce}
        />

        <div className="grid grid-cols-1 lg:grid-cols-[270px_1fr_310px] gap-6 items-start">
          <aside className={`${mobileTab === 'profile' ? 'block' : 'hidden'} lg:block order-2 lg:order-1`}>
            {isGuest || !auth.userDetails ? (
              <GuestInfoPanel
                onOpenAuth={handleExitGuestToAuth}
                onOpenWatchSettings={handleOpenAccountModal}
                watchRegion={effectiveWatchRegion}
                pwa={pwa}
              />
            ) : (
              <ProfileBar
                username={auth.userDetails.name}
                onOpenAccount={handleOpenAccountModal}
                onLogout={handleLogout}
                lastGeneratedPrompt={auth.lastGeneratedPrompt}
                recentSeen={recentSeen}
                onMarkLastSeen={handleMarkLastSeen}
                onDismissPrompt={handleDismissPrompt}
                onOpenDetails={handleOpenProfileDetails}
                stats={profileStats}
                pwa={pwa}
              />
            )}
          </aside>

          <main className={`${mobileTab === 'roulette' ? 'block' : 'hidden'} lg:block order-1 lg:order-2 min-w-0`}>
            <section className="neo-panel-purple relative overflow-hidden">
              <BrandHeader compact clapper />

              <FilterPanel
                metadata={auth.metadata}
                filter={itemsState.filter}
                flavor={auth.userDetails?.queryFlavor ?? 'NETFLIX_AND_CHILL'}
                isGuest={isGuest}
                effectiveWatchRegion={filterSubscriptionRegionLabel}
                subscriptionCount={effectiveSubscriptions.length}
                candidateCount={itemsState.totalItems}
                onOpenWatchSettings={handleOpenAccountModal}
                onChange={itemsState.setFilter}
                onReset={itemsState.resetFilter}
              />

              <div className="p-5">
                <PickCard
                  hasWatchlist={Boolean(watchlistsState.selectedWatchlistId)}
                  queryValid={itemsState.queryValidation.valid}
                  isGuest={isGuest}
                  effectiveWatchRegion={effectiveWatchRegion}
                  subscriptions={effectiveSubscriptions}
                  matchedOffers={roulette.pickedMatchedOffers}
                  candidates={pickCardCandidates}
                  candidateCount={itemsState.totalItems}
                  loading={roulette.picking}
                  spinning={roulette.reelSpinning}
                  spinKey={roulette.reelSpinKey}
                  reelWinner={roulette.reelWinner}
                  picked={roulette.picked}
                  pickedIsSeen={pickedIsSeen}
                  pickedIsInProgress={pickedIsInProgress}
                  spinHistory={roulette.spinHistory}
                  onPick={roulette.spin}
                  onSpinComplete={roulette.handleSpinComplete}
                  onSelectFromHistory={roulette.selectFromHistory}
                  onToggleSeen={handlePickToggleSeen}
                  onToggleProgress={handlePickToggleProgress}
                  onOpenReview={!isGuest ? setReviewModalItem : undefined}
                  onOpenDetails={handleOpenPickDetails}
                  onSaveToWatchlists={!isGuest ? handleOpenMediaWatchlistPicker : undefined}
                  watchlistOverrides={!isGuest ? catalogWatchlistOverrides : undefined}
                />
              </div>
            </section>
          </main>

          <aside className={`${mobileTab === 'watchlist' ? 'block' : 'hidden'} lg:block order-3 space-y-4`}>
            <WatchlistBar
              watchlists={watchlistsState.watchlists}
              publicWatchlists={watchlistsState.publicWatchlists}
              virtualLists={watchlistsState.virtualLists}
              selectedWatchlistId={watchlistsState.selectedWatchlistId}
              isGuest={isGuest}
              onSelectWatchlist={handleSelectWatchlistFromBar}
              onOpenLibrary={handleOpenLibraryModal}
              onSubscribePublic={watchlistsState.subscribePublic}
              onUnsubscribe={handleUnsubscribeFromBar}
              stats={watchlistBarStats}
            />

            {watchlistsState.selectedWatchlistId && (
              <WatchlistBrowser
                listTitle={activeWatchlistTitle}
                listOwner={activeWatchlistOwner}
                items={itemsState.items}
                totalItems={itemsState.totalItems}
                hasMore={itemsState.hasMore}
                loading={itemsState.loadingItems}
                loadingMore={itemsState.loadingMore}
                sortBy={itemsState.sortBy}
                sortDir={itemsState.sortDir}
                quickSearch={itemsState.quickSearch}
                listResetKey={itemsState.listResetKey}
                isGuest={isGuest}
                onExportCsv={!isGuest ? handleExportCsv : undefined}
                exporting={exportingCsv}
                onSaveFilteredSlice={!isGuest ? handleSaveFilteredSlice : undefined}
                onQuickSearchChange={itemsState.setQuickSearch}
                onChangeSort={itemsState.changeSort}
                onLoadMore={itemsState.loadMoreItems}
                onToggleSeen={itemsState.toggleSeen}
                onToggleProgress={itemsState.toggleProgress}
                onOpenReview={!isGuest ? setReviewModalItem : undefined}
                onOpenDetails={handleOpenCinemathequeDetails}
                onRemoveItem={
                  !isGuest && selectedOwnedWatchlist ? handleRemoveWatchlistItemWithUndo : undefined
                }
                onBookmarkItem={
                  !isGuest && !selectedOwnedWatchlist ? handleOpenMediaWatchlistPicker : undefined
                }
                watchlistOverrides={!isGuest ? catalogWatchlistOverrides : undefined}
              />
            )}
          </aside>
        </div>

        <GlobalFooter showCommitHash />
      </div>

      <UndoToast stack={undoStack} />
      <PwaUpdateToast
        visible={pwa.updateReady}
        onReload={pwa.applyUpdate}
        onDismiss={pwa.dismissUpdate}
      />

      {libraryModalOpen && (
        <Suspense fallback={null}>
          <LibraryModal
            isGuest={isGuest}
            library={watchlistsState.library}
            watchlists={watchlistsState.watchlists}
            publicWatchlists={watchlistsState.publicWatchlists}
            virtualLists={watchlistsState.virtualLists}
            selectedWatchlistId={watchlistsState.selectedWatchlistId}
            onClose={() => setLibraryModalOpen(false)}
            onSelectWatchlist={(id) => {
              watchlistsState.setSelectedWatchlistId(id);
              roulette.setPicked(null);
              router.pushNav({ watchlistId: id }, { watchlistName: resolveWatchlistName(id) });
            }}
            onSelectPublicHit={(hit) => {
              watchlistsState.selectPublicHit(hit);
              roulette.setPicked(null);
              router.pushNav({ watchlistId: hit.id }, { watchlistName: hit.name });
            }}
            onPinWatchlist={handlePinWatchlistWithUndo}
            onImportWatchlist={watchlistsState.importWatchlist}
            onCreateEmptyWatchlist={watchlistsState.createEmptyWatchlist}
            onUpdateWatchlistCsv={watchlistsState.previewCsvUpdate}
            onChangeVisibility={watchlistsState.changeVisibility}
            onRenameWatchlist={handleRenameWatchlistWithUndo}
            onCloneWatchlist={watchlistsState.cloneWatchlist}
            onDeleteWatchlist={handleDeleteWatchlistWithUndo}
            onSetWatchlistTags={handleSetTagsWithUndo}
            onSubscribeByCode={watchlistsState.subscribeByCode}
            onSubscribePublic={watchlistsState.subscribePublic}
            onUnsubscribe={(id) => watchlistsState.unsubscribe(id, () => roulette.setPicked(null))}
            onOpenImport={!isGuest ? handleOpenLibraryImport : undefined}
            initialTab={libraryInitialTab}
            initialMixerPreset={libraryMixerPreset}
            filter={itemsState.filter}
            quickSearch={itemsState.quickSearch}
            filterMetadata={auth.metadata}
            queryFlavor={auth.userDetails?.queryFlavor ?? 'NETFLIX_AND_CHILL'}
            effectiveWatchRegion={filterSubscriptionRegionLabel}
            subscriptionCount={effectiveSubscriptions.length}
            onFilterChange={itemsState.setFilter}
            onFilterReset={itemsState.resetFilter}
            onOpenWatchSettings={handleOpenAccountModal}
            onApplyWatchlistOperation={!isGuest ? handleApplyWatchlistOperationWithUndo : undefined}
            closeDisabled={Boolean(importModalSource)}
          />
        </Suspense>
      )}

      {catalogModalOpen && (
        <Suspense fallback={null}>
          <CatalogSearchModal
            initialQuery={catalogModalInitialQuery}
            searchRequest={catalogSearchRequest}
            isGuest={isGuest}
            resolvingKey={resolvingSearchKey}
            closeDisabled={Boolean(detailsModalItem) || Boolean(watchlistPickerTarget)}
            watchlists={watchlistsState.watchlists}
            publicWatchlists={watchlistsState.publicWatchlists}
            virtualLists={watchlistsState.virtualLists}
            selectedWatchlistId={watchlistsState.selectedWatchlistId}
            selectedOwnedWatchlist={selectedOwnedWatchlist}
            watchlistOverrides={catalogWatchlistOverrides}
            seenSet={seenSet}
            filter={itemsState.filter}
            metadata={auth.metadata}
            flavor={auth.userDetails?.queryFlavor ?? 'NETFLIX_AND_CHILL'}
            effectiveWatchRegion={filterSubscriptionRegionLabel}
            subscriptionCount={effectiveSubscriptions.length}
            onFilterChange={itemsState.setFilter}
            onFilterReset={itemsState.resetFilter}
            onOpenWatchSettings={handleOpenAccountModal}
            onToggleInActiveWatchlist={handleToggleCatalogItemInWatchlist}
            onOpenWatchlistPicker={handleOpenCatalogWatchlistPicker}
            onToggleSeen={handleToggleCatalogItemSeen}
            onItemsChange={setCatalogModalItems}
            onSelectResult={handleSelectCatalogResultSync}
            onClearCatalogQuery={handleClearCatalogQuery}
            onClose={handleCloseCatalogModal}
          />
        </Suspense>
      )}

      {!isGuest && watchlistPickerTarget && (
        <WatchlistMembershipModal
          key={watchlistPickerTarget.mediaId}
          title={watchlistPickerTarget.title}
          mediaId={watchlistPickerTarget.mediaId}
          ownedWatchlists={ownedWatchlists}
          containingWatchlistIds={
            catalogWatchlistOverrides[watchlistPickerTarget.mediaId] ??
            watchlistPickerTarget.containingWatchlistIds
          }
          onSave={handleSaveWatchlistMembershipWithUndo}
          onCreateEmptyWatchlist={watchlistsState.createEmptyWatchlist}
          onClose={() => setWatchlistPickerTarget(null)}
        />
      )}

      {detailsModalItem && (
        <Suspense fallback={null}>
          <TitleViewerModal
            item={detailsModalItem}
            seen={seenSet.has(detailsModalItem.id)}
            inProgress={inProgressSet.has(detailsModalItem.id)}
            isGuest={isGuest}
            watchRegion={effectiveWatchRegion}
            subscriptions={effectiveSubscriptions}
            onClose={handleCloseDetails}
            hasPrev={detailsHasPrev}
            hasNext={detailsHasNext}
            onPrev={
              detailsWatchlistIndex >= 0
                ? handlePrevWatchlistDetails
                : detailsCatalogIndex >= 0
                  ? handlePrevCatalogDetails
                  : undefined
            }
            onNext={
              detailsWatchlistIndex >= 0
                ? handleNextWatchlistDetails
                : detailsCatalogIndex >= 0
                  ? handleNextCatalogDetails
                  : undefined
            }
            prefetchIds={detailsPrefetchIds}
            onToggleSeen={handleDetailsToggleSeen}
            onToggleProgress={handleDetailsToggleProgress}
            onOpenReview={!isGuest ? setReviewModalItem : undefined}
            onSelectTag={handleSelectTagFromViewer}
            onSearchCatalogField={handleSearchCatalogFieldFromViewer}
            ownedWatchlists={ownedWatchlists}
            selectedOwnedWatchlist={selectedOwnedWatchlist}
            onToggleInActiveWatchlist={handleToggleItemInWatchlistWithUndo}
            onSaveWatchlistMembership={handleSaveWatchlistMembershipWithUndo}
            onCreateEmptyWatchlist={watchlistsState.createEmptyWatchlist}
          />
        </Suspense>
      )}

      {!isGuest && reviewModalItem && (
        <Suspense fallback={null}>
          <ReviewModal
            item={reviewModalItem}
            apiClient={api}
            onClose={() => setReviewModalItem(null)}
            onUpdated={(mediaId, summary) => {
              itemsState.updateItemReviewSummary(mediaId, summary);
              setReviewModalItem((prev) =>
                prev && prev.id === mediaId
                  ? {
                      ...prev,
                      appRating: summary.appRating,
                      appRatingCount: summary.appRatingCount,
                      userRating: summary.userRating,
                      lastWatchedAt: summary.lastWatchedAt,
                    }
                  : prev,
              );
              setDetailsModalItem((prev) =>
                prev && prev.id === mediaId
                  ? {
                      ...prev,
                      appRating: summary.appRating,
                      appRatingCount: summary.appRatingCount,
                      userRating: summary.userRating,
                      lastWatchedAt: summary.lastWatchedAt,
                    }
                  : prev,
              );
              setCatalogModalItems((prev) =>
                prev.map((entry) =>
                  entry.mediaId === mediaId
                    ? {
                        ...entry,
                        appRating: summary.appRating,
                        appRatingCount: summary.appRatingCount,
                        userRating: summary.userRating,
                      }
                    : entry,
                ),
              );
              clearCatalogBrowseCache();
              void auth.refreshMe();
            }}
          />
        </Suspense>
      )}

      <nav
        aria-label="Mobile navigation"
        className="fixed inset-x-0 bottom-0 z-40 grid grid-cols-3 border-t-2 border-[#B5179E]/75 bg-[#090118]/[0.97] pb-[env(safe-area-inset-bottom)] lg:hidden"
      >
        {(
          [
            {
              id: 'profile',
              label: isGuest ? 'Guest' : 'Profile',
              icon: User,
              badge: isGuest ? false : Boolean(auth.lastGeneratedPrompt),
            },
            { id: 'roulette', label: 'Roulette', icon: Film, badge: false },
            { id: 'watchlist', label: 'Watchlist', icon: ListVideo, badge: false },
          ] as const
        ).map(({ id, label, icon: Icon, badge }) => {
          const active = mobileTab === id;
          return (
            <button
              key={id}
              type="button"
              onClick={() => handleSelectMobileTab(id)}
              aria-current={active ? 'page' : undefined}
              className={`relative flex flex-col items-center justify-center gap-1 py-2.5 text-[11px] font-bold transition ${
                active ? 'text-[#39FF14]' : 'text-purple-200/70 hover:text-white'
              }`}
            >
              {active && (
                <span className="absolute top-0 inset-x-4 h-0.5 rounded-full bg-[#39FF14] shadow-[0_0_10px_#39FF14]" />
              )}
              <span className="relative">
                <Icon className="h-5 w-5" aria-hidden="true" />
                {badge && (
                  <span className="absolute -top-1 -right-1.5 h-2 w-2 rounded-full bg-[#FF1E8A] shadow-[0_0_8px_#FF1E8A]" />
                )}
              </span>
              <span>{label}</span>
            </button>
          );
        })}
      </nav>

      <Suspense fallback={null}>
        {accountModalOpen && (isGuest || auth.userDetails) && (
          <AccountModal
            key={auth.userId ?? 'guest'}
            username={auth.userDetails?.name ?? t('profile.guestLabel')}
            queryFlavor={auth.userDetails?.queryFlavor ?? 'NETFLIX_AND_CHILL'}
            isAdmin={auth.userDetails?.role === 'ADMIN'}
            isGuest={isGuest}
            watchRegion={isGuest ? guestWatchRegion : (auth.userDetails?.watchRegion ?? null)}
            subscriptions={effectiveSubscriptions}
            onFlavorUpdated={auth.updateQueryFlavorLocal}
            onWatchPreferencesUpdated={(nextRegion, nextSubs) => {
              if (isGuest) {
                setGuestWatchRegion(nextRegion);
                setGuestSubscriptions(nextSubs);
              } else {
                auth.updateWatchPreferencesLocal(nextRegion, nextSubs);
              }
            }}
            onOpenImport={!isGuest ? handleOpenSettingsImport : undefined}
            closeDisabled={Boolean(importModalSource)}
            onOpenAdmin={navigateToAdmin}
            onClose={() => {
              setAccountModalOpen(false);
            }}
            pwa={pwa}
          />
        )}

        {!isGuest && importModalSource && (
          <ImportModal
            initialTab={importModalSource}
            onImportWatchlist={watchlistsState.importWatchlist}
            onAccountRestored={async () => {
              clearMediaDetailsCache();
              clearCatalogBrowseCache();
              setCatalogWatchlistOverrides({});
              setWatchlistPickerTarget(null);
              await Promise.all([
                auth.refreshMe(),
                watchlistsState.refreshWatchlists(),
                itemsState.loadItems(),
              ]);
            }}
            onClose={() => setImportModalSource(null)}
          />
        )}

        {!isGuest && watchlistsState.pendingUpdate && (
          <UpdateDiffModal
            watchlistName={watchlistsState.pendingUpdate.watchlistName}
            fileName={watchlistsState.pendingUpdate.file.name}
            preview={watchlistsState.pendingUpdate.preview}
            busy={watchlistsState.applyingUpdate}
            onCancel={watchlistsState.cancelCsvUpdate}
            onConfirm={(options) =>
              watchlistsState.confirmCsvUpdate(options, itemsState.loadItems)
            }
          />
        )}
      </Suspense>
    </div>
  );
}

export default App;
