import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type {
  FriendSummaryResponse,
  PendingFriendRequestResponse,
  SendFriendRequestResponse,
  WatchlistCreatorReviewResponse,
} from '../types/api';
import { ApiError, getErrorMessage, isAbortError } from '../utils/errors';

const EMPTY_FRIENDS: FriendSummaryResponse[] = [];
const EMPTY_REQUESTS: PendingFriendRequestResponse[] = [];

const CREATOR_REVIEW_CACHE_MAX = 60;
const CREATOR_REVIEW_TTL_MS = 5 * 60 * 1000;

interface CachedCreatorReview {
  data: WatchlistCreatorReviewResponse | null;
  expiresAt: number;
}

const creatorReviewCache = new Map<string, CachedCreatorReview>();

export function clearCreatorReviewCache(): void {
  creatorReviewCache.clear();
}

function getCachedCreatorReview(key: string): CachedCreatorReview | undefined {
  const entry = creatorReviewCache.get(key);
  if (!entry) return undefined;
  if (Date.now() > entry.expiresAt) {
    creatorReviewCache.delete(key);
    return undefined;
  }
  creatorReviewCache.delete(key);
  creatorReviewCache.set(key, entry);
  return entry;
}

function setCachedCreatorReview(key: string, data: WatchlistCreatorReviewResponse | null): void {
  creatorReviewCache.delete(key);
  if (creatorReviewCache.size >= CREATOR_REVIEW_CACHE_MAX) {
    const oldestKey = creatorReviewCache.keys().next().value;
    if (oldestKey !== undefined) {
      creatorReviewCache.delete(oldestKey);
    }
  }
  creatorReviewCache.set(key, {
    data,
    expiresAt: Date.now() + CREATOR_REVIEW_TTL_MS,
  });
}

interface FriendsStateSnapshot {
  sessionKey: string | null;
  friendCode: string | null;
  friends: FriendSummaryResponse[];
  incomingRequests: PendingFriendRequestResponse[];
  outgoingRequests: PendingFriendRequestResponse[];
  loaded: boolean;
  error: string | null;
}

const EMPTY_SNAPSHOT: FriendsStateSnapshot = {
  sessionKey: null,
  friendCode: null,
  friends: EMPTY_FRIENDS,
  incomingRequests: EMPTY_REQUESTS,
  outgoingRequests: EMPTY_REQUESTS,
  loaded: false,
  error: null,
};

interface UseFriendsOptions {
  userId: string | null;
  isGuest: boolean;
  onUnauthorized?: () => void;
  onFriendshipChanged?: () => Promise<void> | void;
  apiClient?: ApiClient;
}

export function useFriends({
  userId,
  isGuest,
  onUnauthorized,
  onFriendshipChanged,
  apiClient = api,
}: UseFriendsOptions) {
  const activeSessionKey = userId && !isGuest ? userId : null;
  const [snapshot, setSnapshot] = useState<FriendsStateSnapshot>(EMPTY_SNAPSHOT);
  const onUnauthorizedRef = useRef(onUnauthorized);
  const onFriendshipChangedRef = useRef(onFriendshipChanged);

  useEffect(() => {
    onUnauthorizedRef.current = onUnauthorized;
  }, [onUnauthorized]);

  useEffect(() => {
    onFriendshipChangedRef.current = onFriendshipChanged;
  }, [onFriendshipChanged]);

  const setError = useCallback(
    (nextError: string | null) => {
      setSnapshot((prev) => ({
        ...prev,
        sessionKey: activeSessionKey,
        error: nextError,
      }));
    },
    [activeSessionKey],
  );

  const handleFailure = useCallback(
    (err: unknown) => {
      if (isAbortError(err)) return;
      if (err instanceof ApiError && err.status === 401) {
        onUnauthorizedRef.current?.();
        return;
      }
      setSnapshot((prev) => ({
        ...prev,
        sessionKey: activeSessionKey,
        loaded: true,
        error: getErrorMessage(err),
      }));
    },
    [activeSessionKey],
  );

  const reset = useCallback(() => {
    setSnapshot(EMPTY_SNAPSHOT);
  }, []);

  const refresh = useCallback(
    async (signal?: AbortSignal) => {
      if (!activeSessionKey) {
        setSnapshot(EMPTY_SNAPSHOT);
        return;
      }
      try {
        const overview = await apiClient.getSocialOverview(signal);
        if (signal?.aborted) return;
        setSnapshot({
          sessionKey: activeSessionKey,
          friendCode: overview.friendCode,
          friends: overview.friends.length > 0 ? overview.friends : EMPTY_FRIENDS,
          incomingRequests:
            overview.incomingRequests.length > 0 ? overview.incomingRequests : EMPTY_REQUESTS,
          outgoingRequests:
            overview.outgoingRequests.length > 0 ? overview.outgoingRequests : EMPTY_REQUESTS,
          loaded: true,
          error: null,
        });
      } catch (err: unknown) {
        handleFailure(err);
      }
    },
    [activeSessionKey, apiClient, handleFailure],
  );

  useEffect(() => {
    if (!activeSessionKey) {
      return;
    }
    const controller = new AbortController();
    apiClient
      .getSocialOverview(controller.signal)
      .then((overview) => {
        if (controller.signal.aborted) return;
        setSnapshot({
          sessionKey: activeSessionKey,
          friendCode: overview.friendCode,
          friends: overview.friends.length > 0 ? overview.friends : EMPTY_FRIENDS,
          incomingRequests:
            overview.incomingRequests.length > 0 ? overview.incomingRequests : EMPTY_REQUESTS,
          outgoingRequests:
            overview.outgoingRequests.length > 0 ? overview.outgoingRequests : EMPTY_REQUESTS,
          loaded: true,
          error: null,
        });
      })
      .catch((err: unknown) => {
        handleFailure(err);
      });
    return () => controller.abort();
  }, [activeSessionKey, apiClient, handleFailure]);

  const sendRequest = useCallback(
    async (identifier: string): Promise<SendFriendRequestResponse | null> => {
      setError(null);
      try {
        const result = await apiClient.sendFriendRequest(identifier);
        await refresh();
        if (result.status === 'ACCEPTED') {
          await onFriendshipChangedRef.current?.();
        }
        return result;
      } catch (err: unknown) {
        handleFailure(err);
        return null;
      }
    },
    [apiClient, handleFailure, refresh, setError],
  );

  const acceptRequest = useCallback(
    async (requesterUserId: string): Promise<boolean> => {
      setError(null);
      try {
        await apiClient.acceptFriendRequest(requesterUserId);
        await refresh();
        await onFriendshipChangedRef.current?.();
        return true;
      } catch (err: unknown) {
        handleFailure(err);
        return false;
      }
    },
    [apiClient, handleFailure, refresh, setError],
  );

  const declineRequest = useCallback(
    async (requesterUserId: string): Promise<boolean> => {
      setError(null);
      try {
        await apiClient.declineFriendRequest(requesterUserId);
        await refresh();
        return true;
      } catch (err: unknown) {
        handleFailure(err);
        return false;
      }
    },
    [apiClient, handleFailure, refresh, setError],
  );

  const removeFriend = useCallback(
    async (otherUserId: string): Promise<boolean> => {
      setError(null);
      try {
        await apiClient.removeFriendship(otherUserId);
        clearCreatorReviewCache();
        await refresh();
        await onFriendshipChangedRef.current?.();
        return true;
      } catch (err: unknown) {
        handleFailure(err);
        return false;
      }
    },
    [apiClient, handleFailure, refresh, setError],
  );

  const regenerateCode = useCallback(async (): Promise<string | null> => {
    setError(null);
    try {
      const res = await apiClient.regenerateFriendCode();
      setSnapshot((prev) => ({
        ...prev,
        sessionKey: activeSessionKey,
        friendCode: res.friendCode,
        error: null,
      }));
      return res.friendCode;
    } catch (err: unknown) {
      handleFailure(err);
      return null;
    }
  }, [activeSessionKey, apiClient, handleFailure, setError]);

  const current =
    activeSessionKey !== null && snapshot.sessionKey === activeSessionKey
      ? snapshot
      : EMPTY_SNAPSHOT;
  const loading = activeSessionKey !== null && !current.loaded;

  return useMemo(
    () => ({
      friendCode: current.friendCode,
      friends: current.friends,
      incomingRequests: current.incomingRequests,
      outgoingRequests: current.outgoingRequests,
      loading,
      error: current.error,
      setError,
      reset,
      refresh,
      sendRequest,
      acceptRequest,
      declineRequest,
      removeFriend,
      regenerateCode,
    }),
    [
      acceptRequest,
      current.error,
      current.friendCode,
      current.friends,
      current.incomingRequests,
      current.outgoingRequests,
      declineRequest,
      loading,
      refresh,
      regenerateCode,
      removeFriend,
      reset,
      sendRequest,
      setError,
    ],
  );
}

export function useWatchlistCreatorReview(
  watchlistId: string | null | undefined,
  mediaId: string | null | undefined,
  enabled: boolean,
  apiClient: ApiClient = api,
) {
  const cacheKey = enabled && watchlistId && mediaId ? `${watchlistId}:${mediaId}` : null;
  const cachedEntry = cacheKey ? getCachedCreatorReview(cacheKey) : undefined;
  const [fetched, setFetched] = useState<{
    key: string;
    data: WatchlistCreatorReviewResponse | null;
  } | null>(null);

  useEffect(() => {
    if (!cacheKey || !watchlistId || !mediaId || getCachedCreatorReview(cacheKey) !== undefined) {
      return;
    }

    const controller = new AbortController();
    apiClient
      .getWatchlistCreatorReview(watchlistId, mediaId, controller.signal)
      .then((data) => {
        if (controller.signal.aborted) return;
        setCachedCreatorReview(cacheKey, data);
        setFetched({ key: cacheKey, data });
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted || isAbortError(err)) return;
        setFetched({ key: cacheKey, data: null });
      });

    return () => controller.abort();
  }, [apiClient, cacheKey, mediaId, watchlistId]);

  if (!cacheKey) {
    return { review: null, loading: false };
  }
  if (cachedEntry !== undefined) {
    return { review: cachedEntry.data, loading: false };
  }
  if (fetched && fetched.key === cacheKey) {
    return { review: fetched.data, loading: false };
  }
  return { review: null, loading: true };
}
