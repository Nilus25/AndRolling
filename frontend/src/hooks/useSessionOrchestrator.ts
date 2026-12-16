import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { MobileTab, useAppRouter } from './useAppRouter';
import { clearCatalogBrowseCache } from './useCatalogSearch';
import { clearCreatorReviewCache } from './useFriends';
import { clearMediaDetailsCache } from './useMediaDetails';
import { clearWatchlistRoomCache } from './useWatchlistRoom';
import { telemetry } from '../telemetry';
import type { MediaItemResponse, UserSubscription } from '../types/api';
import { EMPTY_SUBSCRIPTIONS } from '../utils/constants';
import type { ParsedAppRoute } from '../utils/slug';
import {
  detectBrowserWatchRegion,
  loadGuestSubscriptions,
  loadGuestWatchRegion,
} from '../utils/watchPreferences';

export interface SessionTargets {
  isGuest: boolean;
  onClearModalsAndOverrides: () => void;
  hydrateFilterForUser: (loadedUserId: string) => void;
  refreshWatchlists: () => Promise<void>;
  setSelectedWatchlistId: (id: string | null) => void;
  setMobileTab: (tab: MobileTab) => void;
  replaceNav: ReturnType<typeof useAppRouter>['replaceNav'];
  clearLocalSession: () => void;
  resetWatchlists: () => void;
  resetItemsAndFilters: () => void;
  resetRoulette: () => void;
  closeAccountModal: () => void;
  clearAuthError: () => void;
  refreshPublicOnly: () => Promise<void>;
  setLastGeneratedPrompt: (item: MediaItemResponse | null) => void;
  refreshMe: () => Promise<unknown>;
  logout: () => Promise<void>;
  setError: (error: string | null) => void;
}

function resolveInitialGuestMode(parsedInitialRoute: ParsedAppRoute | null): boolean {
  if (typeof window === 'undefined' || window.location.pathname.startsWith('/admin')) {
    return false;
  }
  return (
    new URLSearchParams(window.location.search).get('guest') === '1' ||
    parsedInitialRoute?.kind === 'title' ||
    parsedInitialRoute?.kind === 'browse'
  );
}

function resolveInitialAuthMode(): 'login' | 'register' {
  if (typeof window === 'undefined' || window.location.pathname.startsWith('/admin')) {
    return 'login';
  }
  return new URLSearchParams(window.location.search).get('mode') === 'register'
    ? 'register'
    : 'login';
}

export function useSessionOrchestrator(parsedInitialRoute: ParsedAppRoute | null) {
  const [guestWatchRegion, setGuestWatchRegion] = useState<string | null>(() =>
    loadGuestWatchRegion(),
  );
  const [guestSubscriptions, setGuestSubscriptions] = useState<UserSubscription[]>(() =>
    loadGuestSubscriptions(loadGuestWatchRegion() ?? detectBrowserWatchRegion()),
  );
  const [guestMode, setGuestMode] = useState<boolean>(() =>
    resolveInitialGuestMode(parsedInitialRoute),
  );
  const [authInitialMode, setAuthInitialMode] = useState<'login' | 'register'>(() =>
    resolveInitialAuthMode(),
  );
  const pendingDeepWatchlistIdRef = useRef<string | null>(null);
  const targetsRef = useRef<SessionTargets | null>(null);

  const registerSessionTargets = useCallback((targets: SessionTargets) => {
    targetsRef.current = targets;
  }, []);

  const clearSessionCaches = useCallback(() => {
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    clearCreatorReviewCache();
    clearWatchlistRoomCache();
    targetsRef.current?.onClearModalsAndOverrides();
  }, []);

  const onSessionLoaded = useCallback(async (loadedUserId: string) => {
    const targets = targetsRef.current;
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    clearCreatorReviewCache();
    clearWatchlistRoomCache();
    targets?.onClearModalsAndOverrides();
    setGuestMode(false);
    if (!targets) return;
    targets.hydrateFilterForUser(loadedUserId);
    await targets.refreshWatchlists();
    if (pendingDeepWatchlistIdRef.current) {
      const deepListId = pendingDeepWatchlistIdRef.current;
      pendingDeepWatchlistIdRef.current = null;
      targets.setSelectedWatchlistId(deepListId);
      targets.setMobileTab('watchlist');
      targets.replaceNav(
        { watchlistId: deepListId, mobileTab: 'watchlist' },
        { preserveCurrentPath: true },
      );
    }
  }, []);

  const onUnauthorized = useCallback(() => {
    const targets = targetsRef.current;
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    clearCreatorReviewCache();
    clearWatchlistRoomCache();
    targets?.onClearModalsAndOverrides();
    setGuestMode(false);
    if (!targets) return;
    targets.clearLocalSession();
    targets.resetWatchlists();
    targets.resetItemsAndFilters();
    targets.resetRoulette();
    targets.closeAccountModal();
  }, []);

  const onAfterSpinComplete = useCallback(() => {
    const targets = targetsRef.current;
    if (!targets || targets.isGuest) return;
    targets.setLastGeneratedPrompt(null);
    void targets.refreshMe();
  }, []);

  const handleEnterAsGuest = useCallback(() => {
    const targets = targetsRef.current;
    targets?.setError(null);
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    clearCreatorReviewCache();
    clearWatchlistRoomCache();
    targets?.onClearModalsAndOverrides();
    targets?.clearAuthError();
    targets?.resetWatchlists();
    targets?.resetItemsAndFilters();
    targets?.resetRoulette();
    targets?.setMobileTab('roulette');
    setGuestMode(true);
    telemetry.trackEvent('guest_pass_activated');
    if (targets) {
      void targets.refreshPublicOnly();
    }
  }, []);

  const handleExitGuestToAuth = useCallback((mode: 'login' | 'register') => {
    const targets = targetsRef.current;
    targets?.setError(null);
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    clearCreatorReviewCache();
    clearWatchlistRoomCache();
    targets?.onClearModalsAndOverrides();
    targets?.clearAuthError();
    targets?.resetWatchlists();
    targets?.resetItemsAndFilters();
    targets?.resetRoulette();
    setAuthInitialMode(mode);
    setGuestMode(false);
  }, []);

  const handleLogout = useCallback(async () => {
    const targets = targetsRef.current;
    if (!targets) return;
    await targets.logout();
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    clearCreatorReviewCache();
    clearWatchlistRoomCache();
    targets.onClearModalsAndOverrides();
    setGuestMode(false);
    targets.resetWatchlists();
    targets.resetItemsAndFilters();
    targets.resetRoulette();
    targets.closeAccountModal();
  }, []);

  return useMemo(
    () => ({
      guestWatchRegion,
      setGuestWatchRegion,
      guestSubscriptions: guestSubscriptions ?? EMPTY_SUBSCRIPTIONS,
      setGuestSubscriptions,
      guestMode,
      setGuestMode,
      authInitialMode,
      pendingDeepWatchlistIdRef,
      registerSessionTargets,
      clearSessionCaches,
      onSessionLoaded,
      onUnauthorized,
      onAfterSpinComplete,
      handleEnterAsGuest,
      handleExitGuestToAuth,
      handleLogout,
    }),
    [
      authInitialMode,
      clearSessionCaches,
      guestMode,
      guestSubscriptions,
      guestWatchRegion,
      handleEnterAsGuest,
      handleExitGuestToAuth,
      handleLogout,
      onAfterSpinComplete,
      onSessionLoaded,
      onUnauthorized,
      registerSessionTargets,
    ],
  );
}

export function useBindSessionTargets(
  registerSessionTargets: (targets: SessionTargets) => void,
  targets: SessionTargets,
) {
  useEffect(() => {
    registerSessionTargets(targets);
  }, [registerSessionTargets, targets]);
}
