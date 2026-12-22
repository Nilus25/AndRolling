import { memo, useCallback, useEffect, useRef } from 'react';
import { useVirtualizer } from '@tanstack/react-virtual';
import {
  AlertTriangle,
  ChevronDown,
  Download,
  Heart,
  Layers,
  Link2,
  ListVideo,
  MessageSquare,
  Search,
  X,
} from 'lucide-react';
import { useI18n } from '../i18n';
import type {
  LiveWatchlistOperator,
  MediaItemResponse,
  SortBy,
  SortDirection,
  WatchlistItemResponse,
} from '../types/api';
import {
  PREFETCH_THRESHOLD,
  VIRTUAL_OVERSCAN,
  VIRTUAL_ROW_ESTIMATE_PX,
} from '../utils/constants';
import { useDragScroll } from '../hooks/useDragScroll';
import { useScrollCue } from '../hooks/useScrollCue';
import { ScrollCue } from './ui/ScrollCue';
import { SortDropdown } from './ui/SortDropdown';
import { WatchlistRow } from './WatchlistRow';

interface WatchlistBrowserProps {
  listTitle?: string;
  listOwner?: string;
  isCollaboratorEditor?: boolean;
  liveLinked?: boolean;
  liveOperator?: LiveWatchlistOperator | null;
  unavailableSourceCount?: number;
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
  onOpenRoom?: () => void;
  pendingRoomSuggestionsCount?: number;
  isPublicWatchlist?: boolean;
  likeCount?: number;
  likedByMe?: boolean;
  onToggleLike?: () => Promise<void> | void;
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

export const WatchlistBrowser = memo(function WatchlistBrowser({
  listTitle,
  listOwner,
  isCollaboratorEditor = false,
  liveLinked = false,
  liveOperator = null,
  unavailableSourceCount = 0,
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
  onOpenRoom,
  pendingRoomSuggestionsCount = 0,
  isPublicWatchlist = false,
  likeCount = 0,
  likedByMe = false,
  onToggleLike,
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
  const { t, formatNumber } = useI18n();
  const scrollParentRef = useRef<HTMLDivElement | null>(null);
  const { isDragging, dragHandlers } = useDragScroll(scrollParentRef);
  const { atBottom, updateScrollCue, scheduleScrollCueUpdate } = useScrollCue({
    containerRef: scrollParentRef,
  });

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
    getItemKey: (index) => items[index]?.item.id ?? index,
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

  useEffect(() => {
    updateScrollCue();
  }, [items.length, totalItems, totalSize, listResetKey, updateScrollCue]);

  const showScrollCue = hasMore || !atBottom;
  const liveOperatorLabel =
    liveOperator === 'UNION'
      ? t('library.liveOperatorUnion')
      : liveOperator === 'INTERSECTION'
        ? t('library.liveOperatorIntersection')
        : liveOperator === 'DIFFERENCE'
          ? t('library.liveOperatorDifference')
          : null;

  return (
    <section className="neo-panel-orange p-4 space-y-3">
      <div className="space-y-2 border-b-2 border-[#FF7A00]/40 pb-2.5">
        <div className="flex min-w-0 items-start gap-2">
          <ListVideo className="mt-0.5 h-4 w-4 shrink-0 text-[#FF9E44]" aria-hidden="true" />
          <div className="min-w-0 flex-1">
            <div className="flex items-center justify-between gap-2 font-display text-sm font-bold text-[#FF9E44]">
              <div className="flex min-w-0 items-center gap-1.5">
                <span className="truncate" title={listTitle ?? t('browser.title')}>
                  {listTitle ?? t('browser.title')}
                </span>
                {liveLinked && (
                  <span
                    title={liveOperatorLabel ?? t('library.liveBadge')}
                    className="inline-flex shrink-0 items-center gap-1 rounded border border-[#00E5FF]/55 bg-[#061326] px-1.5 py-0.25 font-sans text-[10px] font-bold text-[#00E5FF]"
                  >
                    <Link2 className="h-2.5 w-2.5" aria-hidden="true" />
                    <span>{t('library.liveBadge')}</span>
                  </span>
                )}
              </div>
              <span
                title={`Loaded ${items.length} of ${totalItems}`}
                className="shrink-0 rounded bg-[#FF7A00] px-2 py-0.5 text-xs font-extrabold text-[#090118]"
              >
                {totalItems}
              </span>
            </div>
            {listOwner && (
              <div className="mt-0.5 flex items-center gap-1.5 min-w-0">
                <p className="truncate text-[11px] font-medium text-orange-200/75">
                  {t('browser.byOwner', { owner: listOwner })}
                </p>
                {isCollaboratorEditor && (
                  <span className="shrink-0 rounded border border-[#39FF14]/50 bg-[#39FF14]/15 px-1.5 py-0.25 text-[10px] font-bold text-[#39FF14]">
                    {t('library.editorBadge')}
                  </span>
                )}
              </div>
            )}
          </div>
        </div>

        <div className="flex items-center justify-between gap-1.5">
          <div className="flex items-center gap-1.5">
            {onOpenRoom && (
              <button
                type="button"
                onClick={onOpenRoom}
                title={
                  pendingRoomSuggestionsCount > 0
                    ? t('browser.openRoomPendingTitle', { count: pendingRoomSuggestionsCount })
                    : t('browser.openRoomTitle')
                }
                aria-label={
                  pendingRoomSuggestionsCount > 0
                    ? t('browser.openRoomPendingTitle', { count: pendingRoomSuggestionsCount })
                    : t('browser.openRoomTitle')
                }
                className="inline-flex shrink-0 items-center gap-1 rounded border border-[#FF7A00]/50 bg-[#090118] px-2 py-1 text-[11px] font-bold text-orange-200/90 transition hover:border-[#FF9E44] hover:text-[#FF9E44]"
              >
                <MessageSquare className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                <span>{t('browser.openRoom')}</span>
                {pendingRoomSuggestionsCount > 0 && (
                  <span className="rounded bg-[#39FF14] px-1.5 py-0.25 font-mono text-[10px] font-extrabold text-[#090118]">
                    {pendingRoomSuggestionsCount}
                  </span>
                )}
              </button>
            )}
            {isPublicWatchlist &&
              (isGuest || !onToggleLike ? (
                <span
                  title={t('library.likeGuestHint')}
                  aria-label={t('browser.likesCountLabel', { count: formatNumber(likeCount) })}
                  className="inline-flex shrink-0 items-center gap-1 rounded border border-[#FF7A00]/40 bg-[#090118] px-2 py-1 font-mono text-[11px] font-bold text-orange-200/80"
                >
                  <Heart className="h-3 w-3 text-[#FF9E44]" aria-hidden="true" />
                  <span>{formatNumber(likeCount)}</span>
                </span>
              ) : (
                <button
                  type="button"
                  onClick={() => void onToggleLike()}
                  aria-pressed={likedByMe}
                  aria-label={likedByMe ? t('browser.unlikeListAction') : t('browser.likeListAction')}
                  title={likedByMe ? t('browser.unlikeListAction') : t('browser.likeListAction')}
                  className={`inline-flex shrink-0 items-center gap-1 rounded border px-2 py-1 font-mono text-[11px] font-bold transition ${
                    likedByMe
                      ? 'border-[#FF2A85] bg-[#FF2A85]/20 text-[#FF8DC7]'
                      : 'border-[#FF7A00]/50 bg-[#090118] text-orange-200/90 hover:border-[#FF5CA8] hover:text-[#FF8DC7]'
                  }`}
                >
                  <Heart
                    className={`h-3 w-3 ${likedByMe ? 'fill-[#FF2A85] text-[#FF2A85]' : ''}`}
                    aria-hidden="true"
                  />
                  <span>{formatNumber(likeCount)}</span>
                </button>
              ))}
          </div>
          <SortDropdown
            sortBy={sortBy}
            sortDir={sortDir}
            isGuest={isGuest}
            onChangeSort={onChangeSort}
            showDirectionToggle={true}
            menuAlign="right"
          />
        </div>
      </div>

      {unavailableSourceCount > 0 && (
        <div
          role="status"
          className="flex items-start gap-2 rounded border border-[#FF9E44]/55 bg-[#2A1405]/85 px-2.5 py-2 text-[11px] font-medium text-amber-200"
        >
          <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-[#FF9E44]" aria-hidden="true" />
          <span>
            {unavailableSourceCount === 1
              ? t('library.liveUnavailableBannerOne')
              : t('library.liveUnavailableBannerMany', { count: unavailableSourceCount })}
          </span>
        </div>
      )}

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
          {unavailableSourceCount > 0 && (
        <div
          role="status"
          className="flex items-start gap-2 rounded border border-[#FF9E44]/55 bg-[#2A1405]/85 px-2.5 py-2 text-[11px] font-medium text-amber-200"
        >
          <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-[#FF9E44]" aria-hidden="true" />
          <span>
            {unavailableSourceCount === 1
              ? t('library.liveUnavailableBannerOne')
              : t('library.liveUnavailableBannerMany', { count: unavailableSourceCount })}
          </span>
        </div>
      )}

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

            <ScrollCue
              visible={showScrollCue}
              testId="scroll-fade"
              fadeClassName="pointer-events-none absolute inset-x-0 bottom-0 h-10 bg-gradient-to-t from-[#1E0B07] via-[#1E0B07]/70 to-transparent"
              showIcon={false}
            />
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
