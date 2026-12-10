import { memo, useCallback, useEffect, useRef, useState } from 'react';
import { useVirtualizer } from '@tanstack/react-virtual';
import {
  ArrowDown,
  ArrowUp,
  Check,
  ChevronDown,
  Download,
  Layers,
  ListVideo,
  Search,
  X,
} from 'lucide-react';
import { useI18n } from '../i18n';
import type { TranslationKey } from '../i18n';
import type { MediaItemResponse, SortBy, SortDirection, WatchlistItemResponse } from '../types/api';
import {
  PREFETCH_THRESHOLD,
  VIRTUAL_OVERSCAN,
  VIRTUAL_ROW_ESTIMATE_PX,
} from '../utils/constants';
import { useDragScroll } from '../hooks/useDragScroll';
import { WatchlistRow } from './WatchlistRow';

interface WatchlistBrowserProps {
  listTitle?: string;
  listOwner?: string;
  items: WatchlistItemResponse[];
  totalItems: number;
  hasMore: boolean;
  loading: boolean;
  loadingMore: boolean;
  sortBy: SortBy;
  sortDir: SortDirection;
  quickSearch: string;
  listResetKey: string;
  isGuest?: boolean;
  onExportCsv?: () => Promise<void> | void;
  exporting?: boolean;
  onSaveFilteredSlice?: () => void;
  onQuickSearchChange: (next: string) => void;
  onChangeSort: (nextSortBy: SortBy, nextSortDir: SortDirection) => void;
  onLoadMore: () => void;
  onToggleSeen: (imdbId: string, currentlySeen: boolean) => Promise<void>;
  onToggleProgress?: (mediaId: string, currentlyInProgress: boolean) => Promise<void>;
  onOpenReview?: (item: MediaItemResponse) => void;
  onOpenDetails?: (item: MediaItemResponse) => void;
  onRemoveItem?: (item: MediaItemResponse) => Promise<void> | void;
  onBookmarkItem?: (item: MediaItemResponse) => void;
  watchlistOverrides?: Record<string, string[]>;
}

const SORT_OPTIONS: { value: SortBy; labelKey: TranslationKey; defaultDir: SortDirection; authOnly?: boolean }[] = [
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

export const WatchlistBrowser = memo(function WatchlistBrowser({
  listTitle,
  listOwner,
  items,
  totalItems,
  hasMore,
  loading,
  loadingMore,
  sortBy,
  sortDir,
  quickSearch,
  listResetKey,
  isGuest = false,
  onExportCsv,
  exporting = false,
  onSaveFilteredSlice,
  onQuickSearchChange,
  onChangeSort,
  onLoadMore,
  onToggleSeen,
  onToggleProgress,
  onOpenReview,
  onOpenDetails,
  onRemoveItem,
  onBookmarkItem,
  watchlistOverrides,
}: WatchlistBrowserProps) {
  const { t } = useI18n();
  const [sortMenuOpen, setSortMenuOpen] = useState(false);
  const [atBottom, setAtBottom] = useState(false);
  const menuRef = useRef<HTMLDivElement | null>(null);
  const scrollParentRef = useRef<HTMLDivElement | null>(null);
  const optionRefs = useRef<(HTMLButtonElement | null)[]>([]);
  const scrollCueRafRef = useRef<number | null>(null);
  const { isDragging, dragHandlers } = useDragScroll(scrollParentRef);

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
            : { width: 310, height: 420 },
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
    count: items.length,
    getScrollElement: () => scrollParentRef.current,
    estimateSize: () => VIRTUAL_ROW_ESTIMATE_PX,
    gap: 8,
    overscan: VIRTUAL_OVERSCAN,
    initialRect: { width: 310, height: 420 },
    observeElementRect,
    getItemKey: (index) => items[index]?.item.imdbId ?? index,
  });

  const virtualRows = rowVirtualizer.getVirtualItems();
  const totalSize = rowVirtualizer.getTotalSize();

  useEffect(() => {
    if (!hasMore || loading || loadingMore || virtualRows.length === 0) {
      return;
    }
    const lastVirtual = virtualRows[virtualRows.length - 1];
    if (lastVirtual.index >= items.length - PREFETCH_THRESHOLD) {
      onLoadMore();
    }
  }, [virtualRows, items.length, hasMore, loading, loadingMore, onLoadMore]);

  useEffect(() => {
    if (scrollParentRef.current) {
      scrollParentRef.current.scrollTop = 0;
    }
  }, [listResetKey]);

  const updateScrollCue = useCallback(() => {
    const el = scrollParentRef.current;
    if (!el) return;
    const isNearBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 8;
    setAtBottom((prev) => (prev === isNearBottom ? prev : isNearBottom));
  }, []);

  const scheduleScrollCueUpdate = useCallback(() => {
    if (scrollCueRafRef.current !== null) return;
    scrollCueRafRef.current = requestAnimationFrame(() => {
      scrollCueRafRef.current = null;
      updateScrollCue();
    });
  }, [updateScrollCue]);

  useEffect(() => {
    return () => {
      if (scrollCueRafRef.current !== null) {
        cancelAnimationFrame(scrollCueRafRef.current);
        scrollCueRafRef.current = null;
      }
    };
  }, []);

  useEffect(() => {
    updateScrollCue();
  }, [items.length, totalItems, totalSize, listResetKey, updateScrollCue]);

  useEffect(() => {
    const el = scrollParentRef.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(() => {
      updateScrollCue();
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, [updateScrollCue]);

  useEffect(() => {
    if (!sortMenuOpen) return;
    const handleOutside = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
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

  const sortOptions = isGuest
    ? SORT_OPTIONS.filter((opt) => !opt.authOnly)
    : SORT_OPTIONS;
  const activeSortOption = sortOptions.find((o) => o.value === sortBy);
  const activeSortLabel = activeSortOption ? t(activeSortOption.labelKey) : t('browser.sortDefault');
  const showScrollCue = hasMore || !atBottom;

  return (
    <section className="neo-panel-orange p-4 space-y-3">
      <div className="flex items-center justify-between gap-2 border-b-2 border-[#FF7A00]/40 pb-2.5">
        <div className="flex min-w-0 items-center gap-2">
          <ListVideo className="h-4 w-4 shrink-0 text-[#FF9E44]" aria-hidden="true" />
          <div className="min-w-0">
            <div className="flex items-center gap-2 font-display text-sm font-bold text-[#FF9E44]">
              <span className="truncate" title={listTitle ?? t('browser.title')}>
                {listTitle ?? t('browser.title')}
              </span>
              <span
                title={`Loaded ${items.length} of ${totalItems}`}
                className="shrink-0 rounded bg-[#FF7A00] px-2 py-0.5 text-xs font-extrabold text-[#090118]"
              >
                {totalItems}
              </span>
            </div>
            {listOwner && (
              <p className="truncate text-[11px] font-medium text-orange-200/75">
                {t('browser.byOwner', { owner: listOwner })}
              </p>
            )}
          </div>
        </div>

        <div className="flex items-center gap-1.5">
          <div ref={menuRef} className="relative flex items-center gap-1">
            {sortBy !== 'DEFAULT' && (
              <button
                type="button"
                aria-label={sortDir === 'ASC' ? 'Sort ascending, switch to descending' : 'Sort descending, switch to ascending'}
                title={sortDir === 'ASC' ? 'Ascending (click to flip)' : 'Descending (click to flip)'}
                onClick={() => onChangeSort(sortBy, sortDir === 'ASC' ? 'DESC' : 'ASC')}
                className="inline-flex items-center justify-center rounded border border-[#FF7A00]/60 bg-[#090118] p-1 text-[#FFE600] transition hover:border-[#39FF14] hover:text-[#39FF14]"
              >
                {sortDir === 'ASC' ? (
                  <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
                ) : (
                  <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
                )}
              </button>
            )}

            <button
              type="button"
              aria-haspopup="listbox"
              aria-expanded={sortMenuOpen}
              title={`Sort: ${activeSortLabel}`}
              onClick={() => setSortMenuOpen((v) => !v)}
              className={`inline-flex min-h-[34px] shrink-0 items-center gap-1 whitespace-nowrap rounded border px-2.5 py-1.5 text-[11px] font-bold transition sm:min-h-0 sm:px-2 sm:py-1 ${
                sortBy !== 'DEFAULT'
                  ? 'border-[#FFE600]/70 bg-[#FF7A00]/20 text-[#FFE600]'
                  : 'border-[#FF7A00]/45 bg-[#090118] text-orange-200/85 hover:border-[#FF9E44] hover:text-[#FF9E44]'
              }`}
            >
              <span>{t('browser.sortLabel')}</span>
              <ChevronDown className="h-3 w-3 shrink-0" aria-hidden="true" />
            </button>

            {sortMenuOpen && (
              <div
                role="listbox"
                aria-label="Sort watchlist items"
                className="absolute right-0 top-full z-20 mt-1.5 w-44 rounded border-2 border-[#FF7A00] bg-[#090118] p-1 shadow-[0_8px_24px_rgba(0,0,0,0.75)]"
              >
                {sortOptions.map((opt, idx) => {
                  const selected = sortBy === opt.value;
                  return (
                    <button
                      key={opt.value}
                      ref={(el) => {
                        optionRefs.current[idx] = el;
                      }}
                      type="button"
                      role="option"
                      aria-selected={selected}
                      onKeyDown={(e) => {
                        if (e.key === 'ArrowDown') {
                          e.preventDefault();
                          optionRefs.current[(idx + 1) % sortOptions.length]?.focus();
                        } else if (e.key === 'ArrowUp') {
                          e.preventDefault();
                          optionRefs.current[(idx - 1 + sortOptions.length) % sortOptions.length]?.focus();
                        }
                      }}
                      onClick={() => {
                        onChangeSort(opt.value, opt.defaultDir);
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
      </div>

      <div className="relative">
        <Search className="pointer-events-none absolute left-2.5 top-2 h-3.5 w-3.5 text-[#FF9E44]" aria-hidden="true" />
        <input
          type="text"
          aria-label="Quick search watchlist titles and directors"
          value={quickSearch}
          onChange={(e) => onQuickSearchChange(e.target.value)}
          placeholder={t('browser.searchPlaceholder')}
          className="w-full rounded border border-[#FF7A00]/60 bg-[#090118] pl-8 pr-7 py-1.5 text-xs font-semibold text-white placeholder-orange-200/40 focus:border-[#FF9E44] focus:outline-none"
        />
        {quickSearch && (
          <button
            type="button"
            aria-label="Clear quick search"
            onClick={() => onQuickSearchChange('')}
            className="absolute right-2 top-2 text-orange-200/70 hover:text-white"
          >
            <X className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        )}
      </div>

      {items.length === 0 ? (
        <p className="py-6 text-center text-sm font-semibold text-orange-200/70">
          {loading ? 'Loading watchlist...' : 'No matching titles in this watchlist.'}
        </p>
      ) : (
        <div className="space-y-1.5">
          <div className="relative">
            <div
              ref={scrollParentRef}
              onScroll={scheduleScrollCueUpdate}
              {...dragHandlers}
              className={`scrollbar-none max-h-[58dvh] overflow-y-auto lg:max-h-[420px] ${
                isDragging ? 'cursor-grabbing select-none' : 'cursor-grab'
              }`}
            >
              <div
                style={{
                  height: `${rowVirtualizer.getTotalSize()}px`,
                  width: '100%',
                  position: 'relative',
                }}
              >
                {virtualRows.map((virtualRow) => {
                  const row = items[virtualRow.index];
                  if (!row) return null;
                  const effectiveOwnedIds = !isGuest
                    ? (watchlistOverrides?.[row.item.id] ?? row.inOwnedWatchlistIds)
                    : undefined;
                  const inAnyOwnedWatchlist = Boolean(
                    effectiveOwnedIds && effectiveOwnedIds.length > 0,
                  );
                  return (
                    <div
                      key={row.item.id}
                      ref={rowVirtualizer.measureElement}
                      data-index={virtualRow.index}
                      style={{
                        position: 'absolute',
                        top: 0,
                        left: 0,
                        width: '100%',
                        transform: `translateY(${virtualRow.start}px)`,
                      }}
                    >
                      <WatchlistRow
                        item={row.item}
                        seen={row.seen}
                        inProgress={Boolean(row.inProgress)}
                        matchedOffers={row.matchedOffers}
                        isGuest={isGuest}
                        onToggleSeen={onToggleSeen}
                        onToggleProgress={onToggleProgress}
                        onOpenReview={onOpenReview}
                        onOpenDetails={onOpenDetails}
                        onRemoveItem={onRemoveItem}
                        onBookmarkItem={onBookmarkItem}
                        inAnyOwnedWatchlist={inAnyOwnedWatchlist}
                      />
                    </div>
                  );
                })}
              </div>
            </div>

            {showScrollCue && (
              <div
                aria-hidden="true"
                data-testid="scroll-fade"
                className="pointer-events-none absolute inset-x-0 bottom-0 h-10 bg-gradient-to-t from-[#1E0B07] via-[#1E0B07]/70 to-transparent"
              />
            )}
          </div>

          {loadingMore ? (
            <p className="py-1 text-center font-mono text-[11px] font-bold text-[#FFE600]">
              {t('browser.loadingMore')}
            </p>
          ) : (
            showScrollCue && (
              <div className="flex items-center justify-center gap-1 pt-0.5 font-mono text-[10px] font-bold text-orange-200/65">
                <ChevronDown className="h-3 w-3 animate-bounce text-[#FF9E44]" aria-hidden="true" />
                <span>
                  {t('browser.scrollForMore', { shown: items.length, total: totalItems })}
                </span>
              </div>
            )
          )}
        </div>
      )}

      {!isGuest && (onExportCsv || onSaveFilteredSlice) && (
        <div className="flex flex-wrap justify-end gap-1.5 border-t border-[#FF7A00]/25 pt-2.5">
          {onSaveFilteredSlice && (
            <button
              type="button"
              disabled={totalItems === 0 || loading}
              onClick={onSaveFilteredSlice}
              title={t('browser.saveFilteredList')}
              aria-label={t('browser.saveFilteredList')}
              className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded border border-[#00E5FF]/50 bg-[#061326] px-2.5 py-1 text-[11px] font-bold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15 disabled:opacity-40 disabled:cursor-not-allowed"
            >
              <Layers className="h-3 w-3 shrink-0" aria-hidden="true" />
              <span>{t('browser.saveFilteredList')}</span>
            </button>
          )}
          {onExportCsv && (
            <button
              type="button"
              disabled={totalItems === 0 || loading || exporting}
              onClick={() => void onExportCsv()}
              title="Export filtered watchlist as CSV"
              aria-label="Export filtered watchlist as CSV"
              className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded border border-[#FF7A00]/45 bg-[#090118] px-2.5 py-1 text-[11px] font-bold text-orange-200/85 transition hover:border-[#FF9E44] hover:text-[#FF9E44] disabled:opacity-40 disabled:cursor-not-allowed"
            >
              <Download className="h-3 w-3 shrink-0" aria-hidden="true" />
              <span>{t('browser.exportCsv')}</span>
            </button>
          )}
        </div>
      )}
    </section>
  );
});
