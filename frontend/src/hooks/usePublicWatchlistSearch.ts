import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type {
  PublicTagTreeNodeResponse,
  PublicWatchlistHitResponse,
  PublicWatchlistSort,
} from '../types/api';
import { getErrorMessage, isAbortError } from '../utils/errors';
import { useDebouncedValue } from './useDebouncedValue';

interface UsePublicWatchlistSearchOptions {
  enabled: boolean;
  isGuest?: boolean;
  onLikeSynced?: (watchlistId: string, liked: boolean, likeCount: number) => void;
  apiClient?: ApiClient;
}

const PAGE_SIZE = 20;
const TAG_TREE_TTL_MS = 2 * 60 * 1000;

let cachedTagTree: { nodes: PublicTagTreeNodeResponse[]; expiresAt: number } | null = null;

export function clearPublicTagTreeCache(): void {
  cachedTagTree = null;
}

export function usePublicWatchlistSearch({
  enabled,
  isGuest = false,
  onLikeSynced,
  apiClient = api,
}: UsePublicWatchlistSearchOptions) {
  const [query, setQuery] = useState('');
  const [tagFilter, setTagFilter] = useState<string | null>(null);
  const [sort, setSort] = useState<PublicWatchlistSort>('MOST_LIKED');
  const debouncedQuery = useDebouncedValue(query, 300);

  const [official, setOfficial] = useState<PublicWatchlistHitResponse[]>([]);
  const [community, setCommunity] = useState<PublicWatchlistHitResponse[]>([]);
  const [hasMore, setHasMore] = useState(false);
  const [nextCursor, setNextCursor] = useState<string | null>(null);
  const [offset, setOffset] = useState(0);
  const [settledKey, setSettledKey] = useState<string | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [likingIds, setLikingIds] = useState<Record<string, boolean>>({});

  const [tagTree, setTagTree] = useState<PublicTagTreeNodeResponse[]>(() => {
    if (apiClient === api && cachedTagTree && cachedTagTree.expiresAt > Date.now()) {
      return cachedTagTree.nodes;
    }
    return [];
  });
  const [tagTreeFetched, setTagTreeFetched] = useState<boolean>(
    () => Boolean(apiClient === api && cachedTagTree && cachedTagTree.expiresAt > Date.now()),
  );

  const loadMoreControllerRef = useRef<AbortController | null>(null);

  const trimmed = debouncedQuery.trim();
  const canSearch = enabled && (trimmed.length === 0 || trimmed.length >= 2);
  const requestKey = canSearch ? `${trimmed}\u0000${tagFilter ?? ''}\u0000${sort}` : null;
  const [prevRequestKey, setPrevRequestKey] = useState<string | null>(requestKey);
  if (prevRequestKey !== requestKey) {
    setPrevRequestKey(requestKey);
    setError(null);
    setLoadingMore(false);
  }

  const tagTreeLoading = enabled && !tagTreeFetched;

  useEffect(() => {
    if (!enabled) return;
    if (apiClient === api && cachedTagTree && cachedTagTree.expiresAt > Date.now()) {
      return;
    }
    if (typeof apiClient.getPublicTagTree !== 'function') {
      return;
    }
    const controller = new AbortController();
    apiClient
      .getPublicTagTree(controller.signal)
      .then((nodes) => {
        if (controller.signal.aborted) return;
        const safeNodes = Array.isArray(nodes) ? nodes : [];
        if (apiClient === api) {
          cachedTagTree = { nodes: safeNodes, expiresAt: Date.now() + TAG_TREE_TTL_MS };
        }
        setTagTree(safeNodes);
        setTagTreeFetched(true);
      })
      .catch(() => {
        if (controller.signal.aborted) return;
        setTagTreeFetched(true);
      });
    return () => controller.abort();
  }, [apiClient, enabled]);

  useEffect(() => {
    if (!canSearch || !requestKey) {
      return;
    }
    loadMoreControllerRef.current?.abort();
    loadMoreControllerRef.current = null;

    const controller = new AbortController();
    apiClient
      .searchPublicWatchlists(trimmed, tagFilter ?? undefined, PAGE_SIZE, 0, controller.signal, {
        sort,
      })
      .then((res) => {
        if (controller.signal.aborted) return;
        setOfficial(res.official);
        setCommunity(res.community);
        setHasMore(res.hasMore);
        setNextCursor(res.nextCursor ?? null);
        setOffset(res.community.length);
        setError(null);
        setSettledKey(requestKey);
      })
      .catch((err: unknown) => {
        if (isAbortError(err)) return;
        setError(getErrorMessage(err));
        setSettledKey(requestKey);
      });

    return () => controller.abort();
  }, [apiClient, canSearch, requestKey, sort, tagFilter, trimmed]);

  useEffect(() => {
    return () => {
      loadMoreControllerRef.current?.abort();
    };
  }, []);

  const loading = Boolean(requestKey) && settledKey !== requestKey;

  const loadMore = useCallback(async () => {
    if (!canSearch || !hasMore || loadingMore || loading) return;
    loadMoreControllerRef.current?.abort();
    const controller = new AbortController();
    loadMoreControllerRef.current = controller;
    setLoadingMore(true);
    setError(null);
    try {
      const res = await apiClient.searchPublicWatchlists(
        trimmed,
        tagFilter ?? undefined,
        PAGE_SIZE,
        nextCursor ? 0 : offset,
        controller.signal,
        { sort, cursor: nextCursor },
      );
      if (controller.signal.aborted) return;
      setCommunity((prev) => {
        const seen = new Set(prev.map((item) => item.id));
        const appended = res.community.filter((item) => !seen.has(item.id));
        return [...prev, ...appended];
      });
      setHasMore(res.hasMore);
      setNextCursor(res.nextCursor ?? null);
      setOffset((prev) => prev + res.community.length);
    } catch (err: unknown) {
      if (!isAbortError(err)) {
        setError(getErrorMessage(err));
      }
    } finally {
      if (loadMoreControllerRef.current === controller) {
        loadMoreControllerRef.current = null;
        setLoadingMore(false);
      }
    }
  }, [apiClient, canSearch, hasMore, loading, loadingMore, nextCursor, offset, sort, tagFilter, trimmed]);

  const toggleLike = useCallback(
    async (watchlistId: string) => {
      if (isGuest || likingIds[watchlistId]) return;

      const findHit = (list: PublicWatchlistHitResponse[]) =>
        list.find((item) => item.id === watchlistId);
      const previous = findHit(official) ?? findHit(community);
      if (!previous) return;

      const prevLiked = Boolean(previous.likedByMe);
      const prevCount = previous.likeCount ?? 0;
      const optimisticLiked = !prevLiked;
      const optimisticCount = Math.max(0, prevCount + (optimisticLiked ? 1 : -1));

      const applyPatch = (liked: boolean, likeCount: number) => {
        const patchList = (list: PublicWatchlistHitResponse[]) =>
          list.map((item) =>
            item.id === watchlistId ? { ...item, likedByMe: liked, likeCount } : item,
          );
        setOfficial((prev) => patchList(prev));
        setCommunity((prev) => patchList(prev));
      };

      setLikingIds((prev) => ({ ...prev, [watchlistId]: true }));
      applyPatch(optimisticLiked, optimisticCount);
      setError(null);

      try {
        const res = await apiClient.toggleWatchlistLike(watchlistId);
        applyPatch(res.liked, res.likeCount);
        onLikeSynced?.(watchlistId, res.liked, res.likeCount);
      } catch (err: unknown) {
        applyPatch(prevLiked, prevCount);
        if (!isAbortError(err)) {
          setError(getErrorMessage(err));
        }
      } finally {
        setLikingIds((prev) => {
          const next = { ...prev };
          delete next[watchlistId];
          return next;
        });
      }
    },
    [apiClient, community, isGuest, likingIds, official, onLikeSynced],
  );

  return useMemo(
    () => ({
      query,
      setQuery,
      tagFilter,
      setTagFilter,
      sort,
      setSort,
      tagTree,
      tagTreeLoading,
      official,
      community,
      hasMore,
      nextCursor,
      loading,
      loadingMore,
      likingIds,
      error,
      tooShort: trimmed.length === 1,
      loadMore,
      toggleLike,
    }),
    [
      community,
      error,
      hasMore,
      likingIds,
      loadMore,
      loading,
      loadingMore,
      nextCursor,
      official,
      query,
      sort,
      tagFilter,
      tagTree,
      tagTreeLoading,
      toggleLike,
      trimmed.length,
    ],
  );
}
