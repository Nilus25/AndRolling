import { useEffect, useMemo, useRef, useState } from 'react';
import {
  ChevronDown,
  ChevronRight,
  Eye,
  FolderOpen,
  ListVideo,
  Search,
  Star,
  Ticket,
  X,
} from 'lucide-react';
import { useI18n } from '../i18n';
import type { VirtualWatchlistResponse, WatchlistResponse } from '../types/api';
import { buildTagTree, countNodeLists, findTagNodeKeysForList, type TagTreeNode } from '../utils/watchlistTagTree';

export interface WatchlistStats {
  total: number;
  unseenCount: number;
  avgRating: string | null;
  topGenre: string | null;
}

interface WatchlistBarProps {
  watchlists: WatchlistResponse[];
  publicWatchlists: WatchlistResponse[];
  virtualLists?: VirtualWatchlistResponse[];
  selectedWatchlistId: string | null;
  isGuest?: boolean;
  onSelectWatchlist: (id: string | null) => void;
  onOpenLibrary?: () => void;
  onSubscribePublic: (id: string) => Promise<boolean>;
  onUnsubscribe: (id: string) => Promise<boolean>;
  stats: WatchlistStats | null;
}

type SelectorCategoryKey = 'pinned' | 'mine' | 'following' | 'official' | 'virtual';

export function WatchlistBar({
  watchlists,
  publicWatchlists,
  virtualLists = [],
  selectedWatchlistId,
  isGuest = false,
  onSelectWatchlist,
  onOpenLibrary,
  onSubscribePublic,
  onUnsubscribe,
  stats,
}: WatchlistBarProps) {
  const { t, translateGenre, translateWatchlistName, formatNumber } = useI18n();
  const [open, setOpen] = useState(false);
  const [filterQuery, setFilterQuery] = useState('');
  const [expandedCategories, setExpandedCategories] = useState<Set<SelectorCategoryKey>>(
    () => new Set<SelectorCategoryKey>(['pinned']),
  );
  const [expandedTagKeys, setExpandedTagKeys] = useState<Set<string>>(() => new Set());
  const dropdownRef = useRef<HTMLDivElement>(null);
  const searchInputRef = useRef<HTMLInputElement>(null);

  const selected = isGuest
    ? null
    : (watchlists.find((w) => w.id === selectedWatchlistId) ??
      publicWatchlists.find((w) => w.id === selectedWatchlistId) ??
      null);
  const selectedGuestPublic = isGuest
    ? (publicWatchlists.find((w) => w.id === selectedWatchlistId) ?? null)
    : null;
  const selectedVirtual = !isGuest
    ? (virtualLists.find((v) => v.id === selectedWatchlistId) ?? null)
    : null;
  const isSubscribed = selected ? watchlists.some((w) => w.id === selected.id) : false;

  const pinnedLists = useMemo(
    () => [
      ...watchlists.filter((w) => w.pinned),
      ...publicWatchlists.filter(
        (pub) => pub.official && pub.pinned && !watchlists.some((mine) => mine.id === pub.id),
      ),
    ],
    [watchlists, publicWatchlists],
  );
  const ownedLists = useMemo(() => watchlists.filter((w) => w.owned && !w.pinned), [watchlists]);
  const subscribedLists = useMemo(
    () => watchlists.filter((w) => !w.owned && !w.pinned),
    [watchlists],
  );
  const officialPublic = useMemo(
    () =>
      isGuest
        ? publicWatchlists
        : publicWatchlists.filter(
            (pub) => pub.official && !pub.pinned && !watchlists.some((mine) => mine.id === pub.id),
          ),
    [isGuest, publicWatchlists, watchlists],
  );

  const virtualLabel = (kind: VirtualWatchlistResponse['kind']) => {
    if (kind === 'SEEN') return t('watchlist.virtualSeen');
    if (kind === 'IN_PROGRESS') return t('watchlist.virtualInProgress');
    return t('watchlist.virtualReviewed');
  };

  const normalizedQuery = filterQuery.trim().toLowerCase();
  const isFiltering = normalizedQuery.length > 0;

  const matchesList = (list: WatchlistResponse) => {
    if (!normalizedQuery) return true;
    const translated = translateWatchlistName(list.name, list.official).toLowerCase();
    if (translated.includes(normalizedQuery) || list.name.toLowerCase().includes(normalizedQuery)) {
      return true;
    }
    if (list.ownerName.toLowerCase().includes(normalizedQuery)) {
      return true;
    }
    return (list.tags ?? []).some(
      (tag) =>
        tag.label.toLowerCase().includes(normalizedQuery) ||
        tag.slug.toLowerCase().includes(normalizedQuery),
    );
  };

  const filteredPinned = useMemo(
    () => (isFiltering ? pinnedLists.filter(matchesList) : pinnedLists),
    [isFiltering, pinnedLists, normalizedQuery],
  );
  const filteredOwned = useMemo(
    () => (isFiltering ? ownedLists.filter(matchesList) : ownedLists),
    [isFiltering, ownedLists, normalizedQuery],
  );
  const filteredSubscribed = useMemo(
    () => (isFiltering ? subscribedLists.filter(matchesList) : subscribedLists),
    [isFiltering, subscribedLists, normalizedQuery],
  );
  const filteredOfficial = useMemo(
    () => (isFiltering ? officialPublic.filter(matchesList) : officialPublic),
    [isFiltering, officialPublic, normalizedQuery],
  );
  const filteredVirtual = useMemo(() => {
    if (isGuest) return [];
    if (!isFiltering) return virtualLists;
    return virtualLists.filter((v) => virtualLabel(v.kind).toLowerCase().includes(normalizedQuery));
  }, [isGuest, isFiltering, virtualLists, normalizedQuery]);

  const generalLabel = t('library.untagged');
  const ownedTree = useMemo(
    () => buildTagTree(filteredOwned, generalLabel),
    [filteredOwned, generalLabel],
  );
  const subscribedTree = useMemo(
    () => buildTagTree(filteredSubscribed, generalLabel),
    [filteredSubscribed, generalLabel],
  );
  const officialTree = useMemo(
    () => buildTagTree(filteredOfficial, generalLabel),
    [filteredOfficial, generalLabel],
  );

  const openDropdown = () => {
    const nextCategories = new Set<SelectorCategoryKey>(['pinned']);
    const nextTagKeys = new Set<string>();

    if (selectedWatchlistId) {
      if (pinnedLists.some((w) => w.id === selectedWatchlistId)) {
        nextCategories.add('pinned');
      } else if (ownedLists.some((w) => w.id === selectedWatchlistId)) {
        nextCategories.add('mine');
        for (const key of findTagNodeKeysForList(
          buildTagTree(ownedLists, generalLabel),
          selectedWatchlistId,
          'mine',
        )) {
          nextTagKeys.add(key);
        }
      } else if (subscribedLists.some((w) => w.id === selectedWatchlistId)) {
        nextCategories.add('following');
        for (const key of findTagNodeKeysForList(
          buildTagTree(subscribedLists, generalLabel),
          selectedWatchlistId,
          'following',
        )) {
          nextTagKeys.add(key);
        }
      } else if (officialPublic.some((w) => w.id === selectedWatchlistId)) {
        nextCategories.add('official');
        for (const key of findTagNodeKeysForList(
          buildTagTree(officialPublic, generalLabel),
          selectedWatchlistId,
          'official',
        )) {
          nextTagKeys.add(key);
        }
      } else if (!isGuest && virtualLists.some((v) => v.id === selectedWatchlistId)) {
        nextCategories.add('virtual');
      }
    }

    setExpandedCategories(nextCategories);
    setExpandedTagKeys(nextTagKeys);
    setFilterQuery('');
    setOpen(true);
  };

  useEffect(() => {
    if (!open) return;
    const handleMouseDown = (event: MouseEvent) => {
      if (dropdownRef.current && !dropdownRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: globalThis.KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  useEffect(() => {
    if (open) {
      searchInputRef.current?.focus();
    }
  }, [open]);

  const toggleCategory = (key: SelectorCategoryKey) => {
    setExpandedCategories((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  };

  const toggleTagKey = (key: string) => {
    setExpandedTagKeys((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  };

  const handleSelect = (id: string) => {
    onSelectWatchlist(id);
    setOpen(false);
  };

  const activeWatchlist = selected ?? selectedGuestPublic;
  const activeLabel = activeWatchlist
    ? `${translateWatchlistName(activeWatchlist.name, activeWatchlist.official)} (${activeWatchlist.itemCount})`
    : selectedVirtual
      ? `${virtualLabel(selectedVirtual.kind)} (${selectedVirtual.itemCount})`
      : t('watchlist.selectPlaceholder');

  const hasAnyResults =
    filteredPinned.length > 0 ||
    filteredOwned.length > 0 ||
    filteredSubscribed.length > 0 ||
    filteredOfficial.length > 0 ||
    filteredVirtual.length > 0;

  const renderListOption = (w: WatchlistResponse, showOwner: boolean) => {
    const isActive = w.id === selectedWatchlistId;
    const label = showOwner
      ? t('watchlist.sharedItemLabel', {
          name: translateWatchlistName(w.name, w.official),
          owner: w.ownerName,
          count: w.itemCount,
        })
      : `${translateWatchlistName(w.name, w.official)} (${w.itemCount})`;

    return (
      <button
        key={w.id}
        type="button"
        role="option"
        aria-selected={isActive}
        onClick={() => handleSelect(w.id)}
        className={`flex w-full items-center gap-2 rounded px-2 py-1.5 text-left text-xs transition ${
          isActive
            ? 'border border-[#FF1E8A]/60 bg-[#FF1E8A]/20 font-bold text-white'
            : 'border border-transparent text-pink-100 hover:bg-[#FF1E8A]/10 hover:text-white'
        }`}
      >
        <ListVideo className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
        <span className="min-w-0 flex-1 truncate">{label}</span>
      </button>
    );
  };

  const renderTagNode = (
    node: TagTreeNode,
    prefix: string,
    showOwner: boolean,
    depth = 0,
  ) => {
    const fullKey = `${prefix}:${node.key}`;
    const isNodeExpanded = isFiltering || expandedTagKeys.has(fullKey);
    const totalCount = countNodeLists(node);

    return (
      <div key={fullKey} className={depth > 0 ? 'ml-2.5 border-l border-[#FF1E8A]/20 pl-2' : ''}>
        <button
          type="button"
          onClick={() => toggleTagKey(fullKey)}
          aria-expanded={isNodeExpanded}
          className="flex w-full items-center gap-1.5 rounded px-1.5 py-1 text-left text-xs font-bold text-pink-200/90 transition hover:bg-[#FF1E8A]/10 hover:text-white"
        >
          {isNodeExpanded ? (
            <ChevronDown className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
          ) : (
            <ChevronRight className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
          )}
          <span className="truncate lowercase">{node.label}</span>
          <span className="ml-auto text-[10px] font-semibold text-pink-300/60">({totalCount})</span>
        </button>

        {isNodeExpanded && (
          <div className="mt-0.5 space-y-0.5 pl-2">
            {node.children.map((child) => renderTagNode(child, prefix, showOwner, depth + 1))}
            {node.lists.map((w) => renderListOption(w, showOwner))}
          </div>
        )}
      </div>
    );
  };

  const renderTreeCategory = (
    categoryKey: SelectorCategoryKey,
    title: string,
    count: number,
    treeNodes: TagTreeNode[],
    showOwner: boolean,
  ) => {
    if (count === 0) return null;
    const isExpanded = isFiltering || expandedCategories.has(categoryKey);

    return (
      <div key={categoryKey} className="rounded border border-[#FF1E8A]/20 bg-[#14042c]/60">
        <button
          type="button"
          onClick={() => toggleCategory(categoryKey)}
          aria-expanded={isExpanded}
          className="flex w-full items-center gap-1.5 px-2 py-1.5 text-left text-xs font-extrabold uppercase tracking-wide text-[#FF5CA8] transition hover:bg-[#FF1E8A]/10"
        >
          {isExpanded ? (
            <ChevronDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          ) : (
            <ChevronRight className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          )}
          <span className="truncate">{title}</span>
          <span className="ml-auto text-[10px] font-bold text-pink-300/70">({count})</span>
        </button>

        {isExpanded && (
          <div className="space-y-0.5 border-t border-[#FF1E8A]/15 px-1.5 py-1">
            {treeNodes.map((node) => renderTagNode(node, categoryKey, showOwner))}
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="neo-panel-pink p-4 space-y-3">
      <div className="flex items-center justify-between gap-2 border-b border-[#FF1E8A]/35 pb-2.5">
        <div className="flex items-center gap-2 font-display text-sm font-bold text-[#FF5CA8]">
          <Ticket className="h-4 w-4" aria-hidden="true" />
          <span>{t('watchlist.title')}</span>
        </div>

        {onOpenLibrary && (
          <button
            type="button"
            onClick={onOpenLibrary}
            className="inline-flex items-center gap-1.5 rounded border-2 border-[#FF1E8A] bg-[#FF1E8A]/20 px-3 py-1 text-xs font-extrabold text-white transition hover:bg-[#FF1E8A] hover:shadow-[0_0_12px_rgba(255,30,138,0.5)]"
          >
            {isGuest ? (
              <Search className="h-3.5 w-3.5" aria-hidden="true" />
            ) : (
              <FolderOpen className="h-3.5 w-3.5" aria-hidden="true" />
            )}
            <span>{isGuest ? t('library.guestSearchButton') : t('library.openButton')}</span>
          </button>
        )}
      </div>

      <div className="flex flex-wrap gap-2">
        <div ref={dropdownRef} className="relative min-w-[140px] flex-1">
          <button
            type="button"
            aria-label="Active watchlist"
            aria-expanded={open}
            aria-haspopup="listbox"
            onClick={() => (open ? setOpen(false) : openDropdown())}
            className="flex w-full items-center justify-between gap-2 rounded border-2 border-[#FF1E8A]/50 bg-[#090118] px-2.5 py-2 text-left text-xs font-semibold text-white transition hover:border-[#FF1E8A]/80 focus:border-[#FF1E8A] focus:outline-none"
          >
            <span className="flex min-w-0 items-center gap-2">
              {selectedVirtual ? (
                <Eye className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
              ) : activeWatchlist ? (
                <ListVideo className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
              ) : null}
              <span className="truncate">{activeLabel}</span>
            </span>
            <ChevronDown
              className={`h-4 w-4 shrink-0 text-[#FF5CA8] transition-transform ${open ? 'rotate-180' : ''}`}
              aria-hidden="true"
            />
          </button>

          {open && (
            <div
              role="listbox"
              aria-label="Active watchlist options"
              className="absolute left-0 right-0 top-full z-40 mt-1.5 rounded-lg border-2 border-[#FF1E8A]/70 bg-[#090118] shadow-[0_12px_32px_rgba(0,0,0,0.85)]"
            >
              <div className="border-b border-[#FF1E8A]/25 p-2">
                <div className="relative flex items-center">
                  <Search
                    className="pointer-events-none absolute left-2.5 h-3.5 w-3.5 text-[#FF5CA8]"
                    aria-hidden="true"
                  />
                  <input
                    ref={searchInputRef}
                    type="text"
                    value={filterQuery}
                    onChange={(e) => setFilterQuery(e.target.value)}
                    placeholder={t('watchlist.selectorSearchPlaceholder')}
                    aria-label={t('watchlist.selectorSearchPlaceholder')}
                    className="w-full rounded border border-[#FF1E8A]/40 bg-[#14042c] py-1.5 pl-8 pr-7 text-xs text-white placeholder:text-pink-300/50 focus:border-[#FF1E8A] focus:outline-none"
                  />
                  {filterQuery && (
                    <button
                      type="button"
                      onClick={() => setFilterQuery('')}
                      aria-label="Clear filter"
                      className="absolute right-2 text-pink-300/70 hover:text-white"
                    >
                      <X className="h-3.5 w-3.5" aria-hidden="true" />
                    </button>
                  )}
                </div>
              </div>

              <div className="max-h-72 space-y-1.5 overflow-y-auto overscroll-contain p-2">
                {!hasAnyResults ? (
                  <p className="py-4 text-center text-xs text-pink-300/70">
                    {t('watchlist.selectorNoMatches')}
                  </p>
                ) : (
                  <>
                    {filteredPinned.length > 0 && (
                      <div className="rounded border border-[#FF1E8A]/20 bg-[#14042c]/60">
                        <button
                          type="button"
                          onClick={() => toggleCategory('pinned')}
                          aria-expanded={isFiltering || expandedCategories.has('pinned')}
                          className="flex w-full items-center gap-1.5 px-2 py-1.5 text-left text-xs font-extrabold uppercase tracking-wide text-[#FF5CA8] transition hover:bg-[#FF1E8A]/10"
                        >
                          {isFiltering || expandedCategories.has('pinned') ? (
                            <ChevronDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                          ) : (
                            <ChevronRight className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                          )}
                          <span className="truncate">{t('watchlist.pinnedGroup')}</span>
                          <span className="ml-auto text-[10px] font-bold text-pink-300/70">
                            ({filteredPinned.length})
                          </span>
                        </button>
                        {(isFiltering || expandedCategories.has('pinned')) && (
                          <div className="space-y-0.5 border-t border-[#FF1E8A]/15 px-1.5 py-1">
                            {filteredPinned.map((w) => renderListOption(w, !w.owned && !w.official))}
                          </div>
                        )}
                      </div>
                    )}

                    {renderTreeCategory(
                      'mine',
                      t('library.sourceMine'),
                      filteredOwned.length,
                      ownedTree,
                      false,
                    )}

                    {renderTreeCategory(
                      'following',
                      t('watchlist.sharedGroup'),
                      filteredSubscribed.length,
                      subscribedTree,
                      true,
                    )}

                    {renderTreeCategory(
                      'official',
                      t('library.sourceOfficial'),
                      filteredOfficial.length,
                      officialTree,
                      false,
                    )}

                    {!isGuest && filteredVirtual.length > 0 && (
                      <div className="rounded border border-[#FF1E8A]/20 bg-[#14042c]/60">
                        <button
                          type="button"
                          onClick={() => toggleCategory('virtual')}
                          aria-expanded={isFiltering || expandedCategories.has('virtual')}
                          className="flex w-full items-center gap-1.5 px-2 py-1.5 text-left text-xs font-extrabold uppercase tracking-wide text-[#FF5CA8] transition hover:bg-[#FF1E8A]/10"
                        >
                          {isFiltering || expandedCategories.has('virtual') ? (
                            <ChevronDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                          ) : (
                            <ChevronRight className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                          )}
                          <span className="truncate">{t('library.sourceVirtual')}</span>
                          <span className="ml-auto text-[10px] font-bold text-pink-300/70">
                            ({filteredVirtual.length})
                          </span>
                        </button>
                        {(isFiltering || expandedCategories.has('virtual')) && (
                          <div className="space-y-0.5 border-t border-[#FF1E8A]/15 px-1.5 py-1">
                            {filteredVirtual.map((v) => {
                              const isActive = v.id === selectedWatchlistId;
                              return (
                                <button
                                  key={v.id}
                                  type="button"
                                  role="option"
                                  aria-selected={isActive}
                                  onClick={() => handleSelect(v.id)}
                                  className={`flex w-full items-center gap-2 rounded px-2 py-1.5 text-left text-xs transition ${
                                    isActive
                                      ? 'border border-[#FF1E8A]/60 bg-[#FF1E8A]/20 font-bold text-white'
                                      : 'border border-transparent text-pink-100 hover:bg-[#FF1E8A]/10 hover:text-white'
                                  }`}
                                >
                                  <Eye
                                    className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]"
                                    aria-hidden="true"
                                  />
                                  <span className="min-w-0 flex-1 truncate">
                                    {virtualLabel(v.kind)} ({v.itemCount})
                                  </span>
                                </button>
                              );
                            })}
                          </div>
                        )}
                      </div>
                    )}
                  </>
                )}
              </div>
            </div>
          )}
        </div>

        {!isGuest && selected && !selected.owned && !selected.official && (
          <div className="hidden lg:flex items-center">
            {isSubscribed ? (
              <button
                type="button"
                onClick={() => void onUnsubscribe(selected.id)}
                title="Unfollow watchlist"
                className="rounded border-2 border-purple-500/60 bg-[#090118] px-2.5 py-2 text-[11px] font-bold text-purple-200 hover:border-[#FF2E54] hover:text-[#FF2E54]"
              >
                {t('watchlist.unfollow')}
              </button>
            ) : (
              <button
                type="button"
                onClick={() => void onSubscribePublic(selected.id)}
                title="Follow public watchlist"
                className="rounded border-2 border-[#FF1E8A] bg-[#FF1E8A]/15 px-2.5 py-2 text-[11px] font-bold text-[#FF5CA8] transition hover:bg-[#FF1E8A] hover:text-white"
              >
                {t('watchlist.follow')}
              </button>
            )}
          </div>
        )}
      </div>

      {stats && (
        <div className="grid grid-cols-3 gap-2 border-t border-[#FF1E8A]/25 pt-3 text-xs">
          <div className="rounded border border-[#FF1E8A]/35 bg-[#090118]/80 p-2">
            <p className="text-[10px] uppercase tracking-wider text-pink-300/70">{t('watchlist.matching')}</p>
            <p className="font-display text-base font-extrabold text-[#FF5CA8]">{formatNumber(stats.total)}</p>
          </div>
          <div className="rounded border border-[#FF1E8A]/35 bg-[#090118]/80 p-2">
            <p className="text-[10px] uppercase tracking-wider text-pink-300/70">{t('watchlist.avgRating')}</p>
            <p className="inline-flex items-center gap-1 font-display text-base font-extrabold text-[#FFE600]">
              {stats.avgRating !== null && (
                <Star className="h-3.5 w-3.5 fill-[#FFE600]" aria-hidden="true" />
              )}
              <span>{stats.avgRating ?? '—'}</span>
            </p>
          </div>
          <div className="rounded border border-[#FF1E8A]/35 bg-[#090118]/80 p-2">
            <p className="text-[10px] uppercase tracking-wider text-pink-300/70">{t('watchlist.top')}</p>
            <p className="truncate font-display text-xs font-bold text-white pt-1">
              {stats.topGenre ? translateGenre(stats.topGenre) : '—'}
            </p>
          </div>
        </div>
      )}
    </div>
  );
}
