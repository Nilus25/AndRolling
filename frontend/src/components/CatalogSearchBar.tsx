import { memo, useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { BookmarkPlus, Check, Clock, Eye, Film, LayoutGrid, Loader2, Search, Sparkles, Star, Tv, X } from 'lucide-react';
import { BookmarkActionIcon } from './ui/BookmarkActionIcon';
import {
  clearCatalogBrowseCache,
  prefetchCatalogBrowse,
  useCatalogSearch,
} from '../hooks/useCatalogSearch';
import { useI18n } from '../i18n';
import { telemetry } from '../telemetry';
import type { CatalogSearchItemResponse, WatchlistResponse } from '../types/api';
import { formatRuntime } from '../utils/formatters';
import { handleMiddleClickNewTab, preventMiddleClickScroll } from '../utils/titleLink';
import { buildTmdbImageUrl } from '../utils/tmdb';
import type { ApiClient } from '../api/client';

interface CatalogSearchBarProps {
  isGuest: boolean;
  resolvingKey: string | null;
  selectedOwnedWatchlist?: WatchlistResponse | null;
  watchlistOverrides?: Record<string, string[]>;
  seenSet?: Set<string>;
  onToggleInActiveWatchlist?: (
    item: CatalogSearchItemResponse,
  ) => Promise<CatalogSearchItemResponse | null>;
  onOpenWatchlistPicker?: (item: CatalogSearchItemResponse) => void;
  onToggleSeen?: (
    item: CatalogSearchItemResponse,
    currentlySeen: boolean,
  ) => Promise<CatalogSearchItemResponse | null>;
  onSelectResult: (item: CatalogSearchItemResponse) => void;
  onOpenModal: (initialQuery: string) => void;
  clearQueryNonce?: number;
  apiClient?: ApiClient;
}

export function getSearchItemKey(item: CatalogSearchItemResponse): string {
  if (item.mediaId) return `local:${item.mediaId}`;
  return `tmdb:${item.mediaType}:${item.tmdbId ?? item.title}`;
}

export const CatalogSearchBar = memo(function CatalogSearchBar({
  isGuest,
  resolvingKey,
  selectedOwnedWatchlist = null,
  watchlistOverrides,
  seenSet,
  onToggleInActiveWatchlist,
  onOpenWatchlistPicker,
  onToggleSeen,
  onSelectResult,
  onOpenModal,
  clearQueryNonce = 0,
  apiClient,
}: CatalogSearchBarProps) {
  const { t } = useI18n();
  const { query, setQuery, items, updateItem, loading, error, clear } = useCatalogSearch({
    limit: 10,
    apiClient,
  });
  const [open, setOpen] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const [togglingKey, setTogglingKey] = useState<string | null>(null);
  const [togglingSeenKey, setTogglingSeenKey] = useState<string | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const lastClearNonceRef = useRef(clearQueryNonce);

  useEffect(() => {
    if (clearQueryNonce !== lastClearNonceRef.current) {
      lastClearNonceRef.current = clearQueryNonce;
      clear();
      setOpen(false);
    }
  }, [clear, clearQueryNonce]);

  const trimmed = query.trim();
  const showDropdown = open && trimmed.length >= 2;

  useEffect(() => {
    if (apiClient) return;
    clearCatalogBrowseCache();
    void prefetchCatalogBrowse('all', 24);
  }, [apiClient, isGuest]);

  useEffect(() => {
    setActiveIndex(-1);
  }, [items, trimmed]);

  useEffect(() => {
    if (!showDropdown) return;
    const handleOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [showDropdown]);

  const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (!showDropdown) {
      if (event.key === 'ArrowDown' && items.length > 0) {
        setOpen(true);
        setActiveIndex(0);
        event.preventDefault();
      }
      return;
    }
    if (event.key === 'Escape') {
      setOpen(false);
      return;
    }
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      setActiveIndex((prev) => (items.length === 0 ? -1 : (prev + 1) % items.length));
      return;
    }
    if (event.key === 'ArrowUp') {
      event.preventDefault();
      setActiveIndex((prev) => (items.length === 0 ? -1 : prev <= 0 ? items.length - 1 : prev - 1));
      return;
    }
    if (event.key === 'Enter' && activeIndex >= 0 && activeIndex < items.length) {
      event.preventDefault();
      setOpen(false);
      onSelectResult(items[activeIndex]);
    }
  };

  return (
    <div ref={containerRef} className="relative z-30">
      <div className="rounded-lg border-2 border-[#00E5FF]/60 bg-[#0D0620]/95 p-2.5 shadow-[0_0_18px_rgba(0,229,255,0.16)] backdrop-blur-md">
        <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
          <div className="relative flex-1">
            {loading ? (
              <>
                <Loader2
                  className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 animate-spin text-[#00E5FF]"
                  aria-hidden="true"
                />
                <span role="status" className="sr-only">
                  {t('common.loading')}
                </span>
              </>
            ) : (
              <Search
                className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#00E5FF]"
                aria-hidden="true"
              />
            )}
            <input
              type="text"
              role="searchbox"
              value={query}
              onFocus={() => setOpen(true)}
              onChange={(e) => {
                setQuery(e.target.value);
                setOpen(true);
              }}
              onKeyDown={handleKeyDown}
              placeholder={isGuest ? t('catalogSearch.guestPlaceholder') : t('catalogSearch.placeholder')}
              aria-label={isGuest ? t('catalogSearch.guestPlaceholder') : t('catalogSearch.placeholder')}
              aria-expanded={showDropdown}
              aria-autocomplete="list"
              className="w-full rounded-md border border-[#00E5FF]/40 bg-[#070214] py-2 pl-9 pr-9 text-sm text-white placeholder:text-purple-300/50 focus:border-[#00E5FF] focus:outline-none focus:ring-1 focus:ring-[#00E5FF]/60"
            />
            {query && (
              <button
                type="button"
                aria-label="Clear search"
                onClick={() => {
                  clear();
                  setOpen(false);
                }}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-0.5 text-purple-300/70 transition hover:text-white"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            )}
          </div>

          <button
            type="button"
            onClick={() => {
              setOpen(false);
              telemetry.trackEvent('title_action', { action: 'catalog_search_open', surface: 'top_bar' });
              onOpenModal(trimmed);
            }}
            className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-md border-2 border-[#D946EF]/70 bg-[#1B0633] px-3.5 py-2 text-xs font-extrabold text-[#F5D0FE] transition hover:border-[#FF1E8A] hover:bg-[#FF1E8A]/20 hover:text-white"
          >
            <LayoutGrid className="h-3.5 w-3.5 text-[#FF1E8A]" aria-hidden="true" />
            <span>{t('catalogSearch.openModal')}</span>
          </button>
        </div>
      </div>

      {showDropdown && (
        <div
          role="listbox"
          aria-label={t('catalogSearch.modalTitle')}
          className="scrollbar-none absolute left-0 right-0 mt-1.5 max-h-[65vh] overflow-y-auto rounded-lg border-2 border-[#00E5FF]/70 bg-[#0B041C]/98 p-2 shadow-[0_12px_36px_rgba(0,0,0,0.85)] backdrop-blur-md"
        >
          {loading && items.length === 0 && (
            <div className="flex items-center justify-center gap-2 py-6 text-xs font-semibold text-[#00E5FF]">
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              <span>{t('common.loading')}</span>
            </div>
          )}

          {error && (
            <p className="px-3 py-3 text-xs font-semibold text-[#FF2E54]">{error}</p>
          )}

          {!loading && !error && items.length === 0 && (
            <p className="px-3 py-4 text-center text-xs text-purple-200/75">
              {t('catalogSearch.empty')}
            </p>
          )}

          <div className={`space-y-1 transition-opacity ${loading && items.length > 0 ? 'opacity-60' : ''}`}>
            {items.map((item, idx) => {
              const key = getSearchItemKey(item);
              const posterUrl = buildTmdbImageUrl(item.posterPath, 'w92');
              const isResolving = resolvingKey === key;
              const isToggling = togglingKey === key;
              const isTogglingSeen = togglingSeenKey === key;
              const isTv = item.mediaType === 'TV Series' || item.mediaType === 'TV Mini Series';
              const active = idx === activeIndex;
              const effectiveWatchlistIds =
                (item.mediaId && watchlistOverrides?.[item.mediaId]) ??
                item.inOwnedWatchlistIds;
              const inActiveList =
                Boolean(selectedOwnedWatchlist) &&
                effectiveWatchlistIds.includes(selectedOwnedWatchlist!.id);
              const isSeen = Boolean(item.mediaId && seenSet?.has(item.mediaId));
              return (
                <div
                  key={key}
                  onMouseEnter={() => setActiveIndex(idx)}
                  className={`flex w-full items-center gap-2 rounded-md border px-2.5 py-2 transition ${
                    active
                      ? 'border-[#00E5FF] bg-[#00E5FF]/12'
                      : 'border-transparent hover:border-[#00E5FF]/50 hover:bg-[#170933]'
                  }`}
                >
                  <button
                    type="button"
                    role="option"
                    aria-selected={active}
                    disabled={Boolean(resolvingKey)}
                    onMouseDown={preventMiddleClickScroll}
                    onAuxClick={(e) =>
                      handleMiddleClickNewTab(
                        e,
                        { mediaId: item.mediaId, title: item.title, releaseYear: item.releaseYear, tmdbId: item.tmdbId, mediaType: item.mediaType },
                        isGuest,
                      )
                    }
                    onClick={() => {
                      setOpen(false);
                      onSelectResult(item);
                    }}
                    className="flex min-w-0 flex-1 items-center gap-3 text-left disabled:opacity-60"
                  >
                    {posterUrl ? (
                      <img
                        src={posterUrl}
                        alt={item.title}
                        loading="lazy"
                        className="h-12 w-8 shrink-0 rounded border border-purple-400/30 object-cover"
                      />
                    ) : (
                      <div className="flex h-12 w-8 shrink-0 items-center justify-center rounded border border-purple-400/30 bg-[#14062B] text-purple-300/60">
                        {isTv ? <Tv className="h-4 w-4" /> : <Film className="h-4 w-4" />}
                      </div>
                    )}

                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-2">
                        <span className="truncate text-sm font-bold text-white">{item.title}</span>
                        {item.releaseYear && (
                          <span className="shrink-0 text-xs font-semibold text-purple-200/70">
                            ({item.releaseYear})
                          </span>
                        )}
                      </div>
                      {item.originalTitle && item.originalTitle !== item.title && (
                        <p className="truncate text-[11px] italic text-purple-200/65">
                          {item.originalTitle}
                        </p>
                      )}
                      <div className="mt-0.5 flex flex-wrap items-center gap-2 text-[11px] text-purple-200/80">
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
                            className="inline-flex items-center gap-0.5 rounded bg-[#9B6BFF] px-1.5 py-0 text-[10px] font-extrabold text-[#090118]"
                          >
                            <Star className="h-2.5 w-2.5 fill-[#090118]" aria-hidden="true" />
                            {item.userRating.toFixed(1)}
                          </span>
                        )}
                        {item.director && (
                          <span className="truncate" title={`${t('preview.director')}: ${item.director}`}>
                            {item.director}
                          </span>
                        )}
                        {!item.inLocalCatalog && (
                          <span className="inline-flex items-center gap-0.5 rounded border border-[#00E5FF]/50 bg-[#00E5FF]/10 px-1.5 py-0 text-[10px] font-bold text-[#00E5FF]">
                            <Sparkles className="h-2.5 w-2.5" aria-hidden="true" />
                            {t('catalogSearch.fromTmdb')}
                          </span>
                        )}
                      </div>
                    </div>

                    {isResolving && (
                      <Loader2 className="h-4 w-4 shrink-0 animate-spin text-[#00E5FF]" aria-hidden="true" />
                    )}
                  </button>

                  {!isGuest && ((selectedOwnedWatchlist && onToggleInActiveWatchlist) || onOpenWatchlistPicker || onToggleSeen) && (
                    <div className="flex shrink-0 items-center gap-1.5">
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
                                setOpen(false);
                                onOpenWatchlistPicker(item);
                              }}
                              onClick={async (e) => {
                                e.stopPropagation();
                                setTogglingKey(key);
                                try {
                                  const updated = await onToggleInActiveWatchlist(item);
                                  if (updated) {
                                    updateItem(item, updated);
                                  }
                                } finally {
                                  setTogglingKey(null);
                                }
                              }}
                              className={`group/bm flex h-7 w-7 items-center justify-center rounded border transition disabled:opacity-50 ${
                                inActiveList
                                  ? 'border-[#FF7A00] bg-[#FF7A00] text-[#090118] hover:border-[#FF2E54] hover:bg-[#FF2E54] hover:text-white'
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
                            title={
                              inAnyList
                                ? `${t('titleViewer.manageWatchlists')} · ${t('catalogSearch.inLists', { count: effectiveWatchlistIds.length })}`
                                : t('titleViewer.manageWatchlists')
                            }
                            onClick={(e) => {
                              e.stopPropagation();
                              setOpen(false);
                              onOpenWatchlistPicker?.(item);
                            }}
                            className="flex h-7 w-7 items-center justify-center rounded border border-purple-400/45 bg-[#14062B] text-purple-200 transition hover:border-[#00E5FF] hover:text-[#00E5FF] disabled:opacity-50"
                          >
                            <BookmarkPlus className="h-3.5 w-3.5" aria-hidden="true" />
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
                                updateItem(item, updated);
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
        </div>
      )}
    </div>
  );
});
