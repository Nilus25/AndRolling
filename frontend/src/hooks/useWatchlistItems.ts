import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import type {
  FilterMetadata,
  FilterState,
  SortBy,
  SortDirection,
  WatchlistItemResponse,
} from '../types/api';
import {
  DEFAULT_PAGE_SIZE,
  EMPTY_FILTER,
  FILTER_DEBOUNCE_MS,
  SEARCH_DEBOUNCE_MS,
} from '../utils/constants';
import { ApiError, getErrorMessage, isAbortError } from '../utils/errors';
import { validateQuerySyntax } from '../utils/query';
import { loadStoredFilter, saveStoredFilter } from '../utils/storage';
import { useDebouncedValue } from './useDebouncedValue';

interface UseWatchlistItemsOptions {
  userId: string | null;
  isGuest?: boolean;
  selectedWatchlistId: string | null;
  metadata: FilterMetadata | null;
  onError: (msg: string | null) => void;
  onUnauthorized: () => void;
  onMeUpdated: () => Promise<void>;
  apiClient?: ApiClient;
}

export function useWatchlistItems({
  userId,
  isGuest = false,
  selectedWatchlistId,
  metadata,
  onError,
  onUnauthorized,
  onMeUpdated,
  apiClient = api,
}: UseWatchlistItemsOptions) {
  const [filter, setFilter] = useState<FilterState>(EMPTY_FILTER);
  const [sortBy, setSortBy] = useState<SortBy>('DEFAULT');
  const [sortDir, setSortDir] = useState<SortDirection>('DESC');
  const [quickSearch, setQuickSearch] = useState('');

  const debouncedQuickSearch = useDebouncedValue(quickSearch, SEARCH_DEBOUNCE_MS);
  const debouncedFilter = useDebouncedValue(filter, FILTER_DEBOUNCE_MS);

  const [items, setItems] = useState<WatchlistItemResponse[]>([]);
  const [page, setPage] = useState(0);
  const [totalItems, setTotalItems] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [unseenCount, setUnseenCount] = useState(0);
  const [avgRating, setAvgRating] = useState<number | null>(null);
  const [topGenre, setTopGenre] = useState<string | null>(null);
  const [loadingItems, setLoadingItems] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);

  const fetchEpochRef = useRef(0);
  const activeAbortRef = useRef<AbortController | null>(null);

  const effectiveFilter = useMemo(
    () => (isGuest && filter.excludeSeen ? { ...filter, excludeSeen: false } : filter),
    [filter, isGuest],
  );
  const effectiveDebouncedFilter = useMemo(
    () =>
      isGuest && debouncedFilter.excludeSeen
        ? { ...debouncedFilter, excludeSeen: false }
        : debouncedFilter,
    [debouncedFilter, isGuest],
  );
  const effectiveSortBy: SortBy = isGuest && sortBy === 'UNSEEN' ? 'DEFAULT' : sortBy;

  const immediateQueryValidation = useMemo(
    () => validateQuerySyntax(effectiveFilter.query, metadata),
    [effectiveFilter.query, metadata],
  );

  const debouncedQueryValidation = useMemo(
    () => validateQuerySyntax(effectiveDebouncedFilter.query, metadata),
    [effectiveDebouncedFilter.query, metadata],
  );

  const hydrateFilterForUser = useCallback((uid: string) => {
    setFilter(loadStoredFilter(uid));
  }, []);

  useEffect(() => {
    if (!userId || isGuest) return;
    saveStoredFilter(userId, debouncedFilter);
  }, [userId, isGuest, debouncedFilter]);

  const handleFetchError = useCallback(
    (err: unknown) => {
      if (isAbortError(err)) return;
      if (err instanceof ApiError && err.status === 401) {
        onUnauthorized();
        return;
      }
      onError(getErrorMessage(err));
    },
    [onError, onUnauthorized],
  );

  const loadItems = useCallback(async () => {
    activeAbortRef.current?.abort();

    if ((!userId && !isGuest) || !selectedWatchlistId) {
      setItems([]);
      setPage(0);
      setTotalItems(0);
      setHasMore(false);
      setUnseenCount(0);
      setAvgRating(null);
      setTopGenre(null);
      setLoadingItems(false);
      return;
    }

    if (effectiveDebouncedFilter.query.trim() && !debouncedQueryValidation.valid) {
      return;
    }

    const controller = new AbortController();
    activeAbortRef.current = controller;
    const epoch = ++fetchEpochRef.current;
    setLoadingItems(true);

    try {
      const data = await apiClient.getWatchlistItems(
        selectedWatchlistId,
        effectiveDebouncedFilter,
        effectiveSortBy,
        sortDir,
        0,
        DEFAULT_PAGE_SIZE,
        debouncedQuickSearch,
        controller.signal,
      );
      if (controller.signal.aborted || epoch !== fetchEpochRef.current) return;
      setItems(data.items);
      setPage(data.page);
      setTotalItems(data.totalItems);
      setHasMore(data.hasMore);
      setUnseenCount(data.unseenCount);
      setAvgRating(data.avgRating);
      setTopGenre(data.topGenre);
      onError(null);
    } catch (err: unknown) {
      if (controller.signal.aborted || epoch !== fetchEpochRef.current) return;
      handleFetchError(err);
    } finally {
      if (!controller.signal.aborted && epoch === fetchEpochRef.current) {
        setLoadingItems(false);
      }
    }
  }, [
    apiClient,
    debouncedQueryValidation.valid,
    debouncedQuickSearch,
    effectiveDebouncedFilter,
    effectiveSortBy,
    handleFetchError,
    isGuest,
    onError,
    selectedWatchlistId,
    sortDir,
    userId,
  ]);

  useEffect(() => {
    void loadItems();
    return () => {
      activeAbortRef.current?.abort();
    };
  }, [loadItems]);

  const loadMoreItems = useCallback(async () => {
    if ((!userId && !isGuest) || !selectedWatchlistId || !hasMore || loadingItems || loadingMore) {
      return;
    }
    if (effectiveDebouncedFilter.query.trim() && !debouncedQueryValidation.valid) {
      return;
    }

    const epoch = fetchEpochRef.current;
    const nextPage = page + 1;
    setLoadingMore(true);

    try {
      const data = await apiClient.getWatchlistItems(
        selectedWatchlistId,
        effectiveDebouncedFilter,
        effectiveSortBy,
        sortDir,
        nextPage,
        DEFAULT_PAGE_SIZE,
        debouncedQuickSearch,
      );
      if (epoch !== fetchEpochRef.current) return;
      setItems((prev) => {
        const existingIds = new Set(prev.map((row) => row.item.imdbId));
        const fresh = data.items.filter((row) => !existingIds.has(row.item.imdbId));
        return [...prev, ...fresh];
      });
      setPage(data.page);
      setTotalItems(data.totalItems);
      setHasMore(data.hasMore);
      setUnseenCount(data.unseenCount);
      setAvgRating(data.avgRating);
      setTopGenre(data.topGenre);
    } catch (err: unknown) {
      if (epoch === fetchEpochRef.current) {
        handleFetchError(err);
      }
    } finally {
      if (epoch === fetchEpochRef.current) {
        setLoadingMore(false);
      }
    }
  }, [
    apiClient,
    debouncedQueryValidation.valid,
    debouncedQuickSearch,
    effectiveDebouncedFilter,
    effectiveSortBy,
    handleFetchError,
    hasMore,
    isGuest,
    loadingItems,
    loadingMore,
    page,
    selectedWatchlistId,
    sortDir,
    userId,
  ]);

  const toggleSeen = useCallback(
    async (imdbId: string, currentlySeen: boolean) => {
      if (isGuest) return;
      const previousItems = items;
      const previousUnseen = unseenCount;
      const previousTotal = totalItems;

      setItems((prev) => {
        if (filter.excludeSeen && !currentlySeen) {
          return prev.filter((row) => row.item.imdbId !== imdbId);
        }
        return prev.map((row) =>
          row.item.imdbId === imdbId ? { ...row, seen: !currentlySeen } : row,
        );
      });
      setUnseenCount((prev) => Math.max(0, currentlySeen ? prev + 1 : prev - 1));
      if (filter.excludeSeen && !currentlySeen) {
        setTotalItems((prev) => Math.max(0, prev - 1));
      }

      onError(null);
      try {
        if (currentlySeen) {
          await apiClient.unmarkSeen(imdbId);
        } else {
          await apiClient.markSeen(imdbId);
        }
        await onMeUpdated();
      } catch (err: unknown) {
        setItems(previousItems);
        setUnseenCount(previousUnseen);
        setTotalItems(previousTotal);
        handleFetchError(err);
      }
    },
    [
      apiClient,
      filter.excludeSeen,
      handleFetchError,
      isGuest,
      items,
      onError,
      onMeUpdated,
      totalItems,
      unseenCount,
    ],
  );

  const resetItemsAndFilters = useCallback(() => {
    activeAbortRef.current?.abort();
    setFilter(EMPTY_FILTER);
    setSortBy('DEFAULT');
    setSortDir('DESC');
    setQuickSearch('');
    setItems([]);
    setPage(0);
    setTotalItems(0);
    setHasMore(false);
    setUnseenCount(0);
    setAvgRating(null);
    setTopGenre(null);
  }, []);

  const listResetKey = `${selectedWatchlistId ?? ''}|${effectiveSortBy}|${sortDir}|${debouncedQuickSearch}`;

  return {
    filter: effectiveFilter,
    setFilter,
    resetFilter: useCallback(() => setFilter(EMPTY_FILTER), []),
    hydrateFilterForUser,
    sortBy: effectiveSortBy,
    sortDir,
    changeSort: useCallback((nextSortBy: SortBy, nextSortDir: SortDirection) => {
      setSortBy(isGuest && nextSortBy === 'UNSEEN' ? 'DEFAULT' : nextSortBy);
      setSortDir(nextSortDir);
    }, [isGuest]),
    quickSearch,
    setQuickSearch,
    items,
    totalItems,
    hasMore,
    unseenCount,
    avgRating,
    topGenre,
    loadingItems,
    loadingMore,
    queryValidation: immediateQueryValidation,
    listResetKey,
    loadItems,
    loadMoreItems,
    toggleSeen,
    resetItemsAndFilters,
  };
}
