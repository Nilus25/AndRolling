import { useCallback, useEffect, useMemo, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type { PublicWatchlistHitResponse } from '../types/api';
import { getErrorMessage, isAbortError } from '../utils/errors';
import { useDebouncedValue } from './useDebouncedValue';

interface UsePublicWatchlistSearchOptions {
  enabled: boolean;
  apiClient?: ApiClient;
}

const PAGE_SIZE = 20;

export function usePublicWatchlistSearch({
  enabled,
  apiClient = api,
}: UsePublicWatchlistSearchOptions) {
  const [query, setQuery] = useState('');
  const [tagFilter, setTagFilter] = useState<string | null>(null);
  const debouncedQuery = useDebouncedValue(query, 300);

  const [official, setOfficial] = useState<PublicWatchlistHitResponse[]>([]);
  const [community, setCommunity] = useState<PublicWatchlistHitResponse[]>([]);
  const [hasMore, setHasMore] = useState(false);
  const [offset, setOffset] = useState(0);
  const [settledKey, setSettledKey] = useState<string | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const trimmed = debouncedQuery.trim();
  const canSearch = enabled && (trimmed.length === 0 || trimmed.length >= 2);
  const requestKey = canSearch ? `${trimmed}\u0000${tagFilter ?? ''}` : null;
  const [prevRequestKey, setPrevRequestKey] = useState<string | null>(requestKey);
  if (prevRequestKey !== requestKey) {
    setPrevRequestKey(requestKey);
    setError(null);
  }

  useEffect(() => {
    if (!canSearch || !requestKey) {
      return;
    }
    const controller = new AbortController();
    apiClient
      .searchPublicWatchlists(trimmed, tagFilter ?? undefined, PAGE_SIZE, 0, controller.signal)
      .then((res) => {
        if (controller.signal.aborted) return;
        setOfficial(res.official);
        setCommunity(res.community);
        setHasMore(res.hasMore);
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
  }, [apiClient, canSearch, requestKey, tagFilter, trimmed]);

  const loading = Boolean(requestKey) && settledKey !== requestKey;

  const loadMore = useCallback(async () => {
    if (!canSearch || !hasMore || loadingMore) return;
    setLoadingMore(true);
    setError(null);
    try {
      const res = await apiClient.searchPublicWatchlists(
        trimmed,
        tagFilter ?? undefined,
        PAGE_SIZE,
        offset,
      );
      setCommunity((prev) => [...prev, ...res.community]);
      setHasMore(res.hasMore);
      setOffset((prev) => prev + res.community.length);
    } catch (err: unknown) {
      if (!isAbortError(err)) {
        setError(getErrorMessage(err));
      }
    } finally {
      setLoadingMore(false);
    }
  }, [apiClient, canSearch, hasMore, loadingMore, offset, tagFilter, trimmed]);

  return useMemo(
    () => ({
      query,
      setQuery,
      tagFilter,
      setTagFilter,
      official,
      community,
      hasMore,
      loading,
      loadingMore,
      error,
      tooShort: trimmed.length === 1,
      loadMore,
    }),
    [
      community,
      error,
      hasMore,
      loadMore,
      loading,
      loadingMore,
      official,
      query,
      tagFilter,
      trimmed.length,
    ],
  );
}
