import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ChevronDown,
  ChevronRight,
  Eye,
  ListVideo,
  Search,
  X,
} from 'lucide-react';
import { useI18n } from '../i18n';
import { useScrollCue } from '../hooks/useScrollCue';
import type { VirtualWatchlistResponse, WatchlistResponse } from '../types/api';
import { EMPTY_VIRTUAL_LISTS } from '../utils/constants';
import {
  buildTagTree,
  countNodeLists,
  findTagNodeKeysForList,
  type TagTreeNode,
} from '../utils/watchlistTagTree';
import { ScrollCue } from './ui/ScrollCue';

type SelectorCategoryKey = 'pinned' | 'mine' | 'sharedWithMe' | 'following' | 'official' | 'virtual';

type AccentTheme = 'pink' | 'orange';

const THEME_CLASSES: Record<
  AccentTheme,
  {
    trigger: string;
    icon: string;
    popover: string;
    searchDivider: string;
    searchInput: string;
    clearButton: string;
    emptyText: string;
    categoryCard: string;
    categoryButton: string;
    categoryCount: string;
    categoryBody: string;
    tagIndent: string;
    tagButton: string;
    tagCount: string;
    optionActive: string;
    optionIdle: string;
  }
> = {
  pink: {
    trigger:
      'border-2 border-[#FF1E8A]/50 bg-[#090118] py-2 hover:border-[#FF1E8A]/80 focus:border-[#FF1E8A]',
    icon: 'text-[#FF5CA8]',
    popover: 'border-2 border-[#FF1E8A]/70 bg-[#090118]',
    searchDivider: 'border-[#FF1E8A]/25',
    searchInput:
      'border-[#FF1E8A]/40 bg-[#14042c] placeholder:text-pink-300/50 focus:border-[#FF1E8A]',
    clearButton: 'text-pink-300/70 hover:text-white',
    emptyText: 'text-pink-300/70',
    categoryCard: 'border-[#FF1E8A]/20 bg-[#14042c]/60',
    categoryButton: 'text-[#FF5CA8] hover:bg-[#FF1E8A]/10',
    categoryCount: 'text-pink-300/70',
    categoryBody: 'border-[#FF1E8A]/15',
    tagIndent: 'border-[#FF1E8A]/20',
    tagButton: 'text-pink-200/90 hover:bg-[#FF1E8A]/10 hover:text-white',
    tagCount: 'text-pink-300/60',
    optionActive: 'border-[#FF1E8A]/60 bg-[#FF1E8A]/20 font-bold text-white',
    optionIdle: 'border-transparent text-pink-100 hover:bg-[#FF1E8A]/10 hover:text-white',
  },
  orange: {
    trigger:
      'border border-[#FF7A00]/55 bg-[#070214] py-1.5 hover:border-[#FF7A00] focus:border-[#FF7A00]',
    icon: 'text-[#FF9E44]',
    popover: 'border-2 border-[#FF7A00]/70 bg-[#090118]',
    searchDivider: 'border-[#FF7A00]/25',
    searchInput:
      'border-[#FF7A00]/45 bg-[#14062B] placeholder:text-orange-200/50 focus:border-[#FF7A00]',
    clearButton: 'text-orange-200/70 hover:text-white',
    emptyText: 'text-orange-200/70',
    categoryCard: 'border-[#FF7A00]/25 bg-[#14062B]/70',
    categoryButton: 'text-[#FF9E44] hover:bg-[#FF7A00]/10',
    categoryCount: 'text-orange-200/70',
    categoryBody: 'border-[#FF7A00]/15',
    tagIndent: 'border-[#FF7A00]/25',
    tagButton: 'text-orange-100/90 hover:bg-[#FF7A00]/10 hover:text-white',
    tagCount: 'text-orange-200/60',
    optionActive: 'border-[#FF7A00]/70 bg-[#FF7A00]/20 font-bold text-white',
    optionIdle: 'border-transparent text-orange-100 hover:bg-[#FF7A00]/10 hover:text-white',
  },
};

export interface WatchlistTreeSelectorProps {
  watchlists: WatchlistResponse[];
  publicWatchlists: WatchlistResponse[];
  virtualLists?: VirtualWatchlistResponse[];
  selectedWatchlistId: string | null;
  isGuest?: boolean;
  onSelectWatchlist: (id: string) => void;
  ariaLabel?: string;
  listboxAriaLabel?: string;
  placeholder?: string;
  disabled?: boolean;
  accent?: AccentTheme;
  className?: string;
  id?: string;
}

export function WatchlistTreeSelector({
  watchlists,
  publicWatchlists,
  virtualLists = EMPTY_VIRTUAL_LISTS,
  selectedWatchlistId,
  isGuest = false,
  onSelectWatchlist,
  ariaLabel = 'Active watchlist',
  listboxAriaLabel = 'Active watchlist options',
  placeholder,
  disabled = false,
  accent = 'pink',
  className = 'relative min-w-[140px] flex-1',
  id,
}: WatchlistTreeSelectorProps) {
  const { t, translateWatchlistName } = useI18n();
  const virtualLabel = useCallback(
    (kind: VirtualWatchlistResponse['kind']) => {
      if (kind === 'SEEN') return t('watchlist.virtualSeen');
      if (kind === 'IN_PROGRESS') return t('watchlist.virtualInProgress');
      return t('watchlist.virtualReviewed');
    },
    [t],
  );
  const theme = THEME_CLASSES[accent];

  const [open, setOpen] = useState(false);
  const [filterQuery, setFilterQuery] = useState('');
  const [expandedCategories, setExpandedCategories] = useState<Set<SelectorCategoryKey>>(
    () => new Set(['pinned', 'mine']),
  );
  const [expandedTagKeys, setExpandedTagKeys] = useState<Set<string>>(() => new Set());
  const dropdownRef = useRef<HTMLDivElement | null>(null);
  const searchInputRef = useRef<HTMLInputElement | null>(null);
  const listScrollRef = useRef<HTMLDivElement | null>(null);

  const pinnedLists = useMemo(
    () =>
      isGuest
        ? []
        : [
            ...watchlists.filter((w) => w.pinned),
            ...publicWatchlists.filter(
              (pub) => pub.official && pub.pinned && !watchlists.some((mine) => mine.id === pub.id),
            ),
          ],
    [isGuest, watchlists, publicWatchlists],
  );
  const ownedLists = useMemo(
    () => (isGuest ? [] : watchlists.filter((w) => w.owned)),
    [isGuest, watchlists],
  );
  const sharedWithMeLists = useMemo(
    () =>
      isGuest
        ? []
        : watchlists.filter((w) => !w.owned && (Boolean(w.directlyShared) || w.visibility === 'FRIENDS')),
    [isGuest, watchlists],
  );
  const subscribedLists = useMemo(
    () =>
      isGuest
        ? []
        : watchlists.filter((w) => !w.owned && !w.directlyShared && w.visibility !== 'FRIENDS'),
    [isGuest, watchlists],
  );
  const officialPublic = useMemo(
    () => (isGuest ? publicWatchlists : publicWatchlists.filter((pub) => pub.official)),
    [isGuest, publicWatchlists],
  );
  const availableVirtualLists = useMemo(
    () => (isGuest ? [] : virtualLists),
    [isGuest, virtualLists],
  );

  const selected = useMemo(
    () =>
      isGuest
        ? null
        : (watchlists.find((w) => w.id === selectedWatchlistId) ??
          publicWatchlists.find((w) => w.id === selectedWatchlistId) ??
          null),
    [isGuest, watchlists, publicWatchlists, selectedWatchlistId],
  );
  const selectedGuestPublic = useMemo(
    () => (isGuest ? (publicWatchlists.find((w) => w.id === selectedWatchlistId) ?? null) : null),
    [isGuest, publicWatchlists, selectedWatchlistId],
  );
  const selectedVirtual = useMemo(
    () => availableVirtualLists.find((v) => v.id === selectedWatchlistId) ?? null,
    [availableVirtualLists, selectedWatchlistId],
  );

  const normalizedQuery = filterQuery.trim().toLowerCase();
  const isFiltering = normalizedQuery.length > 0;

  const matchesList = useCallback(
    (list: WatchlistResponse): boolean => {
      if (!isFiltering) return true;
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
    },
    [isFiltering, normalizedQuery, translateWatchlistName],
  );

  const filteredPinned = useMemo(
    () => (isFiltering ? pinnedLists.filter(matchesList) : pinnedLists),
    [isFiltering, pinnedLists, matchesList],
  );
  const filteredOwned = useMemo(
    () => (isFiltering ? ownedLists.filter(matchesList) : ownedLists),
    [isFiltering, ownedLists, matchesList],
  );
  const filteredSharedWithMe = useMemo(
    () => (isFiltering ? sharedWithMeLists.filter(matchesList) : sharedWithMeLists),
    [isFiltering, sharedWithMeLists, matchesList],
  );
  const filteredSubscribed = useMemo(
    () => (isFiltering ? subscribedLists.filter(matchesList) : subscribedLists),
    [isFiltering, subscribedLists, matchesList],
  );
  const filteredOfficial = useMemo(
    () => (isFiltering ? officialPublic.filter(matchesList) : officialPublic),
    [isFiltering, officialPublic, matchesList],
  );
  const filteredVirtual = useMemo(() => {
    if (!isFiltering) return availableVirtualLists;
    return availableVirtualLists.filter((v) =>
      virtualLabel(v.kind).toLowerCase().includes(normalizedQuery),
    );
  }, [isFiltering, availableVirtualLists, normalizedQuery, virtualLabel]);

  const generalLabel = t('library.untagged');
  const ownedTree = useMemo(
    () => buildTagTree(filteredOwned, generalLabel),
    [filteredOwned, generalLabel],
  );
  const sharedWithMeTree = useMemo(
    () => buildTagTree(filteredSharedWithMe, generalLabel),
    [filteredSharedWithMe, generalLabel],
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
    if (disabled) return;
    const nextCategories = new Set<SelectorCategoryKey>(['pinned']);
    if (ownedLists.length > 0) {
      nextCategories.add('mine');
    }
    const nextTagKeys = new Set<string>();

    if (selectedWatchlistId) {
      if (pinnedLists.some((w) => w.id === selectedWatchlistId)) {
        nextCategories.add('pinned');
      }
      if (ownedLists.some((w) => w.id === selectedWatchlistId)) {
        nextCategories.add('mine');
        for (const key of findTagNodeKeysForList(
          buildTagTree(ownedLists, generalLabel),
          selectedWatchlistId,
          'mine',
        )) {
          nextTagKeys.add(key);
        }
      } else if (sharedWithMeLists.some((w) => w.id === selectedWatchlistId)) {
        nextCategories.add('sharedWithMe');
        for (const key of findTagNodeKeysForList(
          buildTagTree(sharedWithMeLists, generalLabel),
          selectedWatchlistId,
          'sharedWithMe',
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
      } else if (availableVirtualLists.some((v) => v.id === selectedWatchlistId)) {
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
        event.stopPropagation();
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

  const handleSelect = (selectedId: string) => {
    onSelectWatchlist(selectedId);
    setOpen(false);
  };

  const activeWatchlist = selected ?? selectedGuestPublic;
  const activeLabel = activeWatchlist
    ? `${translateWatchlistName(activeWatchlist.name, activeWatchlist.official)} (${activeWatchlist.itemCount})`
    : selectedVirtual
      ? `${virtualLabel(selectedVirtual.kind)} (${selectedVirtual.itemCount})`
      : placeholder ?? t('watchlist.selectPlaceholder');

  const hasAnyResults =
    filteredPinned.length > 0 ||
    filteredOwned.length > 0 ||
    filteredSharedWithMe.length > 0 ||
    filteredSubscribed.length > 0 ||
    filteredOfficial.length > 0 ||
    filteredVirtual.length > 0;

  const {
    canScrollDown: showDropdownCue,
    updateScrollCue: updateDropdownCue,
    scheduleScrollCueUpdate: scheduleDropdownCueUpdate,
  } = useScrollCue({
    containerRef: listScrollRef,
    minOverflowPx: 6,
  });

  useEffect(() => {
    if (!open) return;
    updateDropdownCue();
  }, [open, expandedCategories, expandedTagKeys, filterQuery, updateDropdownCue]);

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
        className={`flex w-full items-center gap-2 rounded border px-2 py-1.5 text-left text-xs transition ${
          isActive ? theme.optionActive : theme.optionIdle
        }`}
      >
        <ListVideo className={`h-3.5 w-3.5 shrink-0 ${theme.icon}`} aria-hidden="true" />
        <span className="min-w-0 flex-1 truncate">{label}</span>
        {w.liveLinked && (
          <span className="shrink-0 rounded border border-[#00E5FF]/50 bg-[#061326] px-1.5 py-0.25 text-[10px] font-bold text-[#00E5FF]">
            {t('library.liveBadge')}
          </span>
        )}
        {!w.owned && !w.official && w.canEdit && (
          <span className="shrink-0 rounded border border-[#39FF14]/50 bg-[#39FF14]/15 px-1.5 py-0.25 text-[10px] font-bold text-[#39FF14]">
            {t('library.editorBadge')}
          </span>
        )}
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
      <div key={fullKey} className={depth > 0 ? `ml-2.5 border-l ${theme.tagIndent} pl-2` : ''}>
        <button
          type="button"
          onClick={() => toggleTagKey(fullKey)}
          aria-expanded={isNodeExpanded}
          className={`flex w-full items-center gap-1.5 rounded px-1.5 py-1 text-left text-xs font-bold transition ${theme.tagButton}`}
        >
          {isNodeExpanded ? (
            <ChevronDown className={`h-3.5 w-3.5 shrink-0 ${theme.icon}`} aria-hidden="true" />
          ) : (
            <ChevronRight className={`h-3.5 w-3.5 shrink-0 ${theme.icon}`} aria-hidden="true" />
          )}
          <span className="truncate lowercase">{node.label}</span>
          <span className={`ml-auto text-[10px] font-semibold ${theme.tagCount}`}>
            ({totalCount})
          </span>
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
      <div key={categoryKey} className={`rounded border ${theme.categoryCard}`}>
        <button
          type="button"
          onClick={() => toggleCategory(categoryKey)}
          aria-expanded={isExpanded}
          className={`flex w-full items-center gap-1.5 px-2 py-1.5 text-left text-xs font-extrabold uppercase tracking-wide transition ${theme.categoryButton}`}
        >
          {isExpanded ? (
            <ChevronDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          ) : (
            <ChevronRight className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          )}
          <span className="truncate">{title}</span>
          <span className={`ml-auto text-[10px] font-bold ${theme.categoryCount}`}>({count})</span>
        </button>

        {isExpanded && (
          <div className={`space-y-0.5 border-t ${theme.categoryBody} px-1.5 py-1`}>
            {treeNodes.map((node) => renderTagNode(node, categoryKey, showOwner))}
          </div>
        )}
      </div>
    );
  };

  return (
    <div ref={dropdownRef} className={className}>
      <button
        id={id}
        type="button"
        aria-label={ariaLabel}
        aria-expanded={open}
        aria-haspopup="listbox"
        disabled={disabled}
        onClick={() => (open ? setOpen(false) : openDropdown())}
        className={`flex w-full items-center justify-between gap-2 rounded px-2.5 text-left text-xs font-semibold text-white transition focus:outline-none disabled:opacity-50 ${theme.trigger}`}
      >
        <span className="flex min-w-0 items-center gap-2">
          {selectedVirtual ? (
            <Eye className={`h-3.5 w-3.5 shrink-0 ${theme.icon}`} aria-hidden="true" />
          ) : activeWatchlist ? (
            <ListVideo className={`h-3.5 w-3.5 shrink-0 ${theme.icon}`} aria-hidden="true" />
          ) : null}
          <span className="truncate">{activeLabel}</span>
        </span>
        <ChevronDown
          className={`h-4 w-4 shrink-0 ${theme.icon} transition-transform ${open ? 'rotate-180' : ''}`}
          aria-hidden="true"
        />
      </button>

      {open && (
        <div
          role="listbox"
          aria-label={listboxAriaLabel}
          className={`absolute left-0 right-0 top-full z-40 mt-1.5 min-w-[260px] rounded-lg shadow-[0_12px_32px_rgba(0,0,0,0.85)] ${theme.popover}`}
        >
          <div className={`border-b p-2 ${theme.searchDivider}`}>
            <div className="relative flex items-center">
              <Search
                className={`pointer-events-none absolute left-2.5 h-3.5 w-3.5 ${theme.icon}`}
                aria-hidden="true"
              />
              <input
                ref={searchInputRef}
                type="text"
                value={filterQuery}
                onChange={(e) => setFilterQuery(e.target.value)}
                placeholder={t('watchlist.selectorSearchPlaceholder')}
                aria-label={t('watchlist.selectorSearchPlaceholder')}
                className={`w-full rounded border py-1.5 pl-8 pr-7 text-xs text-white focus:outline-none ${theme.searchInput}`}
              />
              {filterQuery && (
                <button
                  type="button"
                  onClick={() => setFilterQuery('')}
                  aria-label="Clear filter"
                  className={`absolute right-2 ${theme.clearButton}`}
                >
                  <X className="h-3.5 w-3.5" aria-hidden="true" />
                </button>
              )}
            </div>
          </div>

          <div className="relative">
            <div
              ref={listScrollRef}
              onScroll={scheduleDropdownCueUpdate}
              className="scrollbar-none max-h-72 space-y-1.5 overflow-y-auto overscroll-contain p-2"
            >
            {!hasAnyResults ? (
              <p className={`py-4 text-center text-xs ${theme.emptyText}`}>
                {t('watchlist.selectorNoMatches')}
              </p>
            ) : (
              <>
                {filteredPinned.length > 0 && (
                  <div className={`rounded border ${theme.categoryCard}`}>
                    <button
                      type="button"
                      onClick={() => toggleCategory('pinned')}
                      aria-expanded={isFiltering || expandedCategories.has('pinned')}
                      className={`flex w-full items-center gap-1.5 px-2 py-1.5 text-left text-xs font-extrabold uppercase tracking-wide transition ${theme.categoryButton}`}
                    >
                      {isFiltering || expandedCategories.has('pinned') ? (
                        <ChevronDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      ) : (
                        <ChevronRight className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      )}
                      <span className="truncate">{t('watchlist.pinnedGroup')}</span>
                      <span className={`ml-auto text-[10px] font-bold ${theme.categoryCount}`}>
                        ({filteredPinned.length})
                      </span>
                    </button>
                    {(isFiltering || expandedCategories.has('pinned')) && (
                      <div className={`space-y-0.5 border-t ${theme.categoryBody} px-1.5 py-1`}>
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
                  'sharedWithMe',
                  t('watchlist.sharedWithMeGroup'),
                  filteredSharedWithMe.length,
                  sharedWithMeTree,
                  true,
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

                {filteredVirtual.length > 0 && (
                  <div className={`rounded border ${theme.categoryCard}`}>
                    <button
                      type="button"
                      onClick={() => toggleCategory('virtual')}
                      aria-expanded={isFiltering || expandedCategories.has('virtual')}
                      className={`flex w-full items-center gap-1.5 px-2 py-1.5 text-left text-xs font-extrabold uppercase tracking-wide transition ${theme.categoryButton}`}
                    >
                      {isFiltering || expandedCategories.has('virtual') ? (
                        <ChevronDown className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      ) : (
                        <ChevronRight className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                      )}
                      <span className="truncate">{t('library.sourceVirtual')}</span>
                      <span className={`ml-auto text-[10px] font-bold ${theme.categoryCount}`}>
                        ({filteredVirtual.length})
                      </span>
                    </button>
                    {(isFiltering || expandedCategories.has('virtual')) && (
                      <div className={`space-y-0.5 border-t ${theme.categoryBody} px-1.5 py-1`}>
                        {filteredVirtual.map((v) => {
                          const isActive = v.id === selectedWatchlistId;
                          return (
                            <button
                              key={v.id}
                              type="button"
                              role="option"
                              aria-selected={isActive}
                              onClick={() => handleSelect(v.id)}
                              className={`flex w-full items-center gap-2 rounded border px-2 py-1.5 text-left text-xs transition ${
                                isActive ? theme.optionActive : theme.optionIdle
                              }`}
                            >
                              <Eye
                                className={`h-3.5 w-3.5 shrink-0 ${theme.icon}`}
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
            <ScrollCue
              visible={showDropdownCue}
              iconClassName={`h-3.5 w-3.5 animate-bounce ${theme.icon}`}
            />
          </div>
        </div>
      )}
    </div>
  );
}
