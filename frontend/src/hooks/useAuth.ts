import { useCallback, useEffect, useMemo, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import { telemetry } from '../telemetry';
import type { FilterMetadata, MediaItemResponse, QueryFlavor, UserDetailsResponse, UserSubscription } from '../types/api';
import { ApiError, getErrorMessage, isAbortError } from '../utils/errors';

interface UseAuthOptions {
  onError: (msg: string | null) => void;
  onSessionLoaded?: (userId: string) => Promise<void> | void;
  apiClient?: ApiClient;
}

export function useAuth({ onError, onSessionLoaded, apiClient = api }: UseAuthOptions) {
  const [authChecked, setAuthChecked] = useState(false);
  const [userDetails, setUserDetails] = useState<UserDetailsResponse | null>(null);
  const [metadata, setMetadata] = useState<FilterMetadata | null>(null);
  const [authError, setAuthError] = useState<string | null>(null);
  const [lastGeneratedPrompt, setLastGeneratedPrompt] = useState<MediaItemResponse | null>(null);

  const hydrateSession = useCallback(
    async (me: UserDetailsResponse) => {
      setUserDetails(me);
      setLastGeneratedPrompt(me.unseenLastGeneratedPrompt);
      if (onSessionLoaded) {
        await onSessionLoaded(me.id);
      }
    },
    [onSessionLoaded],
  );

  useEffect(() => {
    const controller = new AbortController();
    Promise.all([
      apiClient.getFilterMetadata(controller.signal),
      apiClient.me(controller.signal).catch((err: unknown) => {
        if (err instanceof ApiError && err.status === 401) {
          return null;
        }
        if (isAbortError(err)) {
          throw err;
        }
        return null;
      }),
    ])
      .then(async ([meta, me]) => {
        if (controller.signal.aborted) return;
        setMetadata(meta);
        if (me) {
          await hydrateSession(me);
        }
      })
      .catch((err: unknown) => {
        if (!isAbortError(err)) {
          onError(getErrorMessage(err));
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setAuthChecked(true);
        }
      });

    return () => controller.abort();
  }, [apiClient, hydrateSession, onError]);

  const refreshMe = useCallback(async () => {
    const me = await apiClient.me();
    setUserDetails(me);
    setLastGeneratedPrompt(me.unseenLastGeneratedPrompt);
  }, [apiClient]);

  const authenticate = useCallback(
    async (mode: 'login' | 'register', username: string, password: string) => {
      setAuthError(null);
      try {
        const me =
          mode === 'login'
            ? await apiClient.login(username, password)
            : await apiClient.register(username, password);
        telemetry.trackEvent(mode === 'login' ? 'auth_login_completed' : 'auth_signup_completed');
        await hydrateSession(me);
      } catch (err: unknown) {
        setAuthError(getErrorMessage(err));
      }
    },
    [apiClient, hydrateSession],
  );

  const login = useCallback(
    (username: string, password: string) => authenticate('login', username, password),
    [authenticate],
  );

  const register = useCallback(
    (username: string, password: string) => authenticate('register', username, password),
    [authenticate],
  );

  const clearLocalSession = useCallback(() => {
    setUserDetails(null);
    setLastGeneratedPrompt(null);
    setAuthError(null);
  }, []);

  const logout = useCallback(async () => {
    await apiClient.logout();
    clearLocalSession();
  }, [apiClient, clearLocalSession]);

  const updateQueryFlavorLocal = useCallback((nextFlavor: QueryFlavor) => {
    setUserDetails((prev) => (prev ? { ...prev, queryFlavor: nextFlavor } : prev));
  }, []);

  const updateWatchPreferencesLocal = useCallback(
    (watchRegion: string | null, subscriptions: UserSubscription[]) => {
      setUserDetails((prev) =>
        prev ? { ...prev, watchRegion, subscriptions } : prev,
      );
    },
    [],
  );

  const clearAuthError = useCallback(() => {
    setAuthError(null);
  }, []);

  const userId = userDetails?.id ?? null;

  return useMemo(
    () => ({
      authChecked,
      userDetails,
      userId,
      metadata,
      authError,
      lastGeneratedPrompt,
      setLastGeneratedPrompt,
      refreshMe,
      login,
      register,
      logout,
      clearLocalSession,
      updateQueryFlavorLocal,
      updateWatchPreferencesLocal,
      clearAuthError,
    }),
    [
      authChecked,
      userDetails,
      userId,
      metadata,
      authError,
      lastGeneratedPrompt,
      refreshMe,
      login,
      register,
      logout,
      clearLocalSession,
      updateQueryFlavorLocal,
      updateWatchPreferencesLocal,
      clearAuthError,
    ],
  );
}
