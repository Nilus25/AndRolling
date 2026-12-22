import { Suspense, lazy, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api } from './api/client';
import { AppModals } from './components/AppModals';
import { AuthPanel } from './components/AuthPanel';
import { CatalogSearchBar } from './components/CatalogSearchBar';
import { FilterPanel } from './components/FilterPanel';
import { GlobalFooter } from './components/GlobalFooter';
import { GuestInfoPanel } from './components/GuestInfoPanel';
import { ImportReportBanner } from './components/ImportReportBanner';
import { MobileBottomNav } from './components/MobileBottomNav';
import { PickCard } from './components/PickCard';
import { ProfileBar } from './components/ProfileBar';
import { UndoToast } from './components/UndoToast';
import { WatchlistBar } from './components/WatchlistBar';
import { WatchlistBrowser } from './components/WatchlistBrowser';
import type { AutocompleteWatchlistOption } from './utils/query';
import { BrandHeader } from './components/ui/BrandHeader';
import { ErrorBanner } from './components/ui/ErrorBanner';
import { PwaUpdateToast } from './components/ui/PwaUpdateToast';
import { useAppNavigationShell, useAppNavigationSync } from './hooks/useAppNavigation';
import { useAuth } from './hooks/useAuth';
import { clearCatalogBrowseCache } from './hooks/useCatalogSearch';
import { useDetailsNavigation } from './hooks/useDetailsNavigation';
import { clearCreatorReviewCache, useFriends } from './hooks/useFriends';
import { clearMediaDetailsCache } from './hooks/useMediaDetails';
import { clearPublicTagTreeCache } from './hooks/usePublicWatchlistSearch';
import { useModalStack, type MediaReviewSummaryUpdate } from './hooks/useModalStack';
import { usePwa } from './hooks/usePwa';
import { useRoulette } from './hooks/useRoulette';
import {
  useBindSessionTargets,
  useSessionOrchestrator,
  type SessionTargets,
} from './hooks/useSessionOrchestrator';
import { useSwipeTabs } from './hooks/useSwipeTabs';
import { useUndoShortcuts } from './hooks/useUndoShortcuts';
import { useUndoStack } from './hooks/useUndoStack';
import { useWatchlistItems } from './hooks/useWatchlistItems';
import { useWatchlistMembershipActions } from './hooks/useWatchlistMembershipActions';
import { useWatchlists } from './hooks/useWatchlists';
import { useI18n } from './i18n';
import { telemetry } from './telemetry';
import { initWebVitals } from './telemetry/webVitals';
import type {
  MediaItemResponse,
  UserSubscription,
} from './types/api';
import { EMPTY_SUBSCRIPTIONS } from './utils/constants';
import { triggerBlobDownload } from './utils/download';
import { ApiError, getErrorMessage, isAbortError } from './utils/errors';
import { detectBrowserWatchRegion } from './utils/watchPreferences';

const AdminPage = lazy(() =>
  import('./components/AdminPage').then((m) => ({ default: m.AdminPage })),
);

const EMPTY_MEDIA_ITEMS: MediaItemResponse[] = [];

export function App() {
  const { t } = useI18n();
  const [error, setError] = useState<string | null>(null);
  const [exportingCsv, setExportingCsv] = useState(false);
  const pwa = usePwa();

  const nav = useAppNavigationShell();
  const modals = useModalStack(nav.parsedInitialRoute, false);
  const session = useSessionOrchestrator(nav.parsedInitialRoute);

  useEffect(() => {
    initWebVitals(telemetry);
  }, []);

  const auth = useAuth({
    onError: setError,
    onSessionLoaded: session.onSessionLoaded,
  });

  const isGuest = !auth.userDetails && session.guestMode;

  const watchlistsState = useWatchlists({
    userId: auth.userId,
    isGuest,
    onError: setError,
    onUnauthorized: session.onUnauthorized,
  });

  const friendsState = useFriends({
    userId: auth.userId,
    isGuest,
    onUnauthorized: session.onUnauthorized,
    onFriendshipChanged: watchlistsState.refreshWatchlists,
  });

  const undoStack = useUndoStack({ enabled: !isGuest && auth.userId !== null });
  useUndoShortcuts(undoStack);
  const { clear: clearUndoStack, push: pushUndo } = undoStack;

  useEffect(() => {
    clearUndoStack();
    clearPublicTagTreeCache();
  }, [auth.userId, isGuest, clearUndoStack]);

  const buildSeenLabel = useCallback(
    (targetSeen: boolean, title: string | null): string =>
      title
        ? t(targetSeen ? 'undo.markedSeen' : 'undo.markedUnseen', { title })
        : t(targetSeen ? 'undo.markedSeenGeneric' : 'undo.markedUnseenGeneric'),
    [t],
  );

  const buildProgressLabel = useCallback(
    (targetStarted: boolean, title: string | null): string =>
      title
        ? t(targetStarted ? 'undo.startedProgress' : 'undo.clearedProgress', { title })
        : t(targetStarted ? 'undo.startedProgressGeneric' : 'undo.clearedProgressGeneric'),
    [t],
  );

  const { setReviewModalItem } = modals;
  const buildReviewAction = useCallback(
    (item: MediaItemResponse) => ({
      label: t('review.promptAction'),
      onClick: () => setReviewModalItem(item),
    }),
    [setReviewModalItem, t],
  );

  const effectiveWatchRegion = isGuest
    ? (session.guestWatchRegion ?? detectBrowserWatchRegion())
    : (auth.userDetails?.watchRegion ?? detectBrowserWatchRegion());
  const effectiveSubscriptions = isGuest
    ? session.guestSubscriptions
    : (auth.userDetails?.subscriptions ?? EMPTY_SUBSCRIPTIONS);

  const filterSubscriptionRegionLabel = useMemo(() => {
    if (effectiveSubscriptions.length === 0) return effectiveWatchRegion;
    return Array.from(new Set(effectiveSubscriptions.map((s) => s.regionCode))).join(', ');
  }, [effectiveSubscriptions, effectiveWatchRegion]);

  const itemsState = useWatchlistItems({
    userId: auth.userId,
    isGuest,
    watchRegion: effectiveWatchRegion,
    subscriptions: effectiveSubscriptions,
    selectedWatchlistId: watchlistsState.selectedWatchlistId,
    metadata: auth.metadata,
    onError: setError,
    onUnauthorized: session.onUnauthorized,
    onMeUpdated: auth.refreshMe,
    registerUndo: pushUndo,
    buildSeenLabel,
    buildProgressLabel,
    buildReviewAction,
  });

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
    onUnauthorized: session.onUnauthorized,
    onAfterSpinComplete: session.onAfterSpinComplete,
  });

  const membership = useWatchlistMembershipActions({
    isGuest,
    effectiveWatchRegion,
    inProgressItems: auth.userDetails?.inProgressItems,
    watchlistsState,
    itemsState,
    pushUndo,
    router: nav.router,
    onResetPicked: () => roulette.setPicked(null),
    onUnauthorized: session.onUnauthorized,
    setError,
    setWatchlistPickerTarget: modals.setWatchlistPickerTarget,
    markCatalogItemResolved: modals.markCatalogItemResolved,
  });

  const availableWatchlists = useMemo<AutocompleteWatchlistOption[]>(() => {
    const merged = isGuest
      ? watchlistsState.publicWatchlists
      : [...watchlistsState.watchlists, ...watchlistsState.publicWatchlists];
    const seenIds = new Set<string>();
    const options: AutocompleteWatchlistOption[] = [];
    for (const wl of merged) {
      if (seenIds.has(wl.id)) continue;
      seenIds.add(wl.id);
      options.push({ id: wl.id, name: wl.name, ownerName: wl.ownerName });
    }
    return options;
  }, [isGuest, watchlistsState.publicWatchlists, watchlistsState.watchlists]);

  const onClearModalsAndOverrides = useCallback(() => {
    membership.resetCatalogWatchlistOverrides();
    modals.clearSessionModals();
  }, [membership, modals]);

  const sessionTargets = useMemo<SessionTargets>(
    () => ({
      isGuest,
      onClearModalsAndOverrides,
      hydrateFilterForUser: itemsState.hydrateFilterForUser,
      refreshWatchlists: watchlistsState.refreshWatchlists,
      setSelectedWatchlistId: watchlistsState.setSelectedWatchlistId,
      setMobileTab: nav.setMobileTab,
      replaceNav: nav.router.replaceNav,
      clearLocalSession: auth.clearLocalSession,
      resetWatchlists: watchlistsState.resetWatchlists,
      resetItemsAndFilters: itemsState.resetItemsAndFilters,
      resetRoulette: roulette.resetRoulette,
      closeAccountModal: modals.closeAccountModal,
      clearAuthError: auth.clearAuthError,
      refreshPublicOnly: watchlistsState.refreshPublicOnly,
      setLastGeneratedPrompt: auth.setLastGeneratedPrompt,
      refreshMe: auth.refreshMe,
      logout: auth.logout,
      setError,
    }),
    [
      auth.clearAuthError,
      auth.clearLocalSession,
      auth.logout,
      auth.refreshMe,
      auth.setLastGeneratedPrompt,
      isGuest,
      itemsState.hydrateFilterForUser,
      itemsState.resetItemsAndFilters,
      modals.closeAccountModal,
      nav.router.replaceNav,
      nav.setMobileTab,
      onClearModalsAndOverrides,
      roulette.resetRoulette,
      watchlistsState.refreshPublicOnly,
      watchlistsState.refreshWatchlists,
      watchlistsState.resetWatchlists,
      watchlistsState.setSelectedWatchlistId,
    ],
  );
  useBindSessionTargets(session.registerSessionTargets, sessionTargets);

  const resolveWatchlistName = useAppNavigationSync({
    isAdminRoute: nav.isAdminRoute,
    router: nav.router,
    popNavHandlerRef: nav.popNavHandlerRef,
    authChecked: auth.authChecked,
    userDetails: auth.userDetails,
    effectiveWatchRegion,
    watchlists: watchlistsState.watchlists,
    publicWatchlists: watchlistsState.publicWatchlists,
    virtualLists: watchlistsState.virtualLists,
    selectedWatchlistId: watchlistsState.selectedWatchlistId,
    setSelectedWatchlistId: watchlistsState.setSelectedWatchlistId,
    refreshPublicOnly: watchlistsState.refreshPublicOnly,
    items: itemsState.items,
    picked: roulette.picked,
    setPicked: roulette.setPicked,
    detailsModalItem: modals.detailsModalItem,
    catalogModalOpen: modals.catalogModalOpen,
    setCatalogModalOpen: modals.setCatalogModalOpen,
    setCatalogSearchRequest: modals.setCatalogSearchRequest,
    setDetailsModal: modals.setDetailsModal,
    setMobileTab: nav.setMobileTab,
    setGuestMode: session.setGuestMode,
    pendingDeepWatchlistIdRef: session.pendingDeepWatchlistIdRef,
    setError,
    catalogModalItems: modals.catalogModalItems,
  });

  const seenItemsList = auth.userDetails?.seenItems;
  const inProgressItemsList = auth.userDetails?.inProgressItems;
  const seenSet = useMemo(() => new Set(seenItemsList?.map((item) => item.id) ?? []), [seenItemsList]);
  const inProgressSet = useMemo(
    () => new Set(inProgressItemsList?.map((item) => item.id) ?? []),
    [inProgressItemsList],
  );
  const recentSeen = useMemo(() => seenItemsList?.slice(0, 5) ?? EMPTY_MEDIA_ITEMS, [seenItemsList]);

  const detailsNav = useDetailsNavigation({
    isGuest,
    effectiveWatchRegion,
    selectedWatchlistId: watchlistsState.selectedWatchlistId,
    resolveWatchlistName,
    inProgressSet,
    itemsState,
    router: nav.router,
    detailsModalItem: modals.detailsModalItem,
    detailsModalSource: modals.detailsModalSource,
    catalogModalItems: modals.catalogModalItems,
    setDetailsModal: modals.setDetailsModal,
    setCatalogModalOpen: modals.setCatalogModalOpen,
    setCatalogSearchRequest: modals.setCatalogSearchRequest,
    setResolvingSearchKey: membership.setResolvingSearchKey,
    setError,
  });

  const lastTrackedWatchlistRef = useRef<string | null>(null);
  useEffect(() => {
    const selectedId = watchlistsState.selectedWatchlistId;
    if (!selectedId || lastTrackedWatchlistRef.current === selectedId) return;
    const selected =
      watchlistsState.watchlists.find((w) => w.id === selectedId) ??
      watchlistsState.publicWatchlists.find((w) => w.id === selectedId);
    if (!selected) return;
    lastTrackedWatchlistRef.current = selected.id;
    telemetry.trackEvent('watchlist_loaded', {
      mode: isGuest ? 'guest' : 'auth',
      official: String(selected.official),
    });
  }, [
    isGuest,
    watchlistsState.publicWatchlists,
    watchlistsState.selectedWatchlistId,
    watchlistsState.watchlists,
  ]);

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

  const anyModalOpen = modals.anyModalOpen || Boolean(watchlistsState.pendingUpdate);
  const { swipeHandlers } = useSwipeTabs({
    onSwipeLeft: nav.handleSwipeLeft,
    onSwipeRight: nav.handleSwipeRight,
    disabled: roulette.reelSpinning || anyModalOpen,
  });

  const profileStats = useMemo(
    () => ({
      totalSeen: seenItemsList?.length ?? 0,
      seenInWatchlist: Math.max(0, itemsState.totalItems - itemsState.unseenCount),
      watchlistTotal: itemsState.totalItems,
      topGenre: itemsState.topGenre,
    }),
    [itemsState.topGenre, itemsState.totalItems, itemsState.unseenCount, seenItemsList?.length],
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

  const fallbackCandidates = useMemo(() => itemsState.items.map((row) => row.item), [itemsState.items]);
  const pickCardCandidates =
    roulette.reelCandidates.length > 0 ? roulette.reelCandidates : fallbackCandidates;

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
    if (isGuest || !watchlistsState.selectedWatchlistId) return;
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
        session.onUnauthorized();
        return;
      }
      setError(getErrorMessage(err));
    } finally {
      setExportingCsv(false);
    }
  }, [
    isGuest,
    itemsState.filter,
    itemsState.quickSearch,
    itemsState.sortBy,
    itemsState.sortDir,
    session,
    watchlistsState.selectedWatchlistId,
  ]);

  const handleDismissError = useCallback(() => setError(null), []);
  const handleOpenLibraryImport = useCallback(() => modals.openImportModal('letterboxd'), [modals]);
  const handleOpenSettingsImport = useCallback(() => modals.openImportModal('androlling'), [modals]);
  const handleSaveFilteredSlice = useCallback(() => {
    if (isGuest || !watchlistsState.selectedWatchlistId) return;
    modals.openLibraryMixerPreset({
      mode: 'FILTER_SLICE',
      sourceAId: watchlistsState.selectedWatchlistId,
      autoPreview: true,
    });
  }, [isGuest, modals, watchlistsState.selectedWatchlistId]);

  const handleDismissPrompt = useCallback(() => auth.setLastGeneratedPrompt(null), [auth]);
  const handleOpenCatalogModal = useCallback(
    (initialQ: string) => {
      modals.setCatalogModalOpen(true, initialQ);
      nav.router.pushNav({ browseOpen: true, browseQuery: initialQ, titleId: null });
    },
    [modals, nav.router],
  );
  const handleClearCatalogQuery = useCallback(() => {
    modals.clearCatalogQuery();
    nav.router.replaceNav({ browseQuery: '' });
  }, [modals, nav.router]);
  const handleCloseCatalogModal = useCallback(() => {
    modals.setCatalogModalOpen(false);
    const activeId = watchlistsState.selectedWatchlistId;
    nav.router.navigateBackOrFallback(
      { browseOpen: false, browseQuery: '', titleId: null },
      { watchlistName: resolveWatchlistName(activeId) },
    );
  }, [modals, nav.router, resolveWatchlistName, watchlistsState.selectedWatchlistId]);
  const handleSelectWatchlistFromBar = useCallback(
    (id: string | null) => {
      watchlistsState.setSelectedWatchlistId(id);
      roulette.setPicked(null);
      nav.router.pushNav({ watchlistId: id }, { watchlistName: resolveWatchlistName(id) });
    },
    [nav.router, resolveWatchlistName, roulette, watchlistsState],
  );
  const handleUnsubscribeFromBar = useCallback(
    (id: string) => watchlistsState.unsubscribe(id, () => roulette.setPicked(null)),
    [roulette, watchlistsState],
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

  const handleReviewUpdated = useCallback(
    (mediaId: string, summary: MediaReviewSummaryUpdate) => {
      itemsState.updateItemReviewSummary(mediaId, summary);
      modals.patchReviewSummary(mediaId, summary);
      clearCatalogBrowseCache();
      void auth.refreshMe();
    },
    [auth, itemsState, modals],
  );

  const handleWatchPreferencesUpdated = useCallback(
    (nextRegion: string | null, nextSubs: UserSubscription[]) => {
      if (isGuest) {
        session.setGuestWatchRegion(nextRegion);
        session.setGuestSubscriptions(nextSubs);
      } else {
        auth.updateWatchPreferencesLocal(nextRegion, nextSubs);
      }
    },
    [auth, isGuest, session],
  );

  const handleAccountRestored = useCallback(async () => {
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    clearCreatorReviewCache();
    clearPublicTagTreeCache();
    membership.resetCatalogWatchlistOverrides();
    modals.setWatchlistPickerTarget(null);
    await Promise.all([
      auth.refreshMe(),
      watchlistsState.refreshWatchlists(),
      friendsState.refresh(),
      itemsState.loadItems(),
    ]);
  }, [auth, friendsState, itemsState, membership, modals, watchlistsState]);

  if (!auth.authChecked) {
    return (
      <div className="min-h-screen flex items-center justify-center text-sm font-bold text-[#FF8DC7]">
        Loading And... Rolling!...
      </div>
    );
  }

  if (nav.isAdminRoute) {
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
          onBackToApp={nav.navigateToHome}
          initialTab={nav.adminPath.startsWith('/admin/telemetry') ? 'telemetry' : 'operations'}
          onTabChange={(tab) =>
            nav.navigateToAdmin(tab === 'telemetry' ? '/admin/telemetry' : '/admin')
          }
        />
      </Suspense>
    );
  }

  if (!auth.userDetails && !session.guestMode) {
    return (
      <AuthPanel
        key={session.authInitialMode}
        initialMode={session.authInitialMode}
        onLogin={auth.login}
        onRegister={auth.register}
        onClearError={auth.clearAuthError}
        onEnterAsGuest={session.handleEnterAsGuest}
        error={auth.authError}
      />
    );
  }

  return (
    <div className="min-h-dvh touch-pan-y lg:touch-auto" {...swipeHandlers}>
      <div className="mx-auto max-w-[1680px] px-4 sm:px-6 lg:px-8 pt-[calc(env(safe-area-inset-top)+1rem)] sm:pt-6 pb-[calc(env(safe-area-inset-bottom)+5.5rem)] lg:pb-6 space-y-4">
        {error && <ErrorBanner message={error} onDismiss={handleDismissError} />}
        {watchlistsState.lastImportReport && (
          <ImportReportBanner
            report={watchlistsState.lastImportReport}
            onDismiss={watchlistsState.dismissImportReport}
          />
        )}

        <CatalogSearchBar
          isGuest={isGuest}
          resolvingKey={membership.resolvingSearchKey}
          selectedOwnedWatchlist={membership.selectedOwnedWatchlist}
          watchlistOverrides={membership.catalogWatchlistOverrides}
          seenSet={seenSet}
          onToggleInActiveWatchlist={membership.handleToggleCatalogItemInWatchlist}
          onOpenWatchlistPicker={membership.handleOpenCatalogWatchlistPicker}
          onToggleSeen={membership.handleToggleCatalogItemSeen}
          onSelectResult={detailsNav.handleSelectCatalogResultSync}
          onOpenModal={handleOpenCatalogModal}
          clearQueryNonce={modals.catalogClearQueryNonce}
        />

        <div className="grid grid-cols-1 lg:grid-cols-[270px_1fr_310px] gap-6 items-start">
          <aside className={`${nav.mobileTab === 'profile' ? 'block' : 'hidden'} lg:block order-2 lg:order-1`}>
            {isGuest || !auth.userDetails ? (
              <GuestInfoPanel
                onOpenAuth={session.handleExitGuestToAuth}
                onOpenWatchSettings={modals.openAccountModal}
                watchRegion={effectiveWatchRegion}
                pwa={pwa}
              />
            ) : (
              <ProfileBar
                username={auth.userDetails.name}
                onOpenAccount={modals.openAccountModal}
                onLogout={session.handleLogout}
                lastGeneratedPrompt={auth.lastGeneratedPrompt}
                recentSeen={recentSeen}
                onMarkLastSeen={handleMarkLastSeen}
                onDismissPrompt={handleDismissPrompt}
                onOpenDetails={detailsNav.handleOpenProfileDetails}
                stats={profileStats}
                pwa={pwa}
              />
            )}
          </aside>

          <main className={`${nav.mobileTab === 'roulette' ? 'block' : 'hidden'} lg:block order-1 lg:order-2 min-w-0`}>
            <section className="neo-panel-purple relative overflow-hidden">
              <BrandHeader compact clapper />

              <FilterPanel
                metadata={auth.metadata}
                filter={itemsState.filter}
                flavor={auth.userDetails?.queryFlavor ?? 'NETFLIX_AND_CHILL'}
                isGuest={isGuest}
                effectiveWatchRegion={filterSubscriptionRegionLabel}
                subscriptionCount={effectiveSubscriptions.length}
                availableWatchlists={availableWatchlists}
                candidateCount={itemsState.totalItems}
                onOpenWatchSettings={modals.openAccountModal}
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
                  onOpenReview={!isGuest ? modals.setReviewModalItem : undefined}
                  onOpenDetails={detailsNav.handleOpenPickDetails}
                  onSaveToWatchlists={!isGuest ? membership.handleOpenMediaWatchlistPicker : undefined}
                  watchlistOverrides={!isGuest ? membership.catalogWatchlistOverrides : undefined}
                />
              </div>
            </section>
          </main>

          <aside className={`${nav.mobileTab === 'watchlist' ? 'block' : 'hidden'} lg:block order-3 space-y-4`}>
            <WatchlistBar
              watchlists={watchlistsState.watchlists}
              publicWatchlists={watchlistsState.publicWatchlists}
              virtualLists={watchlistsState.virtualLists}
              selectedWatchlistId={watchlistsState.selectedWatchlistId}
              isGuest={isGuest}
              onSelectWatchlist={handleSelectWatchlistFromBar}
              onOpenLibrary={modals.openLibraryTree}
              incomingFriendRequestsCount={!isGuest ? friendsState.incomingRequests.length : 0}
              onSubscribePublic={watchlistsState.subscribePublic}
              onUnsubscribe={handleUnsubscribeFromBar}
              stats={watchlistBarStats}
            />

            {watchlistsState.selectedWatchlistId && (
              <WatchlistBrowser
                listTitle={activeWatchlistTitle}
                listOwner={activeWatchlistOwner}
                isCollaboratorEditor={Boolean(
                  !isGuest && activeWatchlist && !activeWatchlist.owned && activeWatchlist.canEdit,
                )}
                liveLinked={Boolean(activeWatchlist?.liveLinked)}
                liveOperator={activeWatchlist?.liveOperator ?? null}
                unavailableSourceCount={Math.max(
                  itemsState.unavailableSourceCount,
                  activeWatchlist?.unavailableSourceCount ?? 0,
                )}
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
                onOpenRoom={activeWatchlist ? modals.openRoomModal : undefined}
                pendingRoomSuggestionsCount={activeWatchlist?.pendingSuggestionCount ?? 0}
                isPublicWatchlist={activeWatchlist?.visibility === 'PUBLIC'}
                likeCount={activeWatchlist?.likeCount ?? 0}
                likedByMe={Boolean(activeWatchlist?.likedByMe)}
                onToggleLike={
                  !isGuest && activeWatchlist?.visibility === 'PUBLIC'
                    ? () => {
                        void watchlistsState.toggleWatchlistLike(activeWatchlist.id);
                      }
                    : undefined
                }
                onQuickSearchChange={itemsState.setQuickSearch}
                onChangeSort={itemsState.changeSort}
                onLoadMore={itemsState.loadMoreItems}
                onToggleSeen={itemsState.toggleSeen}
                onToggleProgress={itemsState.toggleProgress}
                onOpenReview={!isGuest ? modals.setReviewModalItem : undefined}
                onOpenDetails={detailsNav.handleOpenCinemathequeDetails}
                onRemoveItem={
                  !isGuest && membership.selectedOwnedWatchlist
                    ? membership.handleRemoveWatchlistItemWithUndo
                    : undefined
                }
                onBookmarkItem={
                  !isGuest && !membership.selectedOwnedWatchlist
                    ? membership.handleOpenMediaWatchlistPicker
                    : undefined
                }
                watchlistOverrides={!isGuest ? membership.catalogWatchlistOverrides : undefined}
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

      <AppModals
        isGuest={isGuest}
        userId={auth.userId}
        username={auth.userDetails?.name}
        queryFlavor={auth.userDetails?.queryFlavor ?? 'NETFLIX_AND_CHILL'}
        isAdmin={auth.userDetails?.role === 'ADMIN'}
        accountWatchRegion={isGuest ? session.guestWatchRegion : (auth.userDetails?.watchRegion ?? null)}
        effectiveWatchRegion={effectiveWatchRegion}
        effectiveSubscriptions={effectiveSubscriptions}
        filterSubscriptionRegionLabel={filterSubscriptionRegionLabel}
        filterMetadata={auth.metadata}
        availableWatchlists={availableWatchlists}
        seenSet={seenSet}
        inProgressSet={inProgressSet}
        modals={modals}
        watchlistsState={watchlistsState}
        friendsState={friendsState}
        activeWatchlist={activeWatchlist}
        itemsState={itemsState}
        roulette={roulette}
        membership={membership}
        detailsNav={detailsNav}
        router={nav.router}
        pwa={pwa}
        resolveWatchlistName={resolveWatchlistName}
        onFlavorUpdated={auth.updateQueryFlavorLocal}
        onWatchPreferencesUpdated={handleWatchPreferencesUpdated}
        onOpenLibraryImport={handleOpenLibraryImport}
        onOpenSettingsImport={handleOpenSettingsImport}
        onClearCatalogQuery={handleClearCatalogQuery}
        onCloseCatalogModal={handleCloseCatalogModal}
        onReviewUpdated={handleReviewUpdated}
        onNavigateToAdmin={nav.navigateToAdmin}
        onAccountRestored={handleAccountRestored}
        onSelectCatalogResult={detailsNav.handleSelectCatalogResultSync}
        onUnauthorized={session.onUnauthorized}
        onRegisterUndo={pushUndo}
      />

      <MobileBottomNav
        mobileTab={nav.mobileTab}
        isGuest={isGuest}
        hasLastGeneratedPrompt={Boolean(auth.lastGeneratedPrompt)}
        onSelectTab={nav.handleSelectMobileTab}
      />
    </div>
  );
}

export default App;
