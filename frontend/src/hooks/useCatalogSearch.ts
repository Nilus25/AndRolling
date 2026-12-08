import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type {
  CatalogBrowseResponse,
  CatalogSearchItemResponse,
  CatalogTypeFilter,
  FilterState,
} from '../types/api';
import { getErrorMessage, isAbortError } from '../utils/errors';

const MAX_BROWSE_CACHE_ENTRIES = 12;
const browseCache = new Map<string, CatalogBrowseResponse>();
const browseInflight = new Map<string, Promise<CatalogBrowseResponse | null>>();

function setBrowseCacheEntry(key: string, res: CatalogBrowseResponse): void {
  if (browseCache.has(key)) {
    browseCache.delete(key);
  }
  browseCache.set(key, res);
  while (browseCache.size > MAX_BROWSE_CACHE_ENTRIES) {
    const oldestKey = browseCache.keys().next().value;
    if (oldestKey === undefined) break;
    browseCache.delete(oldestKey);
  }
}

function browseCacheKey(type: CatalogTypeFilter, limit: number): string {
  return `${type}:${limit}`;
}

export function clearCatalogBrowseCache(): void {
  browseCache.clear();
  browseInflight.clear();
}

export function syncCatalogBrowseWatchlists(mediaId: string, watchlistIds: string[]): void {
  for (const [key, cached] of browseCache.entries()) {
    let changed = false;
    const nextItems = cached.items.map((item) => {
      if (item.mediaId !== mediaId) return item;
      changed = true;
      return { ...item, inOwnedWatchlistIds: watchlistIds };
    });
    if (changed) {
      browseCache.set(key, { ...cached, items: nextItems });
    }
  }
}

export async function prefetchCatalogBrowse(
  type: CatalogTypeFilter = 'all',
  limit = 24,
  apiClient: ApiClient = api,
): Promise<CatalogBrowseResponse | null> {
  const key = browseCacheKey(type, limit);
  const cached = browseCache.get(key);
  if (cached) {
    return cached;
  }
  const existing = browseInflight.get(key);
  if (existing) {
    return existing;
  }
  const promise = apiClient
    .browseCatalog({ type, offset: 0, limit })
    .then((res) => {
      setBrowseCacheEntry(key, res);
      return res;
    })
    .catch(() => null)
    .finally(() => {
      browseInflight.delete(key);
    });
  browseInflight.set(key, promise);
  return promise;
}

interface UseCatalogSearchOptions {
  limit?: number;
  debounceMs?: number;
  browseWhenEmpty?: boolean;
  typeFilter?: CatalogTypeFilter;
  activeFilter?: FilterState | null;
  apiClient?: ApiClient;
}

function itemIdentity(item: CatalogSearchItemResponse): string {
  if (item.mediaId) {
    return `local:${item.mediaId}`;
  }
  const isTv = item.mediaType === 'TV Series' || item.mediaType === 'TV Mini Series';
  return `tmdb:${isTv ? 'tv' : 'movie'}:${item.tmdbId ?? item.title}`;
}

export function useCatalogSearch({
  limit = 12,
  debounceMs = 300,
  browseWhenEmpty = false,
  typeFilter = 'all',
  activeFilter = null,
  apiClient = api,
}: UseCatalogSearchOptions = {}) {
  const [query, setQuery] = useState('');
  const [items, setItems] = useState<CatalogSearchItemResponse[]>([]);
  const [tmdbIncluded, setTmdbIncluded] = useState(false);
  const [loading, setLoading] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [hasMore, setHasMore] = useState(false);
  const [nextOffset, setNextOffset] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);
  const loadMoreAbortRef = useRef<AbortController | null>(null);
  const filterKey = useMemo(() => (activeFilter ? JSON.stringify(activeFilter) : ''), [activeFilter]);
  const filterRef = useRef<FilterState | null>(activeFilter);
  filterRef.current = activeFilter;

  useEffect(() => {
    const trimmed = query.trim();
    if (abortRef.current) {
      abortRef.current.abort();
      abortRef.current = null;
    }
    if (loadMoreAbortRef.current) {
      loadMoreAbortRef.current.abort();
      loadMoreAbortRef.current = null;
    }

    if (trimmed.length < 2) {
      if (!browseWhenEmpty) {
        setItems([]);
        setTmdbIncluded(false);
        setHasMore(false);
        setNextOffset(null);
        setLoading(false);
        setLoadingMore(false);
        setError(null);
        return;
      }

      const currentFilter = filterRef.current;
      const useSharedCache = apiClient === api && !currentFilter;
      const cacheKey = browseCacheKey(typeFilter, limit);
      const cached = useSharedCache ? browseCache.get(cacheKey) : undefined;
      if (cached) {
        setItems(cached.items);
        setTmdbIncluded(false);
        setHasMore(cached.hasMore);
        setNextOffset(cached.nextOffset);
        setLoading(false);
        setLoadingMore(false);
        setError(null);
        return;
      }

      setLoading(true);
      setLoadingMore(false);
      setError(null);
      const controller = new AbortController();
      abortRef.current = controller;
      void apiClient
        .browseCatalog(
          { type: typeFilter, offset: 0, limit, filter: currentFilter ?? undefined },
          controller.signal,
        )
        .then((res) => {
          if (controller.signal.aborted) return;
          if (useSharedCache) {
            setBrowseCacheEntry(cacheKey, res);
          }
          setItems(res.items);
          setTmdbIncluded(false);
          setHasMore(res.hasMore);
          setNextOffset(res.nextOffset);
          setLoading(false);
        })
        .catch((err: unknown) => {
          if (isAbortError(err) || controller.signal.aborted) return;
          setError(getErrorMessage(err));
          setLoading(false);
        });

      return () => {
        if (abortRef.current) {
          abortRef.current.abort();
          abortRef.current = null;
        }
      };
    }

    setLoading(true);
    setLoadingMore(false);
    setHasMore(false);
    setNextOffset(null);
    setError(null);
    const timer = window.setTimeout(() => {
      const controller = new AbortController();
      abortRef.current = controller;
      void apiClient
        .searchCatalog(trimmed, limit, controller.signal, {
          type: typeFilter,
          includeTmdb: false,
          filter: filterRef.current ?? undefined,
        })
        .then((res) => {
          if (controller.signal.aborted) return;
          setItems(res.items);
          setTmdbIncluded(res.tmdbIncluded);
          setHasMore(Boolean(res.hasMore));
          setNextOffset(res.nextOffset ?? null);
          setLoading(false);
        })
        .catch((err: unknown) => {
          if (isAbortError(err) || controller.signal.aborted) return;
          setError(getErrorMessage(err));
          setLoading(false);
        });
    }, debounceMs);

    return () => {
      window.clearTimeout(timer);
      if (abortRef.current) {
        abortRef.current.abort();
        abortRef.current = null;
      }
    };
  }, [apiClient, browseWhenEmpty, debounceMs, filterKey, limit, query, typeFilter]);

  const loadMore = useCallback(() => {
    const trimmed = query.trim();
    const isSearchMode = trimmed.length >= 2;
    if ((!browseWhenEmpty && !isSearchMode) || loading || loadingMore || !hasMore || nextOffset === null) {
      return;
    }
    if (loadMoreAbortRef.current) {
      loadMoreAbortRef.current.abort();
    }
    const controller = new AbortController();
    loadMoreAbortRef.current = controller;
    setLoadingMore(true);

    const currentFilter = filterRef.current ?? undefined;
    const nextPagePromise = isSearchMode
      ? apiClient.searchCatalog(trimmed, limit, controller.signal, {
          type: typeFilter,
          includeTmdb: false,
          offset: nextOffset,
          filter: currentFilter,
        })
      : apiClient.browseCatalog(
          { type: typeFilter, offset: nextOffset, limit, filter: currentFilter },
          controller.signal,
        );

    void nextPagePromise
      .then((res) => {
        if (controller.signal.aborted) return;
        setItems((prev) => {
          const seen = new Set(prev.map(itemIdentity));
          const merged = [...prev];
          for (const item of res.items) {
            const key = itemIdentity(item);
            if (!seen.has(key)) {
              seen.add(key);
              merged.push(item);
            }
          }
          return merged;
        });
        setHasMore(Boolean(res.hasMore));
        setNextOffset(res.nextOffset ?? null);
        setLoadingMore(false);
      })
      .catch((err: unknown) => {
        if (isAbortError(err) || controller.signal.aborted) return;
        setError(getErrorMessage(err));
        setLoadingMore(false);
      });
  }, [apiClient, browseWhenEmpty, hasMore, limit, loading, loadingMore, nextOffset, query, typeFilter]);

  const searchTmdbMore = useCallback(() => {
    const trimmed = query.trim();
    if (trimmed.length < 2 || loading) {
      return;
    }
    if (abortRef.current) {
      abortRef.current.abort();
    }
    const controller = new AbortController();
    abortRef.current = controller;
    setLoading(true);
    setError(null);
    void apiClient
      .searchCatalog(trimmed, limit, controller.signal, {
        type: typeFilter,
        includeTmdb: true,
        filter: filterRef.current ?? undefined,
      })
      .then((res) => {
        if (controller.signal.aborted) return;
        setItems(res.items);
        setTmdbIncluded(res.tmdbIncluded);
        setHasMore(false);
        setNextOffset(null);
        setLoading(false);
      })
      .catch((err: unknown) => {
        if (isAbortError(err) || controller.signal.aborted) return;
        setError(getErrorMessage(err));
        setLoading(false);
      });
  }, [apiClient, limit, loading, query, typeFilter]);

  const clear = useCallback(() => {
    setQuery('');
    setItems([]);
    setTmdbIncluded(false);
    setHasMore(false);
    setNextOffset(null);
    setError(null);
    setLoading(false);
    setLoadingMore(false);
  }, []);

  const updateItem = useCallback(
    (target: CatalogSearchItemResponse, next: CatalogSearchItemResponse) => {
      const targetKey = itemIdentity(target);
      setItems((prev) =>
        prev.map((item) => (itemIdentity(item) === targetKey ? next : item)),
      );
      if (apiClient === api) {
        for (const [key, cached] of browseCache.entries()) {
          let changed = false;
          const nextItems = cached.items.map((item) => {
            if (itemIdentity(item) !== targetKey) return item;
            changed = true;
            return next;
          });
          if (changed) {
            browseCache.set(key, { ...cached, items: nextItems });
          }
        }
      }
    },
    [apiClient],
  );

  return {
    query,
    setQuery,
    items,
    updateItem,
    tmdbIncluded,
    loading,
    loadingMore,
    hasMore,
    loadMore,
    searchTmdbMore,
    error,
    clear,
  };
}
