import { memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { useVirtualizer } from '@tanstack/react-virtual';
import { ArrowLeft, Check, ChevronDown, Clock, Eye, Film, ListVideo, Loader2, Search, SlidersHorizontal, Sparkles, Star, Tv, X } from 'lucide-react';
import { BookmarkActionIcon } from './ui/BookmarkActionIcon';
import { api, type ApiClient } from '../api/client';
import { useCatalogSearch } from '../hooks/useCatalogSearch';
import { useI18n, type TranslationKey } from '../i18n';
import type {
  CatalogSearchItemResponse,
  CatalogTypeFilter,
  FilterMetadata,
  FilterState,
  QueryFlavor,
  SortBy,
  SortDirection,
  VirtualWatchlistResponse,
  WatchlistItemResponse,
  WatchlistResponse,
} from '../types/api';
import { EMPTY_FILTER } from '../utils/constants';
import { formatRuntime } from '../utils/formatters';
import { handleMiddleClickNewTab, preventMiddleClickScroll } from '../utils/titleLink';
import { buildTmdbImageUrl } from '../utils/tmdb';
import { getSearchItemKey } from './CatalogSearchBar';
import { countActiveFilters, FilterControls } from './FilterPanel';
import { Modal } from './ui/Modal';
import { WatchlistTreeSelector } from './WatchlistTreeSelector';

const UNFILTERED_WATCHLIST_STATE: FilterState = {
  ...EMPTY_FILTER,
  excludeSequels: false,
};

const WATCHLIST_SORT_OPTIONS: {
  value: SortBy;
  labelKey: TranslationKey;
  defaultDir: SortDirection;
  authOnly?: boolean;
}[] = [
  { value: 'ADDED_AT', labelKey: 'browser.sortAddedAtDesc', defaultDir: 'DESC' },
  { value: 'RATING', labelKey: 'browser.sortRatingDesc', defaultDir: 'DESC' },
  { value: 'APP_RATING', labelKey: 'browser.sortAppRatingDesc', defaultDir: 'DESC' },
  { value: 'MY_RATING', labelKey: 'browser.sortMyRatingDesc', defaultDir: 'DESC', authOnly: true },
  { value: 'WATCHED_AT', labelKey: 'browser.sortWatchedAtDesc', defaultDir: 'DESC', authOnly: true },
  { value: 'YEAR', labelKey: 'browser.sortYearDesc', defaultDir: 'DESC' },
  { value: 'RUNTIME', labelKey: 'browser.sortRuntimeAsc', defaultDir: 'ASC' },
  { value: 'VOTES', labelKey: 'browser.sortVotesDesc', defaultDir: 'DESC' },
  { value: 'TITLE', labelKey: 'browser.sortTitleAsc', defaultDir: 'ASC' },
  { value: 'UNSEEN', labelKey: 'browser.sortUnseenFirst', defaultDir: 'DESC', authOnly: true },
  { value: 'STARTED', labelKey: 'browser.sortStartedFirst', defaultDir: 'DESC', authOnly: true },
];

function mapWatchlistRowToCatalogItem(
  row: WatchlistItemResponse,
  ownedWatchlistId: string | null,
): CatalogSearchItemResponse {
  const { item } = row;
  return {
    mediaId: item.id,
    tmdbId: item.tmdbId ?? null,
    mediaType: item.mediaType,
    title: item.title,
    originalTitle: item.originalTitle,
    releaseYear: item.releaseYear,
    runtimeMinutes: item.runtimeMinutes ?? null,
    posterPath: item.posterPath ?? null,
    rating: item.rating,
    tmdbRating: item.tmdbRating ?? null,
    imdbRating: item.imdbRating ?? null,
    appRating: item.appRating ?? null,
    appRatingCount: item.appRatingCount ?? 0,
    userRating: item.userRating ?? null,
    popularity: item.numVotes ?? null,
    overview: item.overview ?? null,
    genres: item.genres ?? [],
    inLocalCatalog: true,
    inOwnedWatchlistIds:
      row.inOwnedWatchlistIds ?? (ownedWatchlistId ? [ownedWatchlistId] : []),
  };
}

interface CatalogSearchModalProps {
  initialQuery?: string;
  searchRequest?: { query: string; disableFilters?: boolean; nonce: number } | null;
  isGuest: boolean;
  resolvingKey: string | null;
  closeDisabled?: boolean;
  watchlists?: WatchlistResponse[];
  publicWatchlists?: WatchlistResponse[];
  virtualLists?: VirtualWatchlistResponse[];
  selectedWatchlistId?: string | null;
  selectedOwnedWatchlist?: WatchlistResponse | null;
  watchlistOverrides?: Record<string, string[]>;
  seenSet?: Set<string>;
  filter?: FilterState;
  metadata?: FilterMetadata | null;
  flavor?: QueryFlavor;
  effectiveWatchRegion?: string;
  subscriptionCount?: number;
  onFilterChange?: (next: FilterState) => void;
  onFilterReset?: () => void;
  onOpenWatchSettings?: () => void;
  onToggleInActiveWatchlist?: (
    item: CatalogSearchItemResponse,
  ) => Promise<CatalogSearchItemResponse | null>;
  onOpenWatchlistPicker?: (
    item: CatalogSearchItemResponse,
    options?: { resolveMembership?: boolean },
  ) => void;
  onToggleSeen?: (
    item: CatalogSearchItemResponse,
    currentlySeen: boolean,
  ) => Promise<CatalogSearchItemResponse | null>;
  onItemsChange?: (items: CatalogSearchItemResponse[]) => void;
  onSelectResult: (item: CatalogSearchItemResponse) => void;
  onClearCatalogQuery?: () => void;
  onClose: () => void;
  apiClient?: ApiClient;
}

function computeColumnCount(containerWidth: number): number {
  const effectiveWidth =
    containerWidth > 0
      ? containerWidth
      : typeof window !== 'undefined'
        ? window.innerWidth * 0.9
        : 1024;
  if (effectiveWidth >= 1180) return 4;
  if (effectiveWidth >= 900) return 3;
  if (effectiveWidth >= 560) return 2;
  return 1;
}

const CATALOG_ROW_ESTIMATE_PX = 148;

export const CatalogSearchModal = memo(function CatalogSearchModal({
  initialQuery = '',
  searchRequest = null,
  isGuest,
  resolvingKey,
  closeDisabled = false,
  watchlists = [],
  publicWatchlists = [],
  virtualLists = [],
  selectedWatchlistId = null,
  selectedOwnedWatchlist = null,
  watchlistOverrides,
  seenSet,
  filter,
  metadata = null,
  flavor = 'NETFLIX_AND_CHILL',
  effectiveWatchRegion = 'ES',
  subscriptionCount = 0,
  onFilterChange,
  onFilterReset,
  onOpenWatchSettings,
  onToggleInActiveWatchlist,
  onOpenWatchlistPicker,
  onToggleSeen,
  onItemsChange,
  onSelectResult,
  onClearCatalogQuery,
  onClose,
  apiClient,
}: CatalogSearchModalProps) {
  const { t, translateGenre } = useI18n();
  const client = apiClient ?? api;
  const [activeTab, setActiveTab] = useState<'catalog' | 'watchlist'>('catalog');
  const [typeFilter, setTypeFilter] = useState<CatalogTypeFilter>('all');
  const [applyFilters, setApplyFilters] = useState(false);
  const [filterModalOpen, setFilterModalOpen] = useState(false);
  const [togglingKey, setTogglingKey] = useState<string | null>(null);
  const [togglingSeenKey, setTogglingSeenKey] = useState<string | null>(null);
  const hasFilterControls = Boolean(filter && onFilterChange && onFilterReset);
  const activeFilterCount = filter ? countActiveFilters(filter, isGuest) : 0;
  const activeFilter = applyFilters && filter ? filter : null;
  const {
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
  } = useCatalogSearch({
    limit: 24,
    browseWhenEmpty: true,
    typeFilter,
    activeFilter,
    apiClient,
  });

  const ownedLists = useMemo(() => watchlists.filter((w) => w.owned), [watchlists]);
  const followingLists = useMemo(() => watchlists.filter((w) => !w.owned), [watchlists]);
  const officialLists = useMemo(
    () =>
      isGuest
        ? publicWatchlists
        : publicWatchlists.filter(
            (pub) => pub.official && !watchlists.some((mine) => mine.id === pub.id),
          ),
    [isGuest, publicWatchlists, watchlists],
  );
  const availableVirtualLists = useMemo(
    () => (isGuest ? [] : virtualLists),
    [isGuest, virtualLists],
  );
  const allSelectableIds = useMemo(
    () => [
      ...ownedLists.map((w) => w.id),
      ...followingLists.map((w) => w.id),
      ...officialLists.map((w) => w.id),
      ...availableVirtualLists.map((v) => v.id),
    ],
    [ownedLists, followingLists, officialLists, availableVirtualLists],
  );
  const [tabWatchlistId, setTabWatchlistId] = useState<string | null>(() => selectedWatchlistId ?? null);
  const effectiveWatchlistId = useMemo(() => {
    if (tabWatchlistId && allSelectableIds.includes(tabWatchlistId)) {
      return tabWatchlistId;
    }
    if (selectedWatchlistId && allSelectableIds.includes(selectedWatchlistId)) {
      return selectedWatchlistId;
    }
    return allSelectableIds[0] ?? null;
  }, [allSelectableIds, selectedWatchlistId, tabWatchlistId]);
  const isSelectedTabWatchlistOwned = useMemo(
    () => Boolean(effectiveWatchlistId && ownedLists.some((w) => w.id === effectiveWatchlistId)),
    [effectiveWatchlistId, ownedLists],
  );

  const [watchlistQuery, setWatchlistQuery] = useState('');
  const [debouncedWatchlistQuery, setDebouncedWatchlistQuery] = useState('');
  const [watchlistSortBy, setWatchlistSortBy] = useState<SortBy>('ADDED_AT');
  const [watchlistSortDir, setWatchlistSortDir] = useState<SortDirection>('DESC');
  const [sortMenuOpen, setSortMenuOpen] = useState(false);
  const sortMenuRef = useRef<HTMLDivElement | null>(null);
  const sortOptionRefs = useRef<(HTMLButtonElement | null)[]>([]);

  const [watchlistItems, setWatchlistItems] = useState<CatalogSearchItemResponse[]>([]);
  const [watchlistPage, setWatchlistPage] = useState(0);
  const [watchlistTotalItems, setWatchlistTotalItems] = useState<number | null>(null);
  const [watchlistHasMore, setWatchlistHasMore] = useState(false);
  const [watchlistLoading, setWatchlistLoading] = useState(false);
  const [watchlistLoadingMore, setWatchlistLoadingMore] = useState(false);
  const [watchlistError, setWatchlistError] = useState<string | null>(null);
  const loadMoreAbortRef = useRef<AbortController | null>(null);
  const partialMembershipKeysRef = useRef<Set<string>>(new Set());

  useEffect(() => {
    const trimmedWatchlist = watchlistQuery.trim();
    if (!trimmedWatchlist) {
      setDebouncedWatchlistQuery('');
      return;
    }
    const timer = window.setTimeout(() => {
      setDebouncedWatchlistQuery(trimmedWatchlist);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [watchlistQuery]);

  useEffect(() => {
    if (!sortMenuOpen) return;
    const handleOutside = (e: MouseEvent) => {
      if (sortMenuRef.current && !sortMenuRef.current.contains(e.target as Node)) {
        setSortMenuOpen(false);
      }
    };
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setSortMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('keydown', handleKey);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('keydown', handleKey);
    };
  }, [sortMenuOpen]);

  const effectiveWatchlistFilter = useMemo<FilterState>(() => {
    const base: FilterState = applyFilters && filter ? filter : UNFILTERED_WATCHLIST_STATE;
    if (typeFilter === 'movie') {
      const allowed = new Set(['Movie', 'TV Movie']);
      const nextTypes =
        base.mediaTypes.length > 0
          ? base.mediaTypes.filter((m) => allowed.has(m))
          : ['Movie', 'TV Movie'];
      return { ...base, mediaTypes: nextTypes.length > 0 ? nextTypes : ['__none__'] };
    }
    if (typeFilter === 'tv') {
      const allowed = new Set(['TV Series', 'TV Mini Series']);
      const nextTypes =
        base.mediaTypes.length > 0
          ? base.mediaTypes.filter((m) => allowed.has(m))
          : ['TV Series', 'TV Mini Series'];
      return { ...base, mediaTypes: nextTypes.length > 0 ? nextTypes : ['__none__'] };
    }
    return base;
  }, [applyFilters, filter, typeFilter]);

  useEffect(() => {
    if (activeTab !== 'watchlist') return;
    if (!effectiveWatchlistId) {
      setWatchlistItems([]);
      setWatchlistTotalItems(null);
      setWatchlistHasMore(false);
      setWatchlistLoading(false);
      setWatchlistError(null);
      return;
    }
    loadMoreAbortRef.current?.abort();
    const controller = new AbortController();
    setWatchlistLoading(true);
    setWatchlistError(null);
    setWatchlistPage(0);

    client
      .getWatchlistItems(
        effectiveWatchlistId,
        effectiveWatchlistFilter,
        watchlistSortBy,
        watchlistSortDir,
        0,
        24,
        debouncedWatchlistQuery || undefined,
        controller.signal,
      )
      .then((res) => {
        if (controller.signal.aborted) return;
        const ownedId = isSelectedTabWatchlistOwned ? effectiveWatchlistId : null;
        partialMembershipKeysRef.current.clear();
        const mapped = res.items.map((row) => {
          const item = mapWatchlistRowToCatalogItem(row, ownedId);
          if (row.inOwnedWatchlistIds === undefined) {
            partialMembershipKeysRef.current.add(getSearchItemKey(item));
          }
          return item;
        });
        setWatchlistItems(mapped);
        setWatchlistTotalItems(res.totalItems);
        setWatchlistHasMore(res.hasMore);
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return;
        const message = err instanceof Error ? err.message : 'Failed to load watchlist items.';
        setWatchlistError(message);
        setWatchlistItems([]);
        setWatchlistHasMore(false);
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setWatchlistLoading(false);
        }
      });

    return () => {
      controller.abort();
    };
  }, [
    activeTab,
    client,
    debouncedWatchlistQuery,
    effectiveWatchlistFilter,
    effectiveWatchlistId,
    isSelectedTabWatchlistOwned,
    watchlistSortBy,
    watchlistSortDir,
  ]);

  const loadMoreWatchlist = useCallback(() => {
    if (
      activeTab !== 'watchlist' ||
      !effectiveWatchlistId ||
      !watchlistHasMore ||
      watchlistLoading ||
      watchlistLoadingMore
    ) {
      return;
    }
    loadMoreAbortRef.current?.abort();
    const controller = new AbortController();
    loadMoreAbortRef.current = controller;
    const nextPage = watchlistPage + 1;
    setWatchlistLoadingMore(true);

    client
      .getWatchlistItems(
        effectiveWatchlistId,
        effectiveWatchlistFilter,
        watchlistSortBy,
        watchlistSortDir,
        nextPage,
        24,
        debouncedWatchlistQuery || undefined,
        controller.signal,
      )
      .then((res) => {
        if (controller.signal.aborted) return;
        const ownedId = isSelectedTabWatchlistOwned ? effectiveWatchlistId : null;
        const nextMapped = res.items.map((row) => {
          const item = mapWatchlistRowToCatalogItem(row, ownedId);
          if (row.inOwnedWatchlistIds === undefined) {
            partialMembershipKeysRef.current.add(getSearchItemKey(item));
          }
          return item;
        });
        setWatchlistItems((prev) => {
          const seenKeys = new Set(prev.map(getSearchItemKey));
          const merged = [...prev];
          for (const entry of nextMapped) {
            const key = getSearchItemKey(entry);
            if (!seenKeys.has(key)) {
              seenKeys.add(key);
              merged.push(entry);
            }
          }
          return merged;
        });
        setWatchlistPage(nextPage);
        setWatchlistTotalItems(res.totalItems);
        setWatchlistHasMore(res.hasMore);
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return;
        const message = err instanceof Error ? err.message : 'Failed to load more titles.';
        setWatchlistError(message);
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setWatchlistLoadingMore(false);
        }
      });
  }, [
    activeTab,
    client,
    debouncedWatchlistQuery,
    effectiveWatchlistFilter,
    effectiveWatchlistId,
    isSelectedTabWatchlistOwned,
    watchlistHasMore,
    watchlistLoading,
    watchlistLoadingMore,
    watchlistPage,
    watchlistSortBy,
    watchlistSortDir,
  ]);

  const scrollRef = useRef<HTMLDivElement | null>(null);
  const scrollRafRef = useRef<number | null>(null);
  const [atBottom, setAtBottom] = useState(true);
  const [columnCount, setColumnCount] = useState<number>(() => computeColumnCount(0));

  useEffect(() => {
    if (initialQuery) {
      setQuery(initialQuery);
    }
  }, [initialQuery, setQuery]);

  useEffect(() => {
    if (!searchRequest) return;
    setActiveTab('catalog');
    setQuery(searchRequest.query);
    if (searchRequest.disableFilters) {
      setApplyFilters(false);
    }
  }, [searchRequest, setQuery]);

  const displayedItems = activeTab === 'catalog' ? items : watchlistItems;
  const displayedLoading = activeTab === 'catalog' ? loading : watchlistLoading;
  const displayedLoadingMore = activeTab === 'catalog' ? loadingMore : watchlistLoadingMore;
  const displayedHasMore = activeTab === 'catalog' ? hasMore : watchlistHasMore;
  const displayedError = activeTab === 'catalog' ? error : watchlistError;
  const loadMoreActive = activeTab === 'catalog' ? loadMore : loadMoreWatchlist;

  const updateDisplayedItem = useCallback(
    (target: CatalogSearchItemResponse, updated: CatalogSearchItemResponse) => {
      if (activeTab === 'catalog') {
        updateItem(target, updated);
        return;
      }
      const targetKey = getSearchItemKey(target);
      setWatchlistItems((prev) =>
        prev.map((entry) => (getSearchItemKey(entry) === targetKey ? updated : entry)),
      );
    },
    [activeTab, updateItem],
  );

  useEffect(() => {
    onItemsChange?.(displayedItems);
  }, [displayedItems, onItemsChange]);

  const trimmed = query.trim();
  const rowCount = Math.ceil(displayedItems.length / columnCount);

  useEffect(() => {
    const el = scrollRef.current;
    if (!el) return;
    const updateCols = () => {
      const next = computeColumnCount(el.clientWidth);
      setColumnCount((prev) => (prev === next ? prev : next));
    };
    updateCols();
    if (typeof ResizeObserver === 'undefined') {
      window.addEventListener('resize', updateCols);
      return () => window.removeEventListener('resize', updateCols);
    }
    const observer = new ResizeObserver(updateCols);
    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  const observeElementRect = useCallback(
    (
      instance: { scrollElement: HTMLDivElement | null },
      cb: (rect: { width: number; height: number }) => void,
    ) => {
      const el = instance.scrollElement;
      if (!el) return;
      const emit = () => {
        const rect = el.getBoundingClientRect();
        cb(
          rect.height > 0
            ? { width: rect.width, height: rect.height }
            : { width: 960, height: 640 },
        );
      };
      emit();
      if (typeof ResizeObserver === 'undefined') {
        window.addEventListener('resize', emit);
        return () => window.removeEventListener('resize', emit);
      }
      const observer = new ResizeObserver(emit);
      observer.observe(el);
      return () => observer.disconnect();
    },
    [],
  );

  const rowVirtualizer = useVirtualizer({
    count: rowCount,
    getScrollElement: () => scrollRef.current,
    estimateSize: () => CATALOG_ROW_ESTIMATE_PX,
    overscan: 3,
    initialRect: { width: 960, height: 640 },
    observeElementRect,
    getItemKey: (rowIndex) => {
      const firstItem = displayedItems[rowIndex * columnCount];
      return firstItem ? `${columnCount}:${getSearchItemKey(firstItem)}` : `${columnCount}:${rowIndex}`;
    },
  });

  const virtualRows = rowVirtualizer.getVirtualItems();

  useEffect(() => {
    if (!displayedHasMore || displayedLoading || displayedLoadingMore || virtualRows.length === 0) {
      return;
    }
    const lastVirtual = virtualRows[virtualRows.length - 1];
    if (lastVirtual.index >= rowCount - 2) {
      loadMoreActive();
    }
  }, [displayedHasMore, displayedLoading, displayedLoadingMore, loadMoreActive, rowCount, virtualRows]);

  const updateScrollState = useCallback(() => {
    const el = scrollRef.current;
    if (!el) return;
    const distanceToBottom = el.scrollHeight - el.scrollTop - el.clientHeight;
    const nextAtBottom = distanceToBottom <= 8;
    setAtBottom((prev) => (prev === nextAtBottom ? prev : nextAtBottom));
    if (displayedHasMore && !displayedLoadingMore && distanceToBottom < 160) {
      loadMoreActive();
    }
  }, [displayedHasMore, displayedLoadingMore, loadMoreActive]);

  const scheduleScrollStateUpdate = useCallback(() => {
    if (scrollRafRef.current !== null) return;
    scrollRafRef.current = requestAnimationFrame(() => {
      scrollRafRef.current = null;
      updateScrollState();
    });
  }, [updateScrollState]);

  useEffect(() => {
    return () => {
      if (scrollRafRef.current !== null) {
        cancelAnimationFrame(scrollRafRef.current);
        scrollRafRef.current = null;
      }
    };
  }, []);

  useLayoutEffect(() => {
    updateScrollState();
  }, [displayedItems.length, displayedHasMore, updateScrollState]);

  const isWatchlistMode = activeTab === 'watchlist';
  const showScrollCue = displayedHasMore || !atBottom;
  const sortOptions = isGuest
    ? WATCHLIST_SORT_OPTIONS.filter((opt) => !opt.authOnly)
    : WATCHLIST_SORT_OPTIONS;
  const activeSortOption = sortOptions.find((o) => o.value === watchlistSortBy);
  const activeSortLabel = activeSortOption ? t(activeSortOption.labelKey) : t('browser.sortDefault');

  return (
    <>
    <Modal
      titleId="catalog-search-modal-title"
      onClose={onClose}
      disableHistory={true}
      closeDisabled={closeDisabled || filterModalOpen}
      panelClassName={`neo-panel-purple w-full h-[90dvh] sm:h-[92dvh] max-w-[96vw] sm:max-w-[94vw] !p-3 sm:!p-5 ${
        isWatchlistMode ? 'border-[#FF7A00]/75' : 'border-[#00E5FF]/70'
      }`}
      wrapperClassName="w-full max-w-[96vw] sm:max-w-[94vw]"
    >
      <h2 id="catalog-search-modal-title" className="sr-only">
        {t('catalogSearch.modalTitle')}
      </h2>

      <div
        className={`flex items-center sm:items-end justify-between gap-2 pb-2.5 sm:pb-0 border-b transition-colors ${
          isWatchlistMode ? 'border-[#FF7A00]/65' : 'border-[#00E5FF]/60'
        }`}
      >
        <button
          type="button"
          onClick={onClose}
          aria-label={t('common.back')}
          className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-purple-400/35 bg-[#090118]/90 text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-[#00E5FF] sm:hidden"
        >
          <ArrowLeft className="h-5 w-5" aria-hidden="true" />
        </button>

        <div
          role="tablist"
          aria-label={t('catalogSearch.modalTitle')}
          className="flex-1 grid grid-cols-2 gap-1 rounded-lg border border-purple-500/35 bg-[#090118]/90 p-1 sm:flex sm:flex-initial sm:min-w-0 sm:items-end sm:gap-1 sm:rounded-none sm:border-0 sm:bg-transparent sm:p-0"
        >
          <button
            type="button"
            role="tab"
            aria-selected={!isWatchlistMode}
            aria-label={t('catalogSearch.tabCatalog')}
            onClick={() => setActiveTab('catalog')}
            className={`relative inline-flex items-center justify-center gap-1.5 sm:gap-2 rounded-md py-1.5 px-2.5 text-xs font-extrabold transition sm:rounded-b-none sm:rounded-t-md sm:border sm:border-b-0 sm:px-3.5 sm:py-2 ${
              !isWatchlistMode
                ? 'border border-[#00E5FF]/75 bg-[#00E5FF]/15 text-[#00E5FF] shadow-[0_0_10px_rgba(0,229,255,0.16)] sm:-mb-px sm:border-[#00E5FF] sm:bg-[#13052B] sm:pb-[9px] sm:shadow-[0_-2px_12px_rgba(0,229,255,0.18)]'
                : 'text-purple-200/75 hover:text-white sm:border-purple-500/30 sm:bg-[#090118]/75 sm:hover:border-[#00E5FF]/45'
            }`}
          >
            <Search className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate sm:hidden">{t('catalogSearch.tabCatalogShort')}</span>
            <span className="hidden truncate sm:inline">{t('catalogSearch.tabCatalog')}</span>
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={isWatchlistMode}
            aria-label={t('catalogSearch.tabWatchlist')}
            onClick={() => setActiveTab('watchlist')}
            className={`relative inline-flex items-center justify-center gap-1.5 sm:gap-2 rounded-md py-1.5 px-2.5 text-xs font-extrabold transition sm:rounded-b-none sm:rounded-t-md sm:border sm:border-b-0 sm:px-3.5 sm:py-2 ${
              isWatchlistMode
                ? 'border border-[#FF7A00]/75 bg-[#FF7A00]/15 text-[#FF9E44] shadow-[0_0_10px_rgba(255,122,0,0.16)] sm:-mb-px sm:border-[#FF7A00] sm:bg-[#13052B] sm:pb-[9px] sm:shadow-[0_-2px_12px_rgba(255,122,0,0.18)]'
                : 'text-purple-200/75 hover:text-white sm:border-purple-500/30 sm:bg-[#090118]/75 sm:hover:border-[#FF7A00]/45'
            }`}
          >
            <ListVideo className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate sm:hidden">{t('catalogSearch.tabWatchlistShort')}</span>
            <span className="hidden truncate sm:inline">{t('catalogSearch.tabWatchlist')}</span>
          </button>
        </div>

        <button
          type="button"
          onClick={onClose}
          aria-label="Close"
          className="hidden sm:inline-flex mb-1.5 shrink-0 rounded-md border border-purple-400/30 p-1.5 text-purple-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54]"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>

      {isGuest && activeTab === 'catalog' && (
        <div className="mt-3 rounded-md border border-[#00E5FF]/40 bg-[#061326] px-3 py-2 text-xs text-cyan-100">
          {t('catalogSearch.guestNotice')}
        </div>
      )}

      <div className="mt-3 flex flex-col gap-2 sm:flex-row sm:items-center">
        <div
          className={`flex w-fit shrink-0 items-center gap-1 rounded-md border bg-[#090118] p-1 transition-colors ${
            isWatchlistMode ? 'border-[#FF7A00]/45' : 'border-[#00E5FF]/35'
          }`}
        >
          {(
            [
              { id: 'all', label: t('catalogSearch.filterAll') },
              { id: 'movie', label: t('catalogSearch.filterMovies') },
              { id: 'tv', label: t('catalogSearch.filterSeries') },
            ] as const
          ).map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setTypeFilter(tab.id)}
              className={`rounded px-2.5 py-1 text-xs font-bold transition ${
                typeFilter === tab.id
                  ? isWatchlistMode
                    ? 'bg-[#FF7A00] text-[#090118]'
                    : 'bg-[#00E5FF] text-[#061326]'
                  : 'text-purple-200/80 hover:text-white'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        <div className="relative min-w-0 flex-1">
          {displayedLoading ? (
            <>
              <Loader2
                className={`pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 animate-spin ${
                  isWatchlistMode ? 'text-[#FF9E44]' : 'text-[#00E5FF]'
                }`}
                aria-hidden="true"
              />
              <span role="status" className="sr-only">
                {t('common.loading')}
              </span>
            </>
          ) : (
            <Search
              className={`pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 ${
                isWatchlistMode ? 'text-[#FF9E44]' : 'text-[#00E5FF]'
              }`}
              aria-hidden="true"
            />
          )}
          <input
            type="text"
            role="searchbox"
            value={activeTab === 'catalog' ? query : watchlistQuery}
            onChange={(e) => {
              if (activeTab === 'catalog') {
                const nextValue = e.target.value;
                setQuery(nextValue);
                if (nextValue === '' && query !== '') {
                  onClearCatalogQuery?.();
                }
              } else {
                setWatchlistQuery(e.target.value);
              }
            }}
            placeholder={
              activeTab === 'watchlist'
                ? t('catalogSearch.watchlistPlaceholder')
                : isGuest
                  ? t('catalogSearch.guestPlaceholder')
                  : t('catalogSearch.placeholder')
            }
            aria-label={t('catalogSearch.modalTitle')}
            className={`w-full rounded-md border py-2 pl-9 pr-9 text-sm text-white placeholder:text-purple-300/50 focus:outline-none ${
              isWatchlistMode
                ? 'border-[#FF7A00]/55 bg-[#120703]/80 focus:border-[#FF7A00]'
                : 'border-[#00E5FF]/50 bg-[#070214] focus:border-[#00E5FF]'
            }`}
          />
          {(activeTab === 'catalog' ? query : watchlistQuery) && (
            <button
              type="button"
              aria-label="Clear search"
              onClick={() => {
                if (activeTab === 'catalog') {
                  setQuery('');
                  onClearCatalogQuery?.();
                } else {
                  setWatchlistQuery('');
                }
              }}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-0.5 text-purple-300/70 hover:text-white"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          )}
        </div>
      </div>

      {hasFilterControls && (
        <div className="mt-2 flex flex-wrap items-center gap-2">
          <button
            type="button"
            role="switch"
            aria-checked={applyFilters}
            onClick={() => setApplyFilters((prev) => !prev)}
            className="inline-flex w-fit items-center gap-2.5 rounded-md border border-purple-500/35 bg-[#090118]/80 px-3 py-1.5 text-xs font-bold text-purple-100 transition hover:border-purple-400/60 hover:text-white"
          >
            <span
              aria-hidden="true"
              className={`relative inline-flex h-5 w-9 shrink-0 items-center rounded-full border transition ${
                applyFilters
                  ? 'border-[#39FF14] bg-[#39FF14]/25'
                  : 'border-purple-400/50 bg-[#14062B]'
              }`}
            >
              <span
                className={`inline-block h-3.5 w-3.5 rounded-full transition-transform ${
                  applyFilters
                    ? 'translate-x-4 bg-[#39FF14]'
                    : 'translate-x-0.5 bg-purple-300/80'
                }`}
              />
            </span>
            <span>{t('catalogSearch.applyFilters')}</span>
            {activeFilterCount > 0 && (
              <span
                className={`rounded px-1.5 py-0.5 text-[10px] font-extrabold ${
                  applyFilters
                    ? 'bg-[#39FF14] text-[#090118]'
                    : 'border border-purple-400/40 bg-[#14062B] text-purple-200'
                }`}
              >
                {activeFilterCount}
              </span>
            )}
          </button>

          <button
            type="button"
            onClick={() => setFilterModalOpen(true)}
            className={`inline-flex w-fit items-center gap-1.5 rounded border border-purple-400/45 bg-[#14062B] px-3 py-1.5 text-xs font-bold text-purple-200 transition ${
              isWatchlistMode
                ? 'hover:border-[#FF7A00] hover:text-[#FF9E44]'
                : 'hover:border-[#00E5FF] hover:text-[#00E5FF]'
            }`}
          >
            <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t('catalogSearch.editFilters')}</span>
          </button>
        </div>
      )}

      {activeTab === 'watchlist' && (
        <div className="mt-2 flex flex-wrap items-center gap-2">
          <div className="flex min-w-[220px] max-w-full flex-1 items-center gap-2 rounded-md border border-[#FF7A00]/40 bg-[#090118]/90 px-3 py-1.5 sm:max-w-md">
            <span className="shrink-0 text-xs font-bold text-[#FF9E44]">
              {t('catalogSearch.watchlistSelectLabel')}
            </span>
            <WatchlistTreeSelector
              id="catalog-watchlist-select"
              ariaLabel={t('catalogSearch.watchlistSelectLabel')}
              listboxAriaLabel={`${t('catalogSearch.watchlistSelectLabel')} options`}
              watchlists={watchlists}
              publicWatchlists={publicWatchlists}
              virtualLists={virtualLists}
              selectedWatchlistId={effectiveWatchlistId}
              isGuest={isGuest}
              onSelectWatchlist={(id) => setTabWatchlistId(id || null)}
              placeholder={allSelectableIds.length === 0 ? t('catalogSearch.noWatchlists') : undefined}
              disabled={allSelectableIds.length === 0}
              accent="orange"
              className="relative min-w-[160px] flex-1"
            />
            {watchlistTotalItems !== null && (
              <span className="shrink-0 rounded bg-[#FF7A00] px-2 py-0.5 text-[11px] font-extrabold text-[#090118]">
                {watchlistTotalItems}
              </span>
            )}
          </div>

          <div ref={sortMenuRef} className="relative shrink-0">
            <button
              type="button"
              aria-haspopup="listbox"
              aria-expanded={sortMenuOpen}
              aria-label={`${t('browser.sortLabel')}: ${activeSortLabel}`}
              onClick={() => setSortMenuOpen((prev) => !prev)}
              className="inline-flex items-center gap-1.5 rounded border border-[#FF7A00]/60 bg-[#14062B] px-3 py-1.5 text-xs font-bold text-[#FF9E44] transition hover:border-[#FF7A00] hover:text-white"
            >
              <span>{t('browser.sortLabel')}: {activeSortLabel}</span>
              <ChevronDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
            </button>

            {sortMenuOpen && (
              <div
                role="listbox"
                aria-label="Sort watchlist items"
                className="absolute left-0 top-full z-20 mt-1.5 w-48 rounded border-2 border-[#FF7A00] bg-[#090118] p-1 shadow-[0_8px_24px_rgba(0,0,0,0.75)]"
              >
                {sortOptions.map((opt, idx) => {
                  const selected = watchlistSortBy === opt.value;
                  return (
                    <button
                      key={opt.value}
                      ref={(el) => {
                        sortOptionRefs.current[idx] = el;
                      }}
                      type="button"
                      role="option"
                      aria-selected={selected}
                      onKeyDown={(e) => {
                        if (e.key === 'ArrowDown') {
                          e.preventDefault();
                          sortOptionRefs.current[(idx + 1) % sortOptions.length]?.focus();
                        } else if (e.key === 'ArrowUp') {
                          e.preventDefault();
                          sortOptionRefs.current[(idx - 1 + sortOptions.length) % sortOptions.length]?.focus();
                        }
                      }}
                      onClick={() => {
                        setWatchlistSortBy(opt.value);
                        setWatchlistSortDir(opt.defaultDir);
                        setSortMenuOpen(false);
                      }}
                      className={`flex w-full items-center justify-between rounded px-2.5 py-1.5 text-left text-xs font-bold transition ${
                        selected
                          ? 'bg-[#FF7A00] text-[#090118]'
                          : 'text-orange-100 hover:bg-[#1E0B3B] hover:text-[#39FF14]'
                      }`}
                    >
                      <span>{t(opt.labelKey)}</span>
                      {selected && <Check className="h-3.5 w-3.5" aria-hidden="true" />}
                    </button>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      )}

      <div className="relative mt-4 min-h-0 flex-1 flex flex-col">
        <div
          ref={scrollRef}
          onScroll={scheduleScrollStateUpdate}
          className="scrollbar-none min-h-0 flex-1 overflow-y-auto pr-1"
        >
          {displayedLoading && displayedItems.length === 0 ? (
            <div
              className={`flex items-center justify-center gap-2 py-10 text-xs font-semibold ${
                isWatchlistMode ? 'text-[#FF9E44]' : 'text-[#00E5FF]'
              }`}
            >
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              <span>{t('common.loading')}</span>
            </div>
          ) : displayedError ? (
            <p className="py-6 text-center text-xs font-semibold text-[#FF2E54]">{displayedError}</p>
          ) : displayedItems.length === 0 ? (
            <div className="flex flex-col items-center justify-center gap-3 py-10 text-center">
              <p className="text-xs text-purple-200/70">
                {activeTab === 'watchlist'
                  ? effectiveWatchlistId
                    ? t('catalogSearch.watchlistEmpty')
                    : t('catalogSearch.noWatchlists')
                  : t('catalogSearch.empty')}
              </p>
              {activeTab === 'catalog' && !isGuest && trimmed.length >= 2 && !tmdbIncluded && (
                <button
                  type="button"
                  onClick={searchTmdbMore}
                  className="inline-flex items-center gap-1.5 rounded-md border border-[#00E5FF]/60 bg-[#061326] px-3 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15"
                >
                  <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{t('catalogSearch.searchTmdb')}</span>
                </button>
              )}
            </div>
          ) : (
            <>
              <div
                className={`relative w-full transition-opacity ${displayedLoading ? 'opacity-60' : ''}`}
                style={{ height: `${rowVirtualizer.getTotalSize()}px` }}
              >
                {virtualRows.map((virtualRow) => {
                  const startIndex = virtualRow.index * columnCount;
                  const rowItems = displayedItems.slice(startIndex, startIndex + columnCount);
                  return (
                    <div
                      key={virtualRow.key}
                      ref={rowVirtualizer.measureElement}
                      data-index={virtualRow.index}
                      className="grid gap-3 pb-3"
                      style={{
                        position: 'absolute',
                        top: 0,
                        left: 0,
                        width: '100%',
                        gridTemplateColumns: `repeat(${columnCount}, minmax(0, 1fr))`,
                        transform: `translateY(${virtualRow.start}px)`,
                      }}
                    >
                      {rowItems.map((item) => {
                  const key = getSearchItemKey(item);
                  const posterUrl = buildTmdbImageUrl(item.posterPath, 'w185');
                  const isTv = item.mediaType === 'TV Series' || item.mediaType === 'TV Mini Series';
                  const isResolving = resolvingKey === key;
                  const isToggling = togglingKey === key;
                  const isTogglingSeen = togglingSeenKey === key;
                  const effectiveWatchlistIds =
                    (item.mediaId && watchlistOverrides?.[item.mediaId]) ??
                    item.inOwnedWatchlistIds;
                  const inActiveList =
                    Boolean(selectedOwnedWatchlist) &&
                    effectiveWatchlistIds.includes(selectedOwnedWatchlist!.id);
                  const isSeen = Boolean(item.mediaId && seenSet?.has(item.mediaId));
                  const visibleGenres = (item.genres ?? []).slice(0, 3);

                  return (
                    <div
                      key={key}
                      className={`flex items-start gap-2 rounded-lg border border-purple-500/35 bg-[#0D0620]/90 p-2.5 transition ${
                        isWatchlistMode
                          ? 'hover:border-[#FF7A00] hover:bg-[#1C0B05]/80'
                          : 'hover:border-[#00E5FF] hover:bg-[#140A2E]'
                      }`}
                    >
                      <button
                        type="button"
                        disabled={Boolean(resolvingKey)}
                        onMouseDown={preventMiddleClickScroll}
                        onAuxClick={(e) =>
                          handleMiddleClickNewTab(
                            e,
                            { mediaId: item.mediaId, title: item.title, releaseYear: item.releaseYear, tmdbId: item.tmdbId, mediaType: item.mediaType },
                            isGuest,
                          )
                        }
                        onClick={() => onSelectResult(item)}
                        className="flex min-w-0 flex-1 items-start gap-3 text-left disabled:opacity-60"
                      >
                        {posterUrl ? (
                          <img
                            src={posterUrl}
                            alt={item.title}
                            loading="lazy"
                            decoding="async"
                            className="h-24 w-16 shrink-0 rounded border border-purple-400/30 object-cover"
                          />
                        ) : (
                          <div className="flex h-24 w-16 shrink-0 items-center justify-center rounded border border-purple-400/30 bg-[#14062B] text-purple-300/60">
                            {isTv ? <Tv className="h-6 w-6" /> : <Film className="h-6 w-6" />}
                          </div>
                        )}

                        <div className="min-w-0 flex-1 space-y-1">
                          <div className="flex items-start justify-between gap-2">
                            <span className="line-clamp-2 text-sm font-bold text-white">
                              {item.title}
                            </span>
                            {isResolving && (
                              <Loader2
                                className={`h-4 w-4 shrink-0 animate-spin ${
                                  isWatchlistMode ? 'text-[#FF9E44]' : 'text-[#00E5FF]'
                                }`}
                                aria-hidden="true"
                              />
                            )}
                          </div>
                          {item.originalTitle && item.originalTitle !== item.title && (
                            <p className="truncate text-[11px] italic text-purple-200/65">
                              {item.originalTitle}
                            </p>
                          )}
                          <div className="flex flex-wrap items-center gap-2 text-[11px] text-purple-200/80">
                            {item.releaseYear && <span>{item.releaseYear}</span>}
                            <span>{item.mediaType}</span>
                            {item.runtimeMinutes !== null && item.runtimeMinutes !== undefined && (
                              <span className="inline-flex items-center gap-0.5 text-purple-200/80">
                                <Clock className="h-3 w-3" aria-hidden="true" />
                                {formatRuntime(item.runtimeMinutes)}
                              </span>
                            )}
                            {item.rating !== null && (
                              <span className="inline-flex items-center gap-0.5 font-bold text-[#FFE600]">
                                <Star className="h-3 w-3 fill-[#FFE600]" aria-hidden="true" />
                                {item.rating.toFixed(1)}
                              </span>
                            )}
                            {item.userRating !== null && item.userRating !== undefined && (
                              <span
                                title={`${t('review.ratingLabel')}: ${item.userRating.toFixed(1)}`}
                                className="inline-flex items-center gap-0.5 rounded bg-[#9B6BFF] px-1.5 py-0.5 text-[10px] font-extrabold leading-none text-[#090118]"
                              >
                                <Star className="h-2.5 w-2.5 fill-[#090118]" aria-hidden="true" />
                                {item.userRating.toFixed(1)}
                              </span>
                            )}
                          </div>
                          {visibleGenres.length > 0 && (
                            <div className="flex flex-wrap gap-1 pt-0.5">
                              {visibleGenres.map((genre) => (
                                <span
                                  key={genre}
                                  className="rounded border border-purple-400/35 bg-[#1B0938] px-1.5 py-0.5 text-[10px] font-semibold text-purple-100"
                                >
                                  {translateGenre(genre)}
                                </span>
                              ))}
                            </div>
                          )}
                          {item.overview && (
                            <p className="line-clamp-2 text-[11px] leading-relaxed text-purple-200/70">
                              {item.overview}
                            </p>
                          )}
                          {!item.inLocalCatalog && (
                            <div className="flex flex-wrap items-center gap-1.5 pt-0.5">
                              <span className="inline-flex items-center gap-0.5 rounded border border-[#00E5FF]/50 bg-[#00E5FF]/10 px-1.5 py-0.5 text-[10px] font-bold text-[#00E5FF]">
                                <Sparkles className="h-2.5 w-2.5" aria-hidden="true" />
                                {applyFilters ? t('catalogSearch.fromTmdbUnfiltered') : t('catalogSearch.fromTmdb')}
                              </span>
                            </div>
                          )}
                        </div>
                      </button>

                      {!isGuest && ((selectedOwnedWatchlist && onToggleInActiveWatchlist) || onOpenWatchlistPicker || onToggleSeen) && (
                        <div className="flex shrink-0 flex-col gap-1.5">
                          {((selectedOwnedWatchlist && onToggleInActiveWatchlist) || onOpenWatchlistPicker) && (() => {
                            if (selectedOwnedWatchlist && onToggleInActiveWatchlist) {
                              return (
                                <button
                                  type="button"
                                  disabled={isToggling || Boolean(resolvingKey)}
                                  aria-pressed={inActiveList}
                                  aria-label={t(
                                    inActiveList ? 'titleViewer.removeFromActive' : 'titleViewer.addToActive',
                                    { name: selectedOwnedWatchlist.name },
                                  )}
                                  title={
                                    onOpenWatchlistPicker
                                      ? `${t(inActiveList ? 'titleViewer.removeFromActive' : 'titleViewer.addToActive', { name: selectedOwnedWatchlist.name })} · ${t('catalogSearch.rightClickSaveHint')}`
                                      : t(inActiveList ? 'titleViewer.removeFromActive' : 'titleViewer.addToActive', {
                                          name: selectedOwnedWatchlist.name,
                                        })
                                  }
                                  onContextMenu={(e) => {
                                    if (!onOpenWatchlistPicker) return;
                                    e.preventDefault();
                                    e.stopPropagation();
                                    if (isWatchlistMode && partialMembershipKeysRef.current.has(key)) {
                                      onOpenWatchlistPicker(item, { resolveMembership: true });
                                    } else {
                                      onOpenWatchlistPicker(item);
                                    }
                                  }}
                                  onClick={async (e) => {
                                    e.stopPropagation();
                                    setTogglingKey(key);
                                    try {
                                      const updated = await onToggleInActiveWatchlist(item);
                                      if (updated) {
                                        updateDisplayedItem(item, updated);
                                      }
                                    } finally {
                                      setTogglingKey(null);
                                    }
                                  }}
                                  className={`group/bm flex h-7 w-7 items-center justify-center rounded border transition disabled:opacity-50 ${
                                    inActiveList
                                      ? isWatchlistMode
                                        ? 'border-[#FF7A00] bg-[#FF7A00] text-[#090118] hover:border-[#FF2E54] hover:bg-[#FF2E54] hover:text-white'
                                        : 'border-[#00E5FF] bg-[#00E5FF] text-[#061326] hover:border-[#FF2E54] hover:bg-[#FF2E54] hover:text-white'
                                      : isWatchlistMode
                                        ? 'border-purple-400/45 bg-[#14062B] text-purple-200 hover:border-[#FF7A00] hover:text-[#FF9E44]'
                                        : 'border-purple-400/45 bg-[#14062B] text-purple-200 hover:border-[#00E5FF] hover:text-[#00E5FF]'
                                  }`}
                                >
                                  {isToggling ? (
                                    <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                                  ) : (
                                    <BookmarkActionIcon inList={inActiveList} showMinusOnHover className="h-3.5 w-3.5" />
                                  )}
                                </button>
                              );
                            }
                            const inAnyList = effectiveWatchlistIds.length > 0;
                            return (
                              <button
                                type="button"
                                disabled={Boolean(resolvingKey)}
                                aria-label={t('titleViewer.manageWatchlists')}
                                title={t('titleViewer.manageWatchlists')}
                                onClick={(e) => {
                                  e.stopPropagation();
                                  if (!onOpenWatchlistPicker) return;
                                  if (isWatchlistMode && partialMembershipKeysRef.current.has(key)) {
                                    onOpenWatchlistPicker(item, { resolveMembership: true });
                                  } else {
                                    onOpenWatchlistPicker(item);
                                  }
                                }}
                                className={`flex h-7 w-7 items-center justify-center rounded border transition disabled:opacity-50 ${
                                  inAnyList
                                    ? isWatchlistMode
                                      ? 'border-[#FF7A00] bg-[#FF7A00] text-[#090118] hover:bg-[#FF9E44]'
                                      : 'border-[#00E5FF] bg-[#00E5FF] text-[#061326] hover:bg-[#5CEEFF]'
                                    : isWatchlistMode
                                      ? 'border-purple-400/45 bg-[#14062B] text-purple-200 hover:border-[#FF7A00] hover:text-[#FF9E44]'
                                      : 'border-purple-400/45 bg-[#14062B] text-purple-200 hover:border-[#00E5FF] hover:text-[#00E5FF]'
                                }`}
                              >
                                <BookmarkActionIcon inList={inAnyList} className="h-3.5 w-3.5" />
                              </button>
                            );
                          })()}

                          {onToggleSeen && (
                            <button
                              type="button"
                              disabled={isTogglingSeen || Boolean(resolvingKey)}
                              aria-pressed={isSeen}
                              aria-label={t(isSeen ? 'pick.seen' : 'pick.markSeen')}
                              title={t(isSeen ? 'pick.seen' : 'pick.markSeen')}
                              onClick={async (e) => {
                                e.stopPropagation();
                                setTogglingSeenKey(key);
                                try {
                                  const updated = await onToggleSeen(item, isSeen);
                                  if (updated) {
                                    updateDisplayedItem(item, updated);
                                  }
                                } finally {
                                  setTogglingSeenKey(null);
                                }
                              }}
                              className={`flex h-7 w-7 items-center justify-center rounded border transition disabled:opacity-50 ${
                                isSeen
                                  ? 'border-[#39FF14] bg-[#39FF14] text-[#090118] hover:brightness-110'
                                  : 'border-purple-400/45 bg-[#14062B] text-purple-200 hover:border-[#39FF14] hover:text-[#39FF14]'
                              }`}
                            >
                              {isTogglingSeen ? (
                                <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                              ) : isSeen ? (
                                <Check className="h-3.5 w-3.5" aria-hidden="true" />
                              ) : (
                                <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                              )}
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })}
                    </div>
                  );
                })}
              </div>

              {activeTab === 'catalog' && !isGuest && trimmed.length >= 2 && !tmdbIncluded && (
                <div className="mt-4 flex justify-center">
                  <button
                    type="button"
                    onClick={searchTmdbMore}
                    className="inline-flex items-center gap-1.5 rounded-md border border-[#00E5FF]/60 bg-[#061326] px-3.5 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15"
                  >
                    <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>{t('catalogSearch.searchTmdb')}</span>
                  </button>
                </div>
              )}

              {displayedLoadingMore && (
                <div
                  className={`flex items-center justify-center gap-2 py-3 text-xs font-semibold ${
                    isWatchlistMode ? 'text-[#FF9E44]' : 'text-[#00E5FF]'
                  }`}
                >
                  <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                  <span>{t('catalogSearch.loadingMore')}</span>
                </div>
              )}
            </>
          )}
        </div>

        {showScrollCue && displayedItems.length > 0 && (
          <>
            <div
              aria-hidden="true"
              className="pointer-events-none absolute inset-x-0 bottom-5 h-10 bg-gradient-to-t from-[#120426] via-[#120426]/75 to-transparent"
            />
            <div
              aria-label={t('catalogSearch.scrollForMore')}
              className="flex items-center justify-center pt-1"
            >
              <ChevronDown
                className={`h-5 w-5 animate-bounce ${
                  isWatchlistMode ? 'text-[#FF9E44]' : 'text-[#00E5FF]'
                }`}
                aria-hidden="true"
              />
            </div>
          </>
        )}
      </div>
    </Modal>

    {filterModalOpen && filter && onFilterChange && onFilterReset && (
      <Modal
        titleId="catalog-filter-modal-title"
        onClose={() => setFilterModalOpen(false)}
        closeDisabled={closeDisabled}
        panelClassName="neo-panel-purple w-full max-w-3xl border-[#D946EF]/70 !p-0 overflow-hidden"
        wrapperClassName="w-full max-w-3xl"
      >
        <div className="flex items-center justify-between gap-3 border-b border-purple-500/35 px-3.5 py-3 sm:px-5">
          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={() => setFilterModalOpen(false)}
              aria-label={t('common.back')}
              className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-purple-400/35 bg-[#090118]/90 text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-[#00E5FF] sm:hidden"
            >
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            </button>
            <SlidersHorizontal className="hidden h-4 w-4 text-[#D946EF] sm:block" aria-hidden="true" />
            <h3 id="catalog-filter-modal-title" className="text-base font-extrabold text-white">
              {t('catalogSearch.filtersModalTitle')}
            </h3>
          </div>
          <div className="flex items-center gap-2">
            {activeFilterCount > 0 && (
              <button
                type="button"
                onClick={onFilterReset}
                className="rounded border border-[#FF2E54]/60 bg-[#FF2E54]/10 px-2.5 py-1 text-xs font-bold text-[#FF6B8A] transition hover:bg-[#FF2E54] hover:text-white"
              >
                {t('filter.reset')}
              </button>
            )}
            <button
              type="button"
              onClick={() => setFilterModalOpen(false)}
              aria-label="Close"
              className="hidden sm:inline-flex rounded-md border border-purple-400/30 p-1.5 text-purple-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54]"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        </div>
        <div className="scrollbar-none min-h-0 flex-1 overflow-y-auto p-3.5 sm:max-h-[70dvh] sm:p-5">
          <FilterControls
            metadata={metadata}
            filter={filter}
            flavor={flavor}
            isGuest={isGuest}
            effectiveWatchRegion={effectiveWatchRegion}
            subscriptionCount={subscriptionCount}
            onOpenWatchSettings={onOpenWatchSettings}
            onChange={onFilterChange}
          />
        </div>
        <div className="flex items-center justify-end border-t border-purple-500/30 bg-[#090118]/75 px-3.5 py-2.5 sm:px-5">
          <button
            type="button"
            onClick={() => setFilterModalOpen(false)}
            className="rounded border-2 border-[#39FF14] bg-[#39FF14]/15 px-4 py-1.5 text-xs font-extrabold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118]"
          >
            {t('common.done')}
          </button>
        </div>
      </Modal>
    )}
    </>
  );
});
