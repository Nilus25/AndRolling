import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import { telemetry } from '../telemetry';
import type {
  FilterMetadata,
  FilterState,
  MediaItemResponse,
  SortBy,
  SortDirection,
  UserSubscription,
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
import { updateCachedUserState } from './useMediaDetails';
import type { UndoCommand } from './useUndoStack';

interface UseWatchlistItemsOptions {
  userId: string | null;
  isGuest?: boolean;
  watchRegion?: string;
  subscriptions?: UserSubscription[];
  selectedWatchlistId: string | null;
  metadata: FilterMetadata | null;
  onError: (msg: string | null) => void;
  onUnauthorized: () => void;
  onMeUpdated: () => Promise<void>;
  apiClient?: ApiClient;
  registerUndo?: (command: UndoCommand) => void;
  buildSeenLabel?: (targetSeen: boolean, title: string | null) => string;
  buildProgressLabel?: (targetStarted: boolean, title: string | null) => string;
  buildReviewAction?: (item: MediaItemResponse) => { label: string; onClick: () => void } | undefined;
}

interface RemovedRowSnapshot {
  row: WatchlistItemResponse;
  index: number;
}

interface ApplySeenResult {
  ok: boolean;
  removed: RemovedRowSnapshot | null;
}

export interface ToggleSeenOptions {
  title?: string | null;
  item?: MediaItemResponse | null;
  wasInProgress?: boolean;
  onUndone?: () => void;
  onRedone?: () => void;
}

export function useWatchlistItems({
  userId,
  isGuest = false,
  watchRegion,
  subscriptions,
  selectedWatchlistId,
  metadata,
  onError,
  onUnauthorized,
  onMeUpdated,
  apiClient = api,
  registerUndo,
  buildSeenLabel,
  buildProgressLabel,
  buildReviewAction,
}: UseWatchlistItemsOptions) {
  const [filter, setFilter] = useState<FilterState>(EMPTY_FILTER);
  const [sortBy, setSortBy] = useState<SortBy>('ADDED_AT');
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
  const [unavailableSourceCount, setUnavailableSourceCount] = useState(0);
  const [manualLoading, setManualLoading] = useState(false);
  const [settledKey, setSettledKey] = useState<string | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);

  const canFetch = Boolean((userId || isGuest) && selectedWatchlistId);
  const [prevCanFetch, setPrevCanFetch] = useState(canFetch);
  if (prevCanFetch !== canFetch) {
    setPrevCanFetch(canFetch);
    if (!canFetch) {
      setItems([]);
      setPage(0);
      setTotalItems(0);
      setHasMore(false);
      setUnseenCount(0);
      setAvgRating(null);
      setTopGenre(null);
      setUnavailableSourceCount(0);
    }
  }

  const fetchEpochRef = useRef(0);
  const activeAbortRef = useRef<AbortController | null>(null);

  const itemsRef = useRef<WatchlistItemResponse[]>(items);
  const totalItemsRef = useRef<number>(totalItems);
  const unseenCountRef = useRef<number>(unseenCount);
  const excludeSeenRef = useRef<boolean>(filter.excludeSeen);
  const loadItemsRef = useRef<() => Promise<void>>(async () => undefined);

  useEffect(() => {
    itemsRef.current = items;
    totalItemsRef.current = totalItems;
    unseenCountRef.current = unseenCount;
    excludeSeenRef.current = filter.excludeSeen;
  }, [items, totalItems, unseenCount, filter.excludeSeen]);

  const effectiveFilter = useMemo(
    () => ({
      ...filter,
      excludeSeen: isGuest ? false : filter.excludeSeen,
      startedOnly: isGuest ? false : filter.startedOnly,
      watchRegion: watchRegion ?? filter.watchRegion,
      subscriptions: subscriptions ?? filter.subscriptions,
    }),
    [filter, isGuest, watchRegion, subscriptions],
  );
  const effectiveDebouncedFilter = useMemo(
    () => ({
      ...debouncedFilter,
      excludeSeen: isGuest ? false : debouncedFilter.excludeSeen,
      startedOnly: isGuest ? false : debouncedFilter.startedOnly,
      watchRegion: watchRegion ?? debouncedFilter.watchRegion,
      subscriptions: subscriptions ?? debouncedFilter.subscriptions,
    }),
    [debouncedFilter, isGuest, watchRegion, subscriptions],
  );
  const effectiveSortBy: SortBy =
    isGuest && (sortBy === 'UNSEEN' || sortBy === 'STARTED') ? 'ADDED_AT' : sortBy;

  const immediateQueryValidation = useMemo(
    () => validateQuerySyntax(effectiveFilter.query, metadata),
    [effectiveFilter.query, metadata],
  );

  const debouncedQueryValidation = useMemo(
    () => validateQuerySyntax(effectiveDebouncedFilter.query, metadata),
    [effectiveDebouncedFilter.query, metadata],
  );

  const isInvalidQuery =
    effectiveDebouncedFilter.query.trim().length > 0 && !debouncedQueryValidation.valid;
  const fetchKey = useMemo(
    () =>
      canFetch && !isInvalidQuery
        ? JSON.stringify([
            userId,
            isGuest,
            selectedWatchlistId,
            effectiveDebouncedFilter,
            effectiveSortBy,
            sortDir,
            debouncedQuickSearch,
          ])
        : null,
    [
      canFetch,
      debouncedQuickSearch,
      effectiveDebouncedFilter,
      effectiveSortBy,
      isGuest,
      isInvalidQuery,
      selectedWatchlistId,
      sortDir,
      userId,
    ],
  );

  const hydrateFilterForUser = useCallback((uid: string) => {
    setFilter(loadStoredFilter(uid));
  }, []);

  useEffect(() => {
    if (!userId || isGuest) return;
    saveStoredFilter(userId, debouncedFilter);
  }, [userId, isGuest, debouncedFilter]);

  const filterMountedRef = useRef(false);
  useEffect(() => {
    if (!filterMountedRef.current) {
      filterMountedRef.current = true;
      return;
    }
    const hasQuery = effectiveDebouncedFilter.query.trim().length > 0;
    const isEmpty =
      !hasQuery &&
      effectiveDebouncedFilter.minRating === EMPTY_FILTER.minRating &&
      effectiveDebouncedFilter.maxRating === EMPTY_FILTER.maxRating &&
      effectiveDebouncedFilter.minYear === EMPTY_FILTER.minYear &&
      effectiveDebouncedFilter.maxYear === EMPTY_FILTER.maxYear &&
      effectiveDebouncedFilter.minRuntime === EMPTY_FILTER.minRuntime &&
      effectiveDebouncedFilter.maxRuntime === EMPTY_FILTER.maxRuntime &&
      effectiveDebouncedFilter.genres.length === 0 &&
      effectiveDebouncedFilter.mediaTypes.length === 0 &&
      effectiveDebouncedFilter.keywords.length === 0 &&
      !effectiveDebouncedFilter.excludeSeen;
    if (isEmpty) return;
    telemetry.trackEvent('filter_applied', {
      source: hasQuery ? 'query_constructor' : 'basic',
    });
  }, [effectiveDebouncedFilter]);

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
      setUnavailableSourceCount(0);
      setManualLoading(false);
      return;
    }

    if (effectiveDebouncedFilter.query.trim() && !debouncedQueryValidation.valid) {
      return;
    }

    const controller = new AbortController();
    activeAbortRef.current = controller;
    const epoch = ++fetchEpochRef.current;
    setManualLoading(true);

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
      setUnavailableSourceCount(data.unavailableSourceCount ?? 0);
      if (fetchKey) {
        setSettledKey(fetchKey);
      }
      onError(null);
    } catch (err: unknown) {
      if (controller.signal.aborted || epoch !== fetchEpochRef.current) return;
      handleFetchError(err);
      if (fetchKey) {
        setSettledKey(fetchKey);
      }
    } finally {
      if (!controller.signal.aborted && epoch === fetchEpochRef.current) {
        setManualLoading(false);
      }
    }
  }, [
    apiClient,
    debouncedQueryValidation.valid,
    debouncedQuickSearch,
    effectiveDebouncedFilter,
    effectiveSortBy,
    fetchKey,
    handleFetchError,
    isGuest,
    onError,
    selectedWatchlistId,
    sortDir,
    userId,
  ]);

  useEffect(() => {
    loadItemsRef.current = loadItems;
  }, [loadItems]);

  useEffect(() => {
    activeAbortRef.current?.abort();
    if (!canFetch || isInvalidQuery || !selectedWatchlistId) {
      return () => {
        activeAbortRef.current?.abort();
      };
    }
    const controller = new AbortController();
    activeAbortRef.current = controller;
    const epoch = ++fetchEpochRef.current;

    void apiClient
      .getWatchlistItems(
        selectedWatchlistId,
        effectiveDebouncedFilter,
        effectiveSortBy,
        sortDir,
        0,
        DEFAULT_PAGE_SIZE,
        debouncedQuickSearch,
        controller.signal,
      )
      .then((data) => {
        if (controller.signal.aborted || epoch !== fetchEpochRef.current) return;
        setItems(data.items);
        setPage(data.page);
        setTotalItems(data.totalItems);
        setHasMore(data.hasMore);
        setUnseenCount(data.unseenCount);
        setAvgRating(data.avgRating);
        setTopGenre(data.topGenre);
        setUnavailableSourceCount(data.unavailableSourceCount ?? 0);
        if (fetchKey) {
          setSettledKey(fetchKey);
        }
        onError(null);
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted || epoch !== fetchEpochRef.current) return;
        handleFetchError(err);
        if (fetchKey) {
          setSettledKey(fetchKey);
        }
      });

    return () => {
      activeAbortRef.current?.abort();
    };
  }, [
    apiClient,
    canFetch,
    debouncedQuickSearch,
    effectiveDebouncedFilter,
    effectiveSortBy,
    fetchKey,
    handleFetchError,
    isInvalidQuery,
    onError,
    selectedWatchlistId,
    sortDir,
  ]);

  const loadingItems = manualLoading || (Boolean(fetchKey) && settledKey !== fetchKey);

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
        const existingIds = new Set(prev.map((row) => row.item.id));
        const fresh = data.items.filter((row) => !existingIds.has(row.item.id));
        return [...prev, ...fresh];
      });
      setPage(data.page);
      setTotalItems(data.totalItems);
      setHasMore(data.hasMore);
      setUnseenCount(data.unseenCount);
      setAvgRating(data.avgRating);
      setTopGenre(data.topGenre);
      setUnavailableSourceCount(data.unavailableSourceCount ?? 0);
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

  const applySeen = useCallback(
    async (
      mediaId: string,
      targetSeen: boolean,
      restore: RemovedRowSnapshot | null,
    ): Promise<ApplySeenResult> => {
      if (isGuest) return { ok: false, removed: null };
      const previousItems: WatchlistItemResponse[] = itemsRef.current;
      const previousUnseen: number = unseenCountRef.current;
      const previousTotal: number = totalItemsRef.current;
      const excludeSeen: boolean = excludeSeenRef.current;
      const existingIndex: number = previousItems.findIndex((row) => row.item.id === mediaId);
      const existingRow: WatchlistItemResponse | null =
        existingIndex >= 0 ? previousItems[existingIndex] : null;
      const removesRow: boolean = excludeSeen && targetSeen;
      const restoresRow: boolean = excludeSeen && !targetSeen && restore !== null;

      setItems((prev) => {
        if (removesRow) {
          return prev.filter((row) => row.item.id !== mediaId);
        }
        if (restoresRow && restore && !prev.some((row) => row.item.id === mediaId)) {
          const insertAt: number = Math.min(restore.index, prev.length);
          const next: WatchlistItemResponse[] = [...prev];
          next.splice(insertAt, 0, { ...restore.row, seen: false });
          return next;
        }
        return prev.map((row) =>
          row.item.id === mediaId
            ? { ...row, seen: targetSeen, inProgress: targetSeen ? false : row.inProgress }
            : row,
        );
      });
      setUnseenCount((prev) => Math.max(0, targetSeen ? prev - 1 : prev + 1));
      if (removesRow) {
        setTotalItems((prev) => Math.max(0, prev - 1));
      } else if (restoresRow) {
        setTotalItems((prev) => prev + 1);
      }

      onError(null);
      try {
        if (targetSeen) {
          await apiClient.setWatchStatus(mediaId, 'SEEN');
          updateCachedUserState(mediaId, { seen: true, inProgress: false });
        } else {
          await apiClient.clearWatchStatus(mediaId);
          updateCachedUserState(mediaId, { seen: false });
        }
        await onMeUpdated();
        const removed: RemovedRowSnapshot | null =
          removesRow && existingRow ? { row: existingRow, index: existingIndex } : null;
        return { ok: true, removed };
      } catch (err: unknown) {
        setItems(previousItems);
        setUnseenCount(previousUnseen);
        setTotalItems(previousTotal);
        handleFetchError(err);
        return { ok: false, removed: null };
      }
    },
    [apiClient, handleFetchError, isGuest, onError, onMeUpdated],
  );

  const applyProgress = useCallback(
    async (mediaId: string, targetInProgress: boolean): Promise<boolean> => {
      if (isGuest) return false;
      const previousItems: WatchlistItemResponse[] = itemsRef.current;

      setItems((prev) =>
        prev.map((row) =>
          row.item.id === mediaId ? { ...row, inProgress: targetInProgress } : row,
        ),
      );
      onError(null);
      try {
        if (targetInProgress) {
          await apiClient.setWatchStatus(mediaId, 'IN_PROGRESS');
        } else {
          await apiClient.clearWatchStatus(mediaId);
        }
        updateCachedUserState(mediaId, { inProgress: targetInProgress });
        await onMeUpdated();
        return true;
      } catch (err: unknown) {
        setItems(previousItems);
        handleFetchError(err);
        return false;
      }
    },
    [apiClient, handleFetchError, isGuest, onError, onMeUpdated],
  );

  const toggleProgress = useCallback(
    async (
      mediaId: string,
      currentlyInProgress: boolean,
      options?: ToggleSeenOptions,
    ): Promise<void> => {
      if (isGuest) return;
      const targetInProgress: boolean = !currentlyInProgress;
      const knownTitle: string | null =
        options?.title ??
        itemsRef.current.find((row) => row.item.id === mediaId)?.item.title ??
        null;

      const ok: boolean = await applyProgress(mediaId, targetInProgress);
      if (!ok || !registerUndo) return;

      const label: string = buildProgressLabel
        ? buildProgressLabel(targetInProgress, knownTitle)
        : knownTitle ?? mediaId;

      registerUndo({
        label,
        undo: async () => {
          const undone: boolean = await applyProgress(mediaId, currentlyInProgress);
          if (!undone) throw new Error('undo failed');
          options?.onUndone?.();
        },
        redo: async () => {
          const redone: boolean = await applyProgress(mediaId, targetInProgress);
          if (!redone) throw new Error('redo failed');
          options?.onRedone?.();
        },
      });
    },
    [applyProgress, buildProgressLabel, isGuest, registerUndo],
  );

  const toggleSeen = useCallback(
    async (
      mediaId: string,
      currentlySeen: boolean,
      options?: ToggleSeenOptions,
    ): Promise<void> => {
      if (isGuest) return;
      const targetSeen: boolean = !currentlySeen;
      const existingRow = itemsRef.current.find((row) => row.item.id === mediaId);
      const knownTitle: string | null = options?.title ?? existingRow?.item.title ?? null;
      const wasInProgress: boolean =
        options?.wasInProgress ?? Boolean(existingRow?.inProgress);

      const result: ApplySeenResult = await applySeen(mediaId, targetSeen, null);
      if (!result.ok || !registerUndo) return;

      let snapshot: RemovedRowSnapshot | null = result.removed;
      const label: string = buildSeenLabel
        ? buildSeenLabel(targetSeen, knownTitle)
        : knownTitle ?? mediaId;

      const targetItem: MediaItemResponse | null = options?.item ?? existingRow?.item ?? null;
      const secondaryAction =
        targetSeen && targetItem && buildReviewAction ? buildReviewAction(targetItem) : undefined;

      registerUndo({
        label,
        secondaryAction,
        undo: async () => {
          const undone: ApplySeenResult = await applySeen(mediaId, currentlySeen, snapshot);
          if (!undone.ok) throw new Error('undo failed');
          if (targetSeen && wasInProgress) {
            const restored: boolean = await applyProgress(mediaId, true);
            if (!restored) throw new Error('undo progress restore failed');
          }
          if (snapshot) void loadItemsRef.current();
          options?.onUndone?.();
        },
        redo: async () => {
          const redone: ApplySeenResult = await applySeen(mediaId, targetSeen, null);
          if (!redone.ok) throw new Error('redo failed');
          snapshot = redone.removed ?? snapshot;
          options?.onRedone?.();
        },
      });
    },
    [applyProgress, applySeen, buildReviewAction, buildSeenLabel, isGuest, registerUndo],
  );
  const resetItemsAndFilters = useCallback(() => {
    activeAbortRef.current?.abort();
    setFilter(EMPTY_FILTER);
    setSortBy('ADDED_AT');
    setSortDir('DESC');
    setQuickSearch('');
    setItems([]);
    setPage(0);
    setTotalItems(0);
    setHasMore(false);
    setUnseenCount(0);
    setAvgRating(null);
    setTopGenre(null);
    setUnavailableSourceCount(0);
  }, []);

  const updateItemReviewSummary = useCallback(
    (
      mediaId: string,
      summary: {
        appRating: number | null;
        appRatingCount: number;
        userRating: number | null;
        lastWatchedAt: string | null;
      },
    ) => {
      setItems((prev) =>
        prev.map((row) =>
          row.item.id === mediaId
            ? {
                ...row,
                item: {
                  ...row.item,
                  appRating: summary.appRating,
                  appRatingCount: summary.appRatingCount,
                  userRating: summary.userRating,
                  lastWatchedAt: summary.lastWatchedAt,
                },
              }
            : row,
        ),
      );
    },
    [],
  );

  const listResetKey = `${selectedWatchlistId ?? ''}|${effectiveSortBy}|${sortDir}|${debouncedQuickSearch}`;

  const resetFilter = useCallback(() => setFilter(EMPTY_FILTER), []);

  const changeSort = useCallback(
    (nextSortBy: SortBy, nextSortDir: SortDirection) => {
      setSortBy(
        isGuest &&
          (nextSortBy === 'UNSEEN' ||
            nextSortBy === 'STARTED' ||
            nextSortBy === 'MY_RATING' ||
            nextSortBy === 'WATCHED_AT')
          ? 'ADDED_AT'
          : nextSortBy,
      );
      setSortDir(nextSortDir);
    },
    [isGuest],
  );

  return useMemo(
    () => ({
      filter: effectiveFilter,
      setFilter,
      resetFilter,
      hydrateFilterForUser,
      sortBy: effectiveSortBy,
      sortDir,
      changeSort,
      quickSearch,
      setQuickSearch,
      items,
      totalItems,
      hasMore,
      unseenCount,
      avgRating,
      topGenre,
      unavailableSourceCount,
      loadingItems,
      loadingMore,
      queryValidation: immediateQueryValidation,
      listResetKey,
      loadItems,
      loadMoreItems,
      toggleSeen,
      toggleProgress,
      updateItemReviewSummary,
      resetItemsAndFilters,
    }),
    [
      effectiveFilter,
      resetFilter,
      hydrateFilterForUser,
      effectiveSortBy,
      sortDir,
      changeSort,
      quickSearch,
      items,
      totalItems,
      hasMore,
      unseenCount,
      avgRating,
      topGenre,
      unavailableSourceCount,
      loadingItems,
      loadingMore,
      immediateQueryValidation,
      listResetKey,
      loadItems,
      loadMoreItems,
      toggleSeen,
      toggleProgress,
      updateItemReviewSummary,
      resetItemsAndFilters,
    ],
  );
}
