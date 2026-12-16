import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type { RoomSuggestionFilter } from '../api/roomsApi';
import type {
  CatalogSearchItemResponse,
  ResolveSuggestionResponse,
  SuggestionResolutionAction,
  WatchlistCommentResponse,
  WatchlistRoomResponse,
  WatchlistSuggestionResponse,
} from '../types/api';
import { ApiError, getErrorMessage, isAbortError } from '../utils/errors';

const MAX_ROOM_CACHE_ENTRIES = 20;
const ROOM_CACHE_TTL_MS = 2 * 60 * 1000;
const DEFAULT_PAGE_SIZE = 50;

interface CachedRoomEntry {
  data: WatchlistRoomResponse;
  storedAt: number;
}

const roomCache = new Map<string, CachedRoomEntry>();

function buildRoomCacheKey(watchlistId: string, status: RoomSuggestionFilter): string {
  return `${watchlistId}:${status}`;
}

function readCachedRoom(key: string): WatchlistRoomResponse | null {
  const entry = roomCache.get(key);
  if (!entry) return null;
  if (Date.now() - entry.storedAt > ROOM_CACHE_TTL_MS) {
    roomCache.delete(key);
    return null;
  }
  roomCache.delete(key);
  roomCache.set(key, entry);
  return entry.data;
}

function writeCachedRoom(key: string, data: WatchlistRoomResponse): void {
  roomCache.delete(key);
  roomCache.set(key, { data, storedAt: Date.now() });
  while (roomCache.size > MAX_ROOM_CACHE_ENTRIES) {
    const oldestKey = roomCache.keys().next().value;
    if (oldestKey === undefined) break;
    roomCache.delete(oldestKey);
  }
}

export function invalidateWatchlistRoomCache(watchlistId?: string): void {
  if (!watchlistId) {
    roomCache.clear();
    return;
  }
  for (const key of Array.from(roomCache.keys())) {
    if (key.startsWith(`${watchlistId}:`)) {
      roomCache.delete(key);
    }
  }
}

export function clearWatchlistRoomCache(): void {
  roomCache.clear();
}

function sortSuggestions(list: WatchlistSuggestionResponse[]): WatchlistSuggestionResponse[] {
  const rank = (s: WatchlistSuggestionResponse['status']) =>
    s === 'PENDING' ? 0 : s === 'ACCEPTED' ? 1 : 2;
  return [...list].sort((a, b) => {
    const rankDiff = rank(a.status) - rank(b.status);
    if (rankDiff !== 0) return rankDiff;
    if (b.voteCount !== a.voteCount) return b.voteCount - a.voteCount;
    return b.createdAt.localeCompare(a.createdAt);
  });
}

interface UseWatchlistRoomOptions {
  watchlistId: string | null;
  statusFilter: RoomSuggestionFilter;
  onUnauthorized?: () => void;
  apiClient?: ApiClient;
}

export function useWatchlistRoom({
  watchlistId,
  statusFilter,
  onUnauthorized,
  apiClient = api,
}: UseWatchlistRoomOptions) {
  const [room, setRoom] = useState<WatchlistRoomResponse | null>(() =>
    watchlistId ? readCachedRoom(buildRoomCacheKey(watchlistId, statusFilter)) : null,
  );
  const [settledKey, setSettledKey] = useState<string | null>(() =>
    watchlistId && readCachedRoom(buildRoomCacheKey(watchlistId, statusFilter))
      ? buildRoomCacheKey(watchlistId, statusFilter)
      : null,
  );
  const [loadingMoreSuggestions, setLoadingMoreSuggestions] = useState(false);
  const [loadingMoreComments, setLoadingMoreComments] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);
  const onUnauthorizedRef = useRef(onUnauthorized);

  useEffect(() => {
    onUnauthorizedRef.current = onUnauthorized;
  }, [onUnauthorized]);

  const activeKey = watchlistId ? buildRoomCacheKey(watchlistId, statusFilter) : null;
  const cachedForActive = activeKey ? readCachedRoom(activeKey) : null;
  const effectiveRoom =
    watchlistId && room && room.watchlistId === watchlistId ? room : cachedForActive;
  const loading = Boolean(activeKey) && settledKey !== activeKey && !effectiveRoom;

  const handleApiError = useCallback((err: unknown): string => {
    if (err instanceof ApiError && err.status === 401) {
      onUnauthorizedRef.current?.();
    }
    return getErrorMessage(err);
  }, []);

  const refresh = useCallback(
    async (opts?: { silent?: boolean }) => {
      if (!watchlistId) {
        setRoom(null);
        setSettledKey(null);
        return;
      }
      abortRef.current?.abort();
      const controller = new AbortController();
      abortRef.current = controller;

      const cacheKey = buildRoomCacheKey(watchlistId, statusFilter);
      if (!opts?.silent) {
        setError(null);
      }

      try {
        const fresh = await apiClient.getWatchlistRoom(
          watchlistId,
          {
            status: statusFilter,
            suggestionsLimit: DEFAULT_PAGE_SIZE,
            suggestionsOffset: 0,
            commentsLimit: DEFAULT_PAGE_SIZE,
            commentsOffset: 0,
          },
          controller.signal,
        );
        if (controller.signal.aborted) return;
        writeCachedRoom(cacheKey, fresh);
        setRoom(fresh);
        setError(null);
        setSettledKey(cacheKey);
      } catch (err: unknown) {
        if (isAbortError(err)) return;
        setError(handleApiError(err));
        setSettledKey(cacheKey);
      }
    },
    [apiClient, handleApiError, statusFilter, watchlistId],
  );

  useEffect(() => {
    if (!watchlistId) {
      return;
    }
    const controller = new AbortController();
    abortRef.current = controller;
    const cacheKey = buildRoomCacheKey(watchlistId, statusFilter);

    apiClient
      .getWatchlistRoom(
        watchlistId,
        {
          status: statusFilter,
          suggestionsLimit: DEFAULT_PAGE_SIZE,
          suggestionsOffset: 0,
          commentsLimit: DEFAULT_PAGE_SIZE,
          commentsOffset: 0,
        },
        controller.signal,
      )
      .then((fresh) => {
        if (controller.signal.aborted) return;
        writeCachedRoom(cacheKey, fresh);
        setRoom(fresh);
        setError(null);
        setSettledKey(cacheKey);
      })
      .catch((err: unknown) => {
        if (isAbortError(err) || controller.signal.aborted) return;
        setError(handleApiError(err));
        setSettledKey(cacheKey);
      });

    return () => {
      controller.abort();
    };
  }, [apiClient, handleApiError, statusFilter, watchlistId]);

  const loadMoreSuggestions = useCallback(async () => {
    if (!watchlistId || !room || loadingMoreSuggestions) return;
    if (room.suggestions.length >= room.totalSuggestions) return;
    setLoadingMoreSuggestions(true);
    try {
      const nextPage = await apiClient.getWatchlistRoom(watchlistId, {
        status: statusFilter,
        suggestionsLimit: DEFAULT_PAGE_SIZE,
        suggestionsOffset: room.suggestions.length,
        commentsLimit: 1,
        commentsOffset: 0,
      });
      setRoom((prev) => {
        if (!prev || prev.watchlistId !== watchlistId) return prev;
        const existingIds = new Set(prev.suggestions.map((s) => s.id));
        const merged = [
          ...prev.suggestions,
          ...nextPage.suggestions.filter((s) => !existingIds.has(s.id)),
        ];
        const updated = {
          ...prev,
          suggestions: merged,
          totalSuggestions: nextPage.totalSuggestions,
          pendingSuggestionCount: nextPage.pendingSuggestionCount,
        };
        writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
        return updated;
      });
    } catch (err: unknown) {
      if (!isAbortError(err)) setError(handleApiError(err));
    } finally {
      setLoadingMoreSuggestions(false);
    }
  }, [apiClient, handleApiError, loadingMoreSuggestions, room, statusFilter, watchlistId]);

  const loadMoreComments = useCallback(async () => {
    if (!watchlistId || !room || loadingMoreComments) return;
    if (room.comments.length >= room.totalComments) return;
    setLoadingMoreComments(true);
    try {
      const nextPage = await apiClient.getWatchlistRoom(watchlistId, {
        status: statusFilter,
        suggestionsLimit: 1,
        suggestionsOffset: 0,
        commentsLimit: DEFAULT_PAGE_SIZE,
        commentsOffset: room.comments.length,
      });
      setRoom((prev) => {
        if (!prev || prev.watchlistId !== watchlistId) return prev;
        const existingIds = new Set(prev.comments.map((c) => c.id));
        const merged = [
          ...prev.comments,
          ...nextPage.comments.filter((c) => !existingIds.has(c.id)),
        ];
        const updated = {
          ...prev,
          comments: merged,
          totalComments: nextPage.totalComments,
        };
        writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
        return updated;
      });
    } catch (err: unknown) {
      if (!isAbortError(err)) setError(handleApiError(err));
    } finally {
      setLoadingMoreComments(false);
    }
  }, [apiClient, handleApiError, loadingMoreComments, room, statusFilter, watchlistId]);

  const submitSuggestion = useCallback(
    async (
      target: Pick<CatalogSearchItemResponse, 'mediaId' | 'tmdbId' | 'mediaType'>,
      note: string,
    ): Promise<WatchlistSuggestionResponse | null> => {
      if (!watchlistId) return null;
      setBusyKey('suggest');
      setError(null);
      try {
        const created = await apiClient.createWatchlistSuggestion(watchlistId, {
          mediaId: target.mediaId,
          tmdbId: target.mediaId ? null : target.tmdbId,
          mediaType: target.mediaId ? null : target.mediaType,
          note: note.trim() || null,
        });
        invalidateWatchlistRoomCache(watchlistId);
        setRoom((prev) => {
          if (!prev || prev.watchlistId !== watchlistId) return prev;
          const nextSuggestions = sortSuggestions([
            created,
            ...prev.suggestions.filter((s) => s.id !== created.id),
          ]);
          const updated: WatchlistRoomResponse = {
            ...prev,
            pendingSuggestionCount: prev.pendingSuggestionCount + 1,
            totalSuggestions: prev.totalSuggestions + 1,
            suggestions: nextSuggestions,
          };
          writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
          return updated;
        });
        return created;
      } catch (err: unknown) {
        setError(handleApiError(err));
        return null;
      } finally {
        setBusyKey(null);
      }
    },
    [apiClient, handleApiError, statusFilter, watchlistId],
  );

  const toggleVote = useCallback(
    async (suggestionId: string) => {
      if (!watchlistId) return;
      const previousRoom = room;
      setError(null);
      setRoom((prev) => {
        if (!prev) return prev;
        const nextSuggestions = sortSuggestions(
          prev.suggestions.map((s) =>
            s.id === suggestionId
              ? {
                  ...s,
                  viewerVoted: !s.viewerVoted,
                  voteCount: Math.max(0, s.voteCount + (s.viewerVoted ? -1 : 1)),
                }
              : s,
          ),
        );
        return { ...prev, suggestions: nextSuggestions };
      });
      try {
        const res = await apiClient.toggleSuggestionVote(watchlistId, suggestionId);
        invalidateWatchlistRoomCache(watchlistId);
        setRoom((prev) => {
          if (!prev) return prev;
          const nextSuggestions = sortSuggestions(
            prev.suggestions.map((s) =>
              s.id === suggestionId
                ? { ...s, viewerVoted: res.voted, voteCount: res.voteCount }
                : s,
            ),
          );
          const updated = { ...prev, suggestions: nextSuggestions };
          writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
          return updated;
        });
      } catch (err: unknown) {
        if (previousRoom) setRoom(previousRoom);
        setError(handleApiError(err));
      }
    },
    [apiClient, handleApiError, room, statusFilter, watchlistId],
  );

  const resolveSuggestion = useCallback(
    async (
      suggestionId: string,
      action: SuggestionResolutionAction,
      removeItemOnReopen = false,
    ): Promise<ResolveSuggestionResponse | null> => {
      if (!watchlistId) return null;
      setBusyKey(`resolve:${suggestionId}`);
      setError(null);
      try {
        const res = await apiClient.resolveWatchlistSuggestion(
          watchlistId,
          suggestionId,
          action,
          removeItemOnReopen,
        );
        invalidateWatchlistRoomCache(watchlistId);
        await refresh({ silent: true });
        return res;
      } catch (err: unknown) {
        setError(handleApiError(err));
        return null;
      } finally {
        setBusyKey(null);
      }
    },
    [apiClient, handleApiError, refresh, watchlistId],
  );

  const deleteSuggestion = useCallback(
    async (suggestionId: string): Promise<boolean> => {
      if (!watchlistId) return false;
      setBusyKey(`delete-suggestion:${suggestionId}`);
      setError(null);
      try {
        await apiClient.deleteWatchlistSuggestion(watchlistId, suggestionId);
        invalidateWatchlistRoomCache(watchlistId);
        setRoom((prev) => {
          if (!prev) return prev;
          const target = prev.suggestions.find((s) => s.id === suggestionId);
          const wasPending = target?.status === 'PENDING';
          const updated: WatchlistRoomResponse = {
            ...prev,
            pendingSuggestionCount: Math.max(
              0,
              prev.pendingSuggestionCount - (wasPending ? 1 : 0),
            ),
            totalSuggestions: Math.max(0, prev.totalSuggestions - 1),
            suggestions: prev.suggestions.filter((s) => s.id !== suggestionId),
          };
          writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
          return updated;
        });
        return true;
      } catch (err: unknown) {
        setError(handleApiError(err));
        return false;
      } finally {
        setBusyKey(null);
      }
    },
    [apiClient, handleApiError, statusFilter, watchlistId],
  );

  const createComment = useCallback(
    async (body: string): Promise<WatchlistCommentResponse | null> => {
      if (!watchlistId) return null;
      setBusyKey('create-comment');
      setError(null);
      try {
        const created = await apiClient.createWatchlistComment(watchlistId, body);
        invalidateWatchlistRoomCache(watchlistId);
        setRoom((prev) => {
          if (!prev) return prev;
          const updated: WatchlistRoomResponse = {
            ...prev,
            totalComments: prev.totalComments + 1,
            comments: [created, ...prev.comments.filter((c) => c.id !== created.id)],
          };
          writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
          return updated;
        });
        return created;
      } catch (err: unknown) {
        setError(handleApiError(err));
        return null;
      } finally {
        setBusyKey(null);
      }
    },
    [apiClient, handleApiError, statusFilter, watchlistId],
  );

  const updateComment = useCallback(
    async (commentId: string, body: string): Promise<WatchlistCommentResponse | null> => {
      if (!watchlistId) return null;
      setBusyKey(`edit-comment:${commentId}`);
      setError(null);
      try {
        const updatedComment = await apiClient.updateWatchlistComment(watchlistId, commentId, body);
        invalidateWatchlistRoomCache(watchlistId);
        setRoom((prev) => {
          if (!prev) return prev;
          const updated: WatchlistRoomResponse = {
            ...prev,
            comments: prev.comments.map((c) => (c.id === commentId ? updatedComment : c)),
          };
          writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
          return updated;
        });
        return updatedComment;
      } catch (err: unknown) {
        setError(handleApiError(err));
        return null;
      } finally {
        setBusyKey(null);
      }
    },
    [apiClient, handleApiError, statusFilter, watchlistId],
  );

  const deleteComment = useCallback(
    async (commentId: string): Promise<boolean> => {
      if (!watchlistId) return false;
      setBusyKey(`delete-comment:${commentId}`);
      setError(null);
      try {
        await apiClient.deleteWatchlistComment(watchlistId, commentId);
        invalidateWatchlistRoomCache(watchlistId);
        setRoom((prev) => {
          if (!prev) return prev;
          const updated: WatchlistRoomResponse = {
            ...prev,
            totalComments: Math.max(0, prev.totalComments - 1),
            comments: prev.comments.filter((c) => c.id !== commentId),
          };
          writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
          return updated;
        });
        return true;
      } catch (err: unknown) {
        setError(handleApiError(err));
        return false;
      } finally {
        setBusyKey(null);
      }
    },
    [apiClient, handleApiError, statusFilter, watchlistId],
  );

  const toggleRoomsEnabled = useCallback(
    async (enabled: boolean): Promise<boolean> => {
      if (!watchlistId) return false;
      setBusyKey('toggle-room');
      setError(null);
      try {
        const res = await apiClient.setWatchlistRoomsEnabled(watchlistId, enabled);
        invalidateWatchlistRoomCache(watchlistId);
        setRoom((prev) => {
          if (!prev) return prev;
          const updated: WatchlistRoomResponse = {
            ...prev,
            roomsEnabled: res.roomsEnabled,
            canContribute: prev.canContribute
              ? res.roomsEnabled
              : res.roomsEnabled && (prev.owned || prev.canModerate),
          };
          writeCachedRoom(buildRoomCacheKey(watchlistId, statusFilter), updated);
          return updated;
        });
        await refresh({ silent: true });
        return true;
      } catch (err: unknown) {
        setError(handleApiError(err));
        return false;
      } finally {
        setBusyKey(null);
      }
    },
    [apiClient, handleApiError, refresh, statusFilter, watchlistId],
  );

  const clearError = useCallback(() => setError(null), []);

  return useMemo(
    () => ({
      room: effectiveRoom,
      loading,
      loadingMoreSuggestions,
      loadingMoreComments,
      error,
      busyKey,
      clearError,
      refresh,
      loadMoreSuggestions,
      loadMoreComments,
      submitSuggestion,
      toggleVote,
      resolveSuggestion,
      deleteSuggestion,
      createComment,
      updateComment,
      deleteComment,
      toggleRoomsEnabled,
    }),
    [
      busyKey,
      clearError,
      createComment,
      deleteComment,
      deleteSuggestion,
      error,
      loadMoreComments,
      loadMoreSuggestions,
      loading,
      loadingMoreComments,
      loadingMoreSuggestions,
      refresh,
      resolveSuggestion,
      effectiveRoom,
      submitSuggestion,
      toggleRoomsEnabled,
      toggleVote,
      updateComment,
    ],
  );
}
