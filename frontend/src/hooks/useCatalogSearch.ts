import { useCallback, useEffect, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type { CatalogSearchItemResponse, CatalogTypeFilter } from '../types/api';
import { getErrorMessage, isAbortError } from '../utils/errors';

interface UseCatalogSearchOptions {
  limit?: number;
  debounceMs?: number;
  browseWhenEmpty?: boolean;
  typeFilter?: CatalogTypeFilter;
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

      setLoading(true);
      setLoadingMore(false);
      setError(null);
      const controller = new AbortController();
      abortRef.current = controller;
      void apiClient
        .browseCatalog({ type: typeFilter, offset: 0, limit }, controller.signal)
        .then((res) => {
          if (controller.signal.aborted) return;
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
    }, debounceMs);

    return () => {
      window.clearTimeout(timer);
      if (abortRef.current) {
        abortRef.current.abort();
        abortRef.current = null;
      }
    };
  }, [apiClient, browseWhenEmpty, debounceMs, limit, query, typeFilter]);

  const loadMore = useCallback(() => {
    if (!browseWhenEmpty || query.trim().length >= 2 || loading || loadingMore || !hasMore || nextOffset === null) {
      return;
    }
    if (loadMoreAbortRef.current) {
      loadMoreAbortRef.current.abort();
    }
    const controller = new AbortController();
    loadMoreAbortRef.current = controller;
    setLoadingMore(true);

    void apiClient
      .browseCatalog({ type: typeFilter, offset: nextOffset, limit }, controller.signal)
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
        setHasMore(res.hasMore);
        setNextOffset(res.nextOffset);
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

  return {
    query,
    setQuery,
    items,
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
