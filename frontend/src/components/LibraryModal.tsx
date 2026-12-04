import { useEffect, useMemo, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';
import {
  Check,
  ChevronDown,
  ChevronRight,
  Copy,
  Eye,
  FolderOpen,
  Globe,
  Link2,
  Lock,
  Pencil,
  Pin,
  Search,
  Tag,
  Trash2,
  X,
} from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { usePublicWatchlistSearch } from '../hooks/usePublicWatchlistSearch';
import type {
  PublicWatchlistHitResponse,
  VirtualWatchlistKind,
  VirtualWatchlistResponse,
  WatchlistLibraryResponse,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
} from '../types/api';
import { Modal } from './ui/Modal';

interface LibraryModalProps {
  isGuest: boolean;
  library: WatchlistLibraryResponse | null;
  watchlists: WatchlistResponse[];
  publicWatchlists: WatchlistResponse[];
  virtualLists: VirtualWatchlistResponse[];
  selectedWatchlistId: string | null;
  onClose: () => void;
  onSelectWatchlist: (id: string) => void;
  onSelectPublicHit: (hit: PublicWatchlistHitResponse) => void;
  onPinWatchlist: (id: string, currentlyPinned: boolean) => Promise<boolean>;
  onRenameWatchlist: (id: string, currentName: string, newName: string) => Promise<boolean>;
  onCloneWatchlist: (id: string) => Promise<boolean>;
  onDeleteWatchlist: (id: string, name: string) => Promise<boolean>;
  onSetWatchlistTags: (
    id: string,
    name: string,
    previousTags: WatchlistTagResponse[],
    nextTags: WatchlistTagResponse[],
    previousLinks?: WatchlistTagLinkResponse[],
    nextLinks?: WatchlistTagLinkResponse[],
  ) => Promise<boolean>;
  onSubscribeByCode: (shareCode: string) => Promise<boolean>;
  onSubscribePublic: (id: string) => Promise<boolean>;
  onUnsubscribe: (id: string) => Promise<boolean>;
  apiClient?: ApiClient;
}

type TreeSourceKey = 'mine' | 'subscribed' | 'official' | 'virtual';

interface TagTreeNode {
  key: string;
  label: string;
  slug: string | null;
  lists: WatchlistResponse[];
  children: TagTreeNode[];
}

interface MutableTagTreeNode {
  key: string;
  label: string;
  slug: string | null;
  lists: WatchlistResponse[];
  childrenMap: Map<string, MutableTagTreeNode>;
}

function finalizeTagNodes(map: Map<string, MutableTagTreeNode>): TagTreeNode[] {
  return Array.from(map.values())
    .sort((a, b) => a.label.localeCompare(b.label))
    .map((node) => ({
      key: node.key,
      label: node.label,
      slug: node.slug,
      lists: node.lists,
      children: finalizeTagNodes(node.childrenMap),
    }));
}

function buildTagTree(lists: WatchlistResponse[], generalLabel: string): TagTreeNode[] {
  const rootMap = new Map<string, MutableTagTreeNode>();
  const generalLists: WatchlistResponse[] = [];

  for (const list of lists) {
    const tags = list.tags ?? [];
    if (tags.length === 0) {
      generalLists.push(list);
      continue;
    }

    const tagBySlug = new Map<string, WatchlistTagResponse>();
    for (const tag of tags) {
      tagBySlug.set(tag.slug, tag);
    }

    const childrenByParent = new Map<string, string[]>();
    const incomingCount = new Map<string, number>();
    for (const link of list.tagLinks ?? []) {
      if (
        link.parentSlug === link.childSlug ||
        !tagBySlug.has(link.parentSlug) ||
        !tagBySlug.has(link.childSlug)
      ) {
        continue;
      }
      const existing = childrenByParent.get(link.parentSlug) ?? [];
      if (!existing.includes(link.childSlug)) {
        existing.push(link.childSlug);
        childrenByParent.set(link.parentSlug, existing);
        incomingCount.set(link.childSlug, (incomingCount.get(link.childSlug) ?? 0) + 1);
      }
    }

    const roots = tags.filter((tag) => (incomingCount.get(tag.slug) ?? 0) === 0);
    const effectiveRoots = roots.length > 0 ? roots : tags;

    const placeAt = (
      slug: string,
      targetMap: Map<string, MutableTagTreeNode>,
      pathPrefix: string,
      visited: Set<string>,
    ) => {
      const tag = tagBySlug.get(slug);
      if (!tag) return;
      const nodeKey = pathPrefix ? `${pathPrefix}/${slug}` : slug;
      let node = targetMap.get(slug);
      if (!node) {
        node = {
          key: nodeKey,
          label: tag.label,
          slug: tag.slug,
          lists: [],
          childrenMap: new Map<string, MutableTagTreeNode>(),
        };
        targetMap.set(slug, node);
      }
      const nextVisited = new Set(visited);
      nextVisited.add(slug);
      const nextChildren = (childrenByParent.get(slug) ?? []).filter(
        (childSlug) => !nextVisited.has(childSlug),
      );
      if (nextChildren.length === 0) {
        if (!node.lists.some((existing) => existing.id === list.id)) {
          node.lists.push(list);
        }
        return;
      }
      for (const childSlug of nextChildren) {
        placeAt(childSlug, node.childrenMap, nodeKey, nextVisited);
      }
    };

    for (const root of effectiveRoots) {
      placeAt(root.slug, rootMap, '', new Set<string>());
    }
  }

  const sorted = finalizeTagNodes(rootMap);
  if (generalLists.length > 0) {
    sorted.push({
      key: '__general__',
      label: generalLabel,
      slug: null,
      lists: generalLists,
      children: [],
    });
  }
  return sorted;
}

function collectNodeListIds(node: TagTreeNode, acc: Set<string>): void {
  for (const list of node.lists) {
    acc.add(list.id);
  }
  for (const child of node.children) {
    collectNodeListIds(child, acc);
  }
}

function countNodeLists(node: TagTreeNode): number {
  const ids = new Set<string>();
  collectNodeListIds(node, ids);
  return ids.size;
}

function wouldCreateTagCycle(
  parentSlug: string,
  childSlug: string,
  links: WatchlistTagLinkResponse[],
): boolean {
  if (parentSlug === childSlug) return true;
  const childrenByParent = new Map<string, string[]>();
  for (const link of links) {
    const existing = childrenByParent.get(link.parentSlug) ?? [];
    existing.push(link.childSlug);
    childrenByParent.set(link.parentSlug, existing);
  }
  const visited = new Set<string>();
  const queue = [childSlug];
  while (queue.length > 0) {
    const current = queue.shift();
    if (!current || visited.has(current)) continue;
    if (current === parentSlug) return true;
    visited.add(current);
    for (const next of childrenByParent.get(current) ?? []) {
      queue.push(next);
    }
  }
  return false;
}

export function LibraryModal({
  isGuest,
  library,
  watchlists,
  publicWatchlists,
  virtualLists,
  selectedWatchlistId,
  onClose,
  onSelectWatchlist,
  onSelectPublicHit,
  onPinWatchlist,
  onRenameWatchlist,
  onCloneWatchlist,
  onDeleteWatchlist,
  onSetWatchlistTags,
  onSubscribeByCode,
  onSubscribePublic,
  onUnsubscribe,
  apiClient = api,
}: LibraryModalProps) {
  const { t, translateWatchlistName, formatNumber } = useI18n();
  const [activeTab, setActiveTab] = useState<'tree' | 'search'>(isGuest ? 'search' : 'tree');

  const [expandedSources, setExpandedSources] = useState<Record<TreeSourceKey, boolean>>({
    mine: true,
    subscribed: true,
    official: false,
    virtual: true,
  });
  const [expandedBuckets, setExpandedBuckets] = useState<Record<string, boolean>>({});

  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameDraft, setRenameDraft] = useState('');
  const [taggingId, setTaggingId] = useState<string | null>(null);
  const [tagDrafts, setTagDrafts] = useState<WatchlistTagResponse[]>([]);
  const [tagLinkDrafts, setTagLinkDrafts] = useState<WatchlistTagLinkResponse[]>([]);
  const [tagSearchQuery, setTagSearchQuery] = useState('');
  const [tagSuggestions, setTagSuggestions] = useState<WatchlistTagResponse[]>([]);
  const [shareCodeInput, setShareCodeInput] = useState('');
  const [subscribingCode, setSubscribingCode] = useState(false);
  const debouncedTagQuery = useDebouncedValue(tagSearchQuery, 200);

  const handleSubscribeCode = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = shareCodeInput.trim();
    if (!trimmed || subscribingCode) return;
    setSubscribingCode(true);
    try {
      const ok = await onSubscribeByCode(trimmed);
      if (ok) {
        setShareCodeInput('');
      }
    } finally {
      setSubscribingCode(false);
    }
  };

  const treeRef = useRef<HTMLDivElement | null>(null);

  const searchState = usePublicWatchlistSearch({
    enabled: activeTab === 'search',
    apiClient,
  });

  useEffect(() => {
    if (!taggingId) return;
    const controller = new AbortController();
    const limit = debouncedTagQuery.trim() ? 10 : 30;
    apiClient
      .searchWatchlistTags(debouncedTagQuery, limit, controller.signal)
      .then((res) => {
        if (!controller.signal.aborted) {
          setTagSuggestions(res);
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setTagSuggestions([]);
        }
      });
    return () => controller.abort();
  }, [apiClient, debouncedTagQuery, taggingId]);

  const mineLists = useMemo(
    () => library?.mine ?? watchlists.filter((w) => w.owned && !w.official),
    [library, watchlists],
  );
  const subscribedLists = useMemo(
    () => library?.subscribed ?? watchlists.filter((w) => !w.owned && !w.official),
    [library, watchlists],
  );
  const officialLists = useMemo(
    () => library?.official ?? publicWatchlists.filter((w) => w.official),
    [library, publicWatchlists],
  );
  const effectiveVirtual = useMemo(
    () => library?.virtualLists ?? virtualLists,
    [library, virtualLists],
  );

  const subscribedIds = useMemo(
    () => new Set(watchlists.filter((w) => !w.owned).map((w) => w.id)),
    [watchlists],
  );

  const virtualLabel = (kind: VirtualWatchlistKind) => {
    if (kind === 'SEEN') return t('watchlist.virtualSeen');
    if (kind === 'IN_PROGRESS') return t('watchlist.virtualInProgress');
    return t('watchlist.virtualReviewed');
  };

  const toggleSource = (key: TreeSourceKey) => {
    setExpandedSources((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const toggleBucket = (bucketId: string) => {
    setExpandedBuckets((prev) => ({ ...prev, [bucketId]: !(prev[bucketId] ?? true) }));
  };

  const handleTreeKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    const target = e.target as HTMLElement;
    if (target.tagName === 'INPUT') return;
    const container = treeRef.current;
    if (!container) return;
    const items = Array.from(container.querySelectorAll<HTMLElement>('[role="treeitem"]'));
    const currentIndex = items.indexOf(target);
    if (currentIndex === -1) return;

    if (e.key === 'ArrowDown') {
      e.preventDefault();
      items[Math.min(items.length - 1, currentIndex + 1)]?.focus();
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      items[Math.max(0, currentIndex - 1)]?.focus();
    } else if (e.key === 'ArrowRight') {
      const expanded = target.getAttribute('aria-expanded');
      if (expanded === 'false') {
        e.preventDefault();
        target.click();
      }
    } else if (e.key === 'ArrowLeft') {
      const expanded = target.getAttribute('aria-expanded');
      if (expanded === 'true') {
        e.preventDefault();
        target.click();
      }
    }
  };

  const startRename = (list: WatchlistResponse) => {
    setTaggingId(null);
    setRenamingId(list.id);
    setRenameDraft(list.name);
  };

  const submitRename = async (list: WatchlistResponse) => {
    const trimmed = renameDraft.trim();
    if (!trimmed || trimmed === list.name) {
      setRenamingId(null);
      return;
    }
    const ok = await onRenameWatchlist(list.id, list.name, trimmed);
    if (ok) {
      setRenamingId(null);
    }
  };

  const startTagging = (list: WatchlistResponse) => {
    setRenamingId(null);
    setTaggingId(list.id);
    setTagDrafts(list.tags ?? []);
    setTagLinkDrafts(list.tagLinks ?? []);
    setTagSearchQuery('');
  };

  const addDraftTag = (tag: WatchlistTagResponse) => {
    if (tagDrafts.some((existing) => existing.slug === tag.slug) || tagDrafts.length >= 10) {
      return;
    }
    setTagDrafts((prev) => [...prev, tag]);
  };

  const removeDraftTag = (slug: string) => {
    setTagDrafts((prev) => prev.filter((item) => item.slug !== slug));
    setTagLinkDrafts((prev) =>
      prev.filter((link) => link.parentSlug !== slug && link.childSlug !== slug),
    );
  };

  const addDraftTagParent = (parentSlug: string, childSlug: string) => {
    if (!parentSlug || wouldCreateTagCycle(parentSlug, childSlug, tagLinkDrafts)) {
      return;
    }
    setTagLinkDrafts((prev) => {
      if (prev.some((l) => l.parentSlug === parentSlug && l.childSlug === childSlug)) {
        return prev;
      }
      return [...prev, { parentSlug, childSlug }];
    });
  };

  const removeDraftTagParent = (parentSlug: string, childSlug: string) => {
    setTagLinkDrafts((prev) =>
      prev.filter((l) => !(l.parentSlug === parentSlug && l.childSlug === childSlug)),
    );
  };

  const saveTags = async (list: WatchlistResponse) => {
    const ok = await onSetWatchlistTags(
      list.id,
      list.name,
      list.tags ?? [],
      tagDrafts,
      list.tagLinks ?? [],
      tagLinkDrafts,
    );
    if (ok) {
      setTaggingId(null);
    }
  };

  const renderWatchlistRow = (list: WatchlistResponse, canEdit: boolean, canPin: boolean) => {
    const isSelected = selectedWatchlistId === list.id;
    const isPinned = Boolean(list.pinned);
    const isRenaming = renamingId === list.id;
    const isTagging = taggingId === list.id;

    return (
      <div
        key={list.id}
        role="treeitem"
        tabIndex={0}
        aria-selected={isSelected}
        className={`rounded border px-2.5 py-2 text-xs transition outline-none focus:ring-1 focus:ring-[#FF2A85] ${
          isSelected
            ? 'border-[#FF2A85] bg-[#FF1E8A]/15'
            : 'border-[#FF1E8A]/30 bg-[#090118]/80 hover:border-[#FF5CA8]/60'
        }`}
      >
        <div className="flex items-center justify-between gap-2">
          <div className="min-w-0 flex-1">
            {isRenaming ? (
              <div className="flex items-center gap-1">
                <input
                  type="text"
                  value={renameDraft}
                  maxLength={100}
                  onChange={(e) => setRenameDraft(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') void submitRename(list);
                    if (e.key === 'Escape') setRenamingId(null);
                  }}
                  aria-label={t('library.renameAction')}
                  className="w-full rounded border border-[#FF5CA8]/70 bg-[#090118] px-2 py-0.5 text-xs text-white focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => void submitRename(list)}
                  aria-label="Save name"
                  className="rounded bg-[#FF2A85] p-1 text-white"
                >
                  <Check className="h-3 w-3" />
                </button>
                <button
                  type="button"
                  onClick={() => setRenamingId(null)}
                  aria-label={t('common.cancel')}
                  className="rounded border border-purple-600/60 p-1 text-purple-200"
                >
                  <X className="h-3 w-3" />
                </button>
              </div>
            ) : (
              <button
                type="button"
                onClick={() => {
                  onSelectWatchlist(list.id);
                  onClose();
                }}
                className="flex w-full items-center gap-1.5 text-left font-semibold text-white hover:text-[#FF5CA8]"
              >
                {list.visibility === 'PRIVATE' && <Lock className="h-3 w-3 shrink-0 text-pink-300" aria-hidden="true" />}
                {list.visibility === 'SHARED' && <Link2 className="h-3 w-3 shrink-0 text-pink-300" aria-hidden="true" />}
                {list.visibility === 'PUBLIC' && <Globe className="h-3 w-3 shrink-0 text-[#FF5CA8]" aria-hidden="true" />}
                <span className="truncate">{translateWatchlistName(list.name, list.official)}</span>
                <span className="shrink-0 font-mono text-[10px] text-purple-300/80">
                  ({formatNumber(list.itemCount)})
                </span>
              </button>
            )}
          </div>

          <div className="flex shrink-0 items-center gap-1">
            {canPin && (
              <button
                type="button"
                onClick={() => void onPinWatchlist(list.id, isPinned)}
                title={isPinned ? t('library.unpinAction') : t('library.pinAction')}
                aria-label={isPinned ? t('library.unpinAction') : t('library.pinAction')}
                aria-pressed={isPinned}
                className={`rounded border p-1 transition ${
                  isPinned
                    ? 'border-[#FF2A85] bg-[#FF1E8A]/25 text-[#FF5CA8]'
                    : 'border-pink-500/35 text-pink-200/80 hover:border-[#FF5CA8] hover:text-white'
                }`}
              >
                <Pin className="h-3 w-3" aria-hidden="true" />
              </button>
            )}
            <button
              type="button"
              onClick={() => void onCloneWatchlist(list.id)}
              title={t('library.cloneAction')}
              aria-label={t('library.cloneAction')}
              className="rounded border border-pink-500/35 p-1 text-pink-200/80 transition hover:border-[#FF5CA8] hover:text-white"
            >
              <Copy className="h-3 w-3" aria-hidden="true" />
            </button>
            {canEdit && (
              <>
                <button
                  type="button"
                  onClick={() => startRename(list)}
                  title={t('library.renameAction')}
                  aria-label={t('library.renameAction')}
                  className="rounded border border-pink-500/35 p-1 text-pink-200/80 transition hover:border-[#FF5CA8] hover:text-white"
                >
                  <Pencil className="h-3 w-3" aria-hidden="true" />
                </button>
                <button
                  type="button"
                  onClick={() => startTagging(list)}
                  title={t('library.tagsAction')}
                  aria-label={t('library.tagsAction')}
                  className="rounded border border-pink-500/35 p-1 text-pink-200/80 transition hover:border-[#FF5CA8] hover:text-white"
                >
                  <Tag className="h-3 w-3" aria-hidden="true" />
                </button>
                <button
                  type="button"
                  onClick={() => void onDeleteWatchlist(list.id, list.name)}
                  title={t('library.deleteAction')}
                  aria-label={t('library.deleteAction')}
                  className="rounded border border-[#FF2E54]/40 p-1 text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white"
                >
                  <Trash2 className="h-3 w-3" aria-hidden="true" />
                </button>
              </>
            )}
          </div>
        </div>

        {(list.tags?.length ?? 0) > 0 && !isTagging && (
          <div className="mt-1.5 flex flex-wrap gap-1">
            {list.tags?.map((tag) => (
              <span
                key={tag.slug}
                className="rounded bg-[#090118] px-1.5 py-0.5 text-[10px] text-[#FF8DC7] border border-[#FF1E8A]/35"
              >
                {tag.label}
              </span>
            ))}
          </div>
        )}

        {isTagging && (
          <div className="mt-2 space-y-2 rounded border border-[#FF1E8A]/45 bg-[#090118] p-2">
            {tagDrafts.length > 0 && (
              <div className="space-y-1.5">
                {tagDrafts.map((tag) => {
                  const currentParents = tagLinkDrafts.filter((l) => l.childSlug === tag.slug);
                  const eligibleParents = tagDrafts.filter(
                    (candidate) =>
                      candidate.slug !== tag.slug &&
                      !currentParents.some((p) => p.parentSlug === candidate.slug) &&
                      !wouldCreateTagCycle(candidate.slug, tag.slug, tagLinkDrafts),
                  );
                  return (
                    <div
                      key={tag.slug}
                      className="flex flex-wrap items-center gap-1.5 rounded border border-[#FF1E8A]/25 bg-[#14062B]/70 px-1.5 py-1"
                    >
                      <span className="inline-flex items-center gap-1 rounded bg-[#FF1E8A]/20 px-1.5 py-0.5 text-[10px] font-semibold text-[#FF8DC7]">
                        {tag.label}
                        <button
                          type="button"
                          onClick={() => removeDraftTag(tag.slug)}
                          aria-label={`Remove ${tag.label}`}
                          className="hover:text-white"
                        >
                          <X className="h-2.5 w-2.5" />
                        </button>
                      </span>
                      {tagDrafts.length > 1 && (
                        <>
                          {currentParents.length > 0 && (
                            <span className="text-[10px] text-pink-200/70">
                              {t('library.tagParentsLabel')}:
                            </span>
                          )}
                          {currentParents.map((link) => {
                            const parentLabel =
                              tagDrafts.find((d) => d.slug === link.parentSlug)?.label ??
                              link.parentSlug;
                            return (
                              <span
                                key={`${link.parentSlug}->${link.childSlug}`}
                                className="inline-flex items-center gap-0.5 rounded border border-purple-400/40 bg-purple-950/60 px-1.5 py-0.5 text-[10px] text-purple-200"
                              >
                                {parentLabel}
                                <button
                                  type="button"
                                  onClick={() => removeDraftTagParent(link.parentSlug, tag.slug)}
                                  aria-label={`Unlink ${parentLabel} from ${tag.label}`}
                                  className="hover:text-white"
                                >
                                  <X className="h-2.5 w-2.5" />
                                </button>
                              </span>
                            );
                          })}
                          {eligibleParents.length > 0 && (
                            <select
                              aria-label={`${t('library.addParentTag')} ${tag.label}`}
                              value=""
                              onChange={(e) => {
                                if (e.target.value) {
                                  addDraftTagParent(e.target.value, tag.slug);
                                }
                              }}
                              className="rounded border border-pink-500/35 bg-[#1F0722] px-1.5 py-0.5 text-[10px] text-pink-200 focus:border-[#FF2A85] focus:outline-none"
                            >
                              <option value="">{t('library.addParentTag')}</option>
                              {eligibleParents.map((parent) => (
                                <option key={parent.slug} value={parent.slug}>
                                  {parent.label}
                                </option>
                              ))}
                            </select>
                          )}
                        </>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
            <input
              type="text"
              value={tagSearchQuery}
              onChange={(e) => setTagSearchQuery(e.target.value)}
              placeholder={t('library.tagSearchPlaceholder')}
              className="w-full rounded border border-pink-500/45 bg-[#1F0722] px-2 py-1 text-xs text-white placeholder-pink-300/40 focus:border-[#FF2A85] focus:outline-none"
            />
            {tagSuggestions.length > 0 && (
              <div className="space-y-1">
                {!debouncedTagQuery.trim() && (
                  <p className="text-[10px] font-bold uppercase tracking-wider text-pink-300/75">
                    {t('library.curatedTagsHint')}
                  </p>
                )}
                <div className="flex max-h-24 flex-wrap gap-1 overflow-y-auto">
                  {tagSuggestions
                    .filter((s) => !tagDrafts.some((d) => d.slug === s.slug))
                    .map((suggestion) => (
                      <button
                        key={suggestion.slug}
                        type="button"
                        disabled={tagDrafts.length >= 10}
                        onClick={() => addDraftTag(suggestion)}
                        className="rounded border border-pink-500/40 bg-[#1F0722] px-1.5 py-0.5 text-[10px] text-pink-200 hover:border-[#FF2A85] hover:text-white disabled:opacity-40"
                      >
                        + {suggestion.label}
                      </button>
                    ))}
                </div>
              </div>
            )}
            <div className="flex items-center justify-between text-[10px] text-pink-200/75">
              <span>{t('library.tagLimitHint')}</span>
              <div className="flex gap-1.5">
                <button
                  type="button"
                  onClick={() => setTaggingId(null)}
                  className="rounded border border-pink-500/40 px-2 py-0.5 text-pink-200 hover:text-white"
                >
                  {t('common.cancel')}
                </button>
                <button
                  type="button"
                  onClick={() => void saveTags(list)}
                  className="rounded bg-[#FF2A85] px-2 py-0.5 font-bold text-white"
                >
                  {t('library.saveTags')}
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    );
  };

  const renderTagNode = (
    sourceKey: TreeSourceKey,
    node: TagTreeNode,
    canEdit: boolean,
    canPin: boolean,
  ) => {
    const bucketId = `${sourceKey}:${node.key}`;
    const bucketOpen = expandedBuckets[bucketId] ?? true;
    const totalCount = countNodeLists(node);

    return (
      <div key={bucketId} className="space-y-1">
        <button
          type="button"
          role="treeitem"
          aria-expanded={bucketOpen}
          onClick={() => toggleBucket(bucketId)}
          className="flex items-center gap-1 text-[11px] font-semibold text-pink-200 hover:text-white focus:outline-none focus:ring-1 focus:ring-[#FF2A85]"
        >
          {bucketOpen ? (
            <ChevronDown className="h-3 w-3 text-[#FF5CA8]" />
          ) : (
            <ChevronRight className="h-3 w-3 text-[#FF5CA8]" />
          )}
          <span>{node.label}</span>
          <span className="font-mono text-[10px] text-pink-300/75">({totalCount})</span>
        </button>
        {bucketOpen && (
          <div role="group" className="ml-3 space-y-1.5 border-l border-[#FF1E8A]/25 pl-2.5">
            {node.children.map((child) => renderTagNode(sourceKey, child, canEdit, canPin))}
            {node.lists.map((list) => renderWatchlistRow(list, canEdit, canPin))}
          </div>
        )}
      </div>
    );
  };

  const renderSourceBranch = (
    key: TreeSourceKey,
    label: string,
    lists: WatchlistResponse[],
    canEdit: boolean,
    canPin: boolean,
  ) => {
    const isOpen = expandedSources[key];
    const nodes = buildTagTree(lists, t('library.untagged'));
    return (
      <div key={key} className="space-y-1.5">
        <button
          type="button"
          role="treeitem"
          aria-expanded={isOpen}
          onClick={() => toggleSource(key)}
          className="flex w-full items-center gap-1.5 rounded px-1.5 py-1 text-left text-xs font-bold uppercase tracking-wider text-[#FF5CA8] hover:bg-[#FF1E8A]/10 focus:outline-none focus:ring-1 focus:ring-[#FF2A85]"
        >
          {isOpen ? <ChevronDown className="h-3.5 w-3.5" /> : <ChevronRight className="h-3.5 w-3.5" />}
          <span>{label}</span>
          <span className="font-mono text-[10px] text-pink-300/75">({lists.length})</span>
        </button>

        {isOpen && (
          <div role="group" className="ml-4 space-y-2 border-l border-[#FF1E8A]/35 pl-3">
            {lists.length === 0 ? (
              <p className="text-[11px] text-pink-200/60">{t('library.emptySection')}</p>
            ) : (
              nodes.map((node) => renderTagNode(key, node, canEdit, canPin))
            )}
          </div>
        )}
      </div>
    );
  };

  const renderSearchHit = (hit: PublicWatchlistHitResponse) => {
    const isSub = subscribedIds.has(hit.id);
    return (
      <div
        key={hit.id}
        className="flex flex-col gap-1.5 rounded border border-[#FF1E8A]/35 bg-[#090118]/80 p-2.5 text-xs"
      >
        <div className="flex items-center justify-between gap-2">
          <div className="min-w-0 flex-1">
            <button
              type="button"
              onClick={() => {
                onSelectPublicHit(hit);
                onClose();
              }}
              className="truncate text-left font-bold text-white hover:text-[#FF5CA8]"
            >
              {translateWatchlistName(hit.name, hit.official)}
            </button>
            <p className="text-[11px] text-pink-200/75">
              {hit.ownerName} · {t('watchlist.itemsCount', { count: formatNumber(hit.itemCount) })} ·{' '}
              {t('library.subscribersCount', { count: formatNumber(hit.subscriberCount) })}
            </p>
          </div>
          <div className="flex shrink-0 items-center gap-1.5">
            <button
              type="button"
              onClick={() => {
                onSelectPublicHit(hit);
                onClose();
              }}
              className="rounded border border-[#FF1E8A] bg-[#FF1E8A]/15 px-2 py-1 text-[11px] font-bold text-[#FF5CA8] hover:bg-[#FF1E8A] hover:text-white"
            >
              {t('library.openAction')}
            </button>
            {!isGuest && (
              <>
                {isSub ? (
                  <button
                    type="button"
                    onClick={() => void onUnsubscribe(hit.id)}
                    className="rounded border border-pink-500/40 px-2 py-1 text-[11px] font-bold text-pink-200 hover:border-[#FF2E54] hover:text-[#FF2E54]"
                  >
                    {t('watchlist.unfollow')}
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => void onSubscribePublic(hit.id)}
                    className="rounded border border-[#FF5CA8]/50 px-2 py-1 text-[11px] font-bold text-[#FF8DC7] hover:border-[#FF1E8A] hover:text-white"
                  >
                    {t('watchlist.follow')}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => void onCloneWatchlist(hit.id)}
                  title={t('library.cloneAction')}
                  aria-label={t('library.cloneAction')}
                  className="rounded border border-pink-500/35 p-1 text-pink-200 hover:border-[#FF5CA8] hover:text-white"
                >
                  <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                </button>
              </>
            )}
          </div>
        </div>
        {hit.tags.length > 0 && (
          <div className="flex flex-wrap gap-1">
            {hit.tags.map((tag) => (
              <button
                key={tag.slug}
                type="button"
                onClick={() => searchState.setTagFilter(tag.slug)}
                className={`rounded border px-1.5 py-0.5 text-[10px] transition ${
                  searchState.tagFilter === tag.slug
                    ? 'border-[#FF2A85] bg-[#FF1E8A]/25 text-[#FF8DC7]'
                    : 'border-[#FF1E8A]/35 bg-[#1F0722] text-pink-200 hover:border-[#FF5CA8]'
                }`}
              >
                {tag.label}
              </button>
            ))}
          </div>
        )}
      </div>
    );
  };

  return (
    <Modal
      titleId="library-modal-title"
      onClose={onClose}
      panelClassName="neo-panel-pink max-w-3xl text-white"
    >
      <div className="flex items-center justify-between gap-3 border-b border-[#FF1E8A]/35 pb-3">
        <div className="flex items-center gap-2">
          <FolderOpen className="h-4 w-4 text-[#FF5CA8]" aria-hidden="true" />
          <h2 id="library-modal-title" className="font-display text-base font-bold text-[#FF5CA8]">
            {isGuest ? t('library.guestSearchButton') : t('library.modalTitle')}
          </h2>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label={t('common.close')}
          className="rounded border border-pink-500/40 p-1 text-pink-200 hover:border-[#FF2E54] hover:text-[#FF2E54]"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      {!isGuest && (
        <div className="mt-3 flex gap-2 border-b border-[#FF1E8A]/25 pb-2 text-xs font-bold">
          <button
            type="button"
            onClick={() => setActiveTab('tree')}
            className={`rounded px-3 py-1.5 transition ${
              activeTab === 'tree'
                ? 'bg-[#FF2A85] text-white'
                : 'text-pink-200/80 hover:bg-[#FF1E8A]/15 hover:text-white'
            }`}
          >
            {t('library.tabMyLibrary')}
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('search')}
            className={`rounded px-3 py-1.5 transition ${
              activeTab === 'search'
                ? 'bg-[#FF2A85] text-white'
                : 'text-pink-200/80 hover:bg-[#FF1E8A]/15 hover:text-white'
            }`}
          >
            {t('library.tabPublicSearch')}
          </button>
        </div>
      )}

      <div className="mt-3 flex-1 overflow-y-auto pr-1">
        {activeTab === 'tree' && !isGuest ? (
          <div
            ref={treeRef}
            role="tree"
            aria-label={t('library.modalTitle')}
            onKeyDown={handleTreeKeyDown}
            className="space-y-3"
          >
            {renderSourceBranch('mine', t('library.sourceMine'), mineLists, true, true)}
            {renderSourceBranch('subscribed', t('library.sourceSubscribed'), subscribedLists, false, true)}
            {renderSourceBranch('official', t('library.sourceOfficial'), officialLists, false, false)}

            <div className="space-y-1.5">
              <button
                type="button"
                role="treeitem"
                aria-expanded={expandedSources.virtual}
                onClick={() => toggleSource('virtual')}
                className="flex w-full items-center gap-1.5 rounded px-1.5 py-1 text-left text-xs font-bold uppercase tracking-wider text-[#FF5CA8] hover:bg-[#FF1E8A]/10 focus:outline-none focus:ring-1 focus:ring-[#FF2A85]"
              >
                {expandedSources.virtual ? (
                  <ChevronDown className="h-3.5 w-3.5" />
                ) : (
                  <ChevronRight className="h-3.5 w-3.5" />
                )}
                <span>{t('library.sourceVirtual')}</span>
                <span className="font-mono text-[10px] text-pink-300/75">
                  ({effectiveVirtual.length})
                </span>
              </button>
              {expandedSources.virtual && (
                <div role="group" className="ml-4 space-y-1.5 border-l border-[#FF1E8A]/35 pl-3">
                  {effectiveVirtual.map((v) => {
                    const isSelected = selectedWatchlistId === v.id;
                    return (
                      <div
                        key={v.id}
                        role="treeitem"
                        tabIndex={0}
                        aria-selected={isSelected}
                        className={`flex items-center justify-between gap-2 rounded border px-2.5 py-2 text-xs outline-none focus:ring-1 focus:ring-[#FF2A85] ${
                          isSelected
                            ? 'border-[#FF2A85] bg-[#FF1E8A]/15'
                            : 'border-[#FF1E8A]/30 bg-[#090118]/80 hover:border-[#FF5CA8]/60'
                        }`}
                      >
                        <button
                          type="button"
                          onClick={() => {
                            onSelectWatchlist(v.id);
                            onClose();
                          }}
                          className="flex min-w-0 flex-1 items-center gap-1.5 text-left font-semibold text-white hover:text-[#FF5CA8]"
                        >
                          <Eye className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
                          <span className="truncate">{virtualLabel(v.kind)}</span>
                          <span className="font-mono text-[10px] text-pink-300/80">
                            ({formatNumber(v.itemCount)})
                          </span>
                          <span className="rounded bg-[#FF1E8A]/15 px-1.5 py-0.5 text-[10px] font-normal text-[#FF8DC7]">
                            {t('library.readOnlyBadge')}
                          </span>
                        </button>
                        <button
                          type="button"
                          onClick={() => void onCloneWatchlist(v.id)}
                          title={t('library.cloneAction')}
                          aria-label={t('library.cloneAction')}
                          className="rounded border border-pink-500/35 p-1 text-pink-200/80 transition hover:border-[#FF5CA8] hover:text-white"
                        >
                          <Copy className="h-3 w-3" aria-hidden="true" />
                        </button>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>
        ) : (
          <div className="space-y-3">
            {!isGuest && (
              <form onSubmit={handleSubscribeCode} className="flex items-center gap-2">
                <div className="relative flex-1 min-w-[200px]">
                  <Link2
                    className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[#FF5CA8]"
                    aria-hidden="true"
                  />
                  <input
                    type="text"
                    value={shareCodeInput}
                    onChange={(e) => setShareCodeInput(e.target.value)}
                    placeholder={t('library.shareCodePlaceholder')}
                    aria-label={t('library.shareCodePlaceholder')}
                    className="w-full rounded border border-[#FF1E8A]/45 bg-[#090118] pl-8 pr-3 py-1.5 text-xs text-white placeholder-pink-300/45 focus:border-[#FF2A85] focus:outline-none"
                  />
                </div>
                <button
                  type="submit"
                  disabled={!shareCodeInput.trim() || subscribingCode}
                  className="rounded border border-[#FF1E8A] bg-[#FF1E8A] px-3 py-1.5 text-xs font-bold text-white transition hover:brightness-110 disabled:opacity-40"
                >
                  {t('library.followByCodeAction')}
                </button>
              </form>
            )}

            <div className="flex flex-wrap items-center gap-2">
              <div className="relative flex-1 min-w-[200px]">
                <Search
                  className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[#FF5CA8]"
                  aria-hidden="true"
                />
                <input
                  type="text"
                  value={searchState.query}
                  onChange={(e) => searchState.setQuery(e.target.value)}
                  placeholder={t('library.searchPlaceholder')}
                  aria-label={t('library.searchPlaceholder')}
                  className="w-full rounded border border-[#FF1E8A]/45 bg-[#090118] pl-8 pr-3 py-1.5 text-xs text-white placeholder-pink-300/45 focus:border-[#FF2A85] focus:outline-none"
                />
              </div>
              {searchState.tagFilter && (
                <button
                  type="button"
                  onClick={() => searchState.setTagFilter(null)}
                  className="inline-flex items-center gap-1 rounded border border-[#FF2A85] bg-[#FF1E8A]/20 px-2 py-1 text-[11px] font-bold text-[#FF8DC7]"
                >
                  <span>#{searchState.tagFilter}</span>
                  <X className="h-3 w-3" />
                </button>
              )}
            </div>

            {searchState.tooShort && (
              <p className="text-xs text-pink-200/80">{t('library.searchMinChars')}</p>
            )}
            {searchState.error && (
              <p className="text-xs text-[#FF2E54]">{searchState.error}</p>
            )}

            {searchState.loading ? (
              <div className="space-y-2" aria-hidden="true">
                <div className="h-14 rounded bg-[#FF1E8A]/10" />
                <div className="h-14 rounded bg-[#FF1E8A]/10" />
                <div className="h-14 rounded bg-[#FF1E8A]/10" />
              </div>
            ) : (
              <>
                {searchState.official.length > 0 && (
                  <div className="space-y-1.5">
                    <h3 className="text-[11px] font-bold uppercase tracking-wider text-[#FF5CA8]">
                      {t('library.officialHeading')}
                    </h3>
                    <div className="space-y-1.5">{searchState.official.map(renderSearchHit)}</div>
                  </div>
                )}

                <div className="space-y-1.5">
                  <h3 className="text-[11px] font-bold uppercase tracking-wider text-pink-300">
                    {t('library.communityHeading')}
                  </h3>
                  {searchState.community.length === 0 && searchState.official.length === 0 ? (
                    <p className="text-xs text-pink-200/75">{t('library.noSearchResults')}</p>
                  ) : (
                    <div className="space-y-1.5">{searchState.community.map(renderSearchHit)}</div>
                  )}
                </div>

                {searchState.hasMore && (
                  <div className="pt-2 text-center">
                    <button
                      type="button"
                      disabled={searchState.loadingMore}
                      onClick={() => void searchState.loadMore()}
                      className="rounded border border-[#FF1E8A] bg-[#090118] px-4 py-1.5 text-xs font-bold text-[#FF5CA8] hover:bg-[#FF1E8A] hover:text-white disabled:opacity-50"
                    >
                      {t('library.loadMore')}
                    </button>
                  </div>
                )}
              </>
            )}
          </div>
        )}
      </div>
    </Modal>
  );
}
