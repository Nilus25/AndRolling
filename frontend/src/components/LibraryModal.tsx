import { useEffect, useMemo, useRef, useState, type ChangeEvent, type FormEvent, type KeyboardEvent } from 'react';
import {
  ArrowLeft,
  Check,
  ChevronDown,
  ChevronRight,
  Copy,
  Eye,
  FolderOpen,
  Globe,
  Layers,
  Link2,
  ListVideo,
  Lock,
  LogOut,
  Pencil,
  Pin,
  Plus,
  RefreshCw,
  Search,
  Settings,
  Tag,
  Trash2,
  Upload,
  Users,
  X,
} from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import type { useFriends } from '../hooks/useFriends';
import { usePublicWatchlistSearch } from '../hooks/usePublicWatchlistSearch';
import { useScrollCue } from '../hooks/useScrollCue';
import type {
  FilterMetadata,
  FilterState,
  PublicWatchlistHitResponse,
  QueryFlavor,
  VirtualWatchlistKind,
  VirtualWatchlistResponse,
  WatchlistLibraryResponse,
  WatchlistOperationApplyResponse,
  WatchlistOperationRequest,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
  WatchlistVisibility,
} from '../types/api';
import { CLIPBOARD_RESET_MS } from '../utils/constants';
import { buildTagTree, countNodeLists, type TagTreeNode } from '../utils/watchlistTagTree';
import { ConfirmDialog } from './ui/ConfirmDialog';
import { Modal } from './ui/Modal';
import { ScrollCue } from './ui/ScrollCue';
import { FriendsTab } from './FriendsTab';
import { MobileWatchlistSettings } from './MobileWatchlistSettings';
import { ShareWatchlistWithFriendsPanel } from './ShareWatchlistWithFriendsPanel';
import { WatchlistMixerTab, type WatchlistMixerPreset } from './WatchlistMixerTab';
import { WatchlistTagEditor } from './WatchlistTagEditor';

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
  onImportWatchlist?: (
    name: string,
    file: File,
    options?: { applyPersonalData?: boolean; overwriteConflicts?: boolean },
  ) => Promise<boolean>;
  onCreateEmptyWatchlist?: (name: string) => Promise<WatchlistResponse | null>;
  onUpdateWatchlistCsv?: (id: string, file: File) => Promise<boolean>;
  onChangeVisibility?: (id: string, visibility: WatchlistVisibility) => Promise<boolean>;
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
  onLeaveSharedWatchlist?: (id: string) => Promise<boolean>;
  onRefreshLibrary?: () => Promise<void> | void;
  friendsState?: ReturnType<typeof useFriends>;
  onOpenImport?: () => void;
  initialTab?: 'tree' | 'search' | 'mixer' | 'friends';
  initialMixerPreset?: WatchlistMixerPreset | null;
  filter?: FilterState;
  quickSearch?: string;
  filterMetadata?: FilterMetadata | null;
  queryFlavor?: QueryFlavor;
  effectiveWatchRegion?: string;
  subscriptionCount?: number;
  onFilterChange?: (next: FilterState) => void;
  onFilterReset?: () => void;
  onOpenWatchSettings?: () => void;
  onApplyWatchlistOperation?: (req: WatchlistOperationRequest) => Promise<WatchlistOperationApplyResponse | null>;
  closeDisabled?: boolean;
  apiClient?: ApiClient;
}

type TreeSourceKey = 'mine' | 'sharedWithMe' | 'subscribed' | 'official' | 'virtual';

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
  onCreateEmptyWatchlist,
  onUpdateWatchlistCsv,
  onChangeVisibility,
  onRenameWatchlist,
  onCloneWatchlist,
  onDeleteWatchlist,
  onSetWatchlistTags,
  onSubscribeByCode,
  onSubscribePublic,
  onUnsubscribe,
  onLeaveSharedWatchlist,
  onRefreshLibrary,
  friendsState,
  onOpenImport,
  initialTab,
  initialMixerPreset = null,
  filter,
  quickSearch,
  filterMetadata,
  queryFlavor,
  effectiveWatchRegion,
  subscriptionCount,
  onFilterChange,
  onFilterReset,
  onOpenWatchSettings,
  onApplyWatchlistOperation,
  closeDisabled = false,
  apiClient = api,
}: LibraryModalProps) {
  const { t, translateWatchlistName, formatNumber } = useI18n();
  const [activeTab, setActiveTab] = useState<'tree' | 'search' | 'mixer' | 'friends'>(
    isGuest ? 'search' : (initialTab ?? 'tree'),
  );
  const [mixerPreset, setMixerPreset] = useState<WatchlistMixerPreset | null>(initialMixerPreset);
  const [mixerFiltersOpen, setMixerFiltersOpen] = useState(false);

  const openMixerWithSource = (sourceId: string) => {
    setMixerPreset({ mode: 'COPY', sourceAId: sourceId, autoPreview: false });
    setActiveTab('mixer');
  };

  const [expandedSources, setExpandedSources] = useState<Record<TreeSourceKey, boolean>>({
    mine: true,
    sharedWithMe: true,
    subscribed: true,
    official: false,
    virtual: true,
  });
  const [expandedBuckets, setExpandedBuckets] = useState<Record<string, boolean>>({});

  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameDraft, setRenameDraft] = useState('');
  const [taggingId, setTaggingId] = useState<string | null>(null);
  const [sharingId, setSharingId] = useState<string | null>(null);
  const [mobileSettingsTarget, setMobileSettingsTarget] = useState<{
    id: string;
    canEdit: boolean;
    canPin: boolean;
  } | null>(null);
  const [shareCodeInput, setShareCodeInput] = useState('');
  const [subscribingCode, setSubscribingCode] = useState(false);
  const [createEmptyOpen, setCreateEmptyOpen] = useState(false);
  const [emptyName, setEmptyName] = useState('');
  const [creatingEmpty, setCreatingEmpty] = useState(false);
  const [updatingId, setUpdatingId] = useState<string | null>(null);
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [cloningId, setCloningId] = useState<string | null>(null);
  const [clonedId, setClonedId] = useState<string | null>(null);
  const [deleteConfirmTarget, setDeleteConfirmTarget] = useState<{ id: string; name: string } | null>(null);
  const [deleting, setDeleting] = useState(false);
  const updateInputRef = useRef<HTMLInputElement | null>(null);
  const copyTimerRef = useRef<number | null>(null);
  const cloneTimerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
      if (cloneTimerRef.current !== null) {
        window.clearTimeout(cloneTimerRef.current);
      }
    };
  }, []);

  const triggerUpdateCsv = (id: string) => {
    setUpdatingId(id);
    updateInputRef.current?.click();
  };

  const handleUpdateFile = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (file && updatingId && onUpdateWatchlistCsv) {
      await onUpdateWatchlistCsv(updatingId, file);
    }
    e.target.value = '';
    setUpdatingId(null);
  };

  const copyShareCode = async (id: string, code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      setCopiedId(id);
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
      copyTimerRef.current = window.setTimeout(() => setCopiedId(null), CLIPBOARD_RESET_MS);
    } catch {
      setCopiedId(null);
    }
  };

  const handleClone = async (id: string) => {
    if (cloningId === id) return false;
    setCloningId(id);
    try {
      const ok = await onCloneWatchlist(id);
      if (ok) {
        setClonedId(id);
        if (cloneTimerRef.current !== null) {
          window.clearTimeout(cloneTimerRef.current);
        }
        cloneTimerRef.current = window.setTimeout(() => setClonedId(null), CLIPBOARD_RESET_MS);
      }
      return ok;
    } finally {
      setCloningId((prev) => (prev === id ? null : prev));
    }
  };

  const requestDeleteWatchlist = (id: string, name: string) => {
    setDeleteConfirmTarget({ id, name });
    return Promise.resolve(false);
  };

  const confirmDeleteWatchlist = async () => {
    if (!deleteConfirmTarget || deleting) return;
    const target = deleteConfirmTarget;
    setDeleting(true);
    try {
      const ok = await onDeleteWatchlist(target.id, target.name);
      setDeleteConfirmTarget(null);
      if (ok && mobileSettingsTarget?.id === target.id) {
        setMobileSettingsTarget(null);
      }
    } finally {
      setDeleting(false);
    }
  };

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
  const bodyScrollRef = useRef<HTMLDivElement | null>(null);
  const {
    canScrollDown: showBodyScrollCue,
    updateScrollCue: updateBodyScrollCue,
    scheduleScrollCueUpdate: scheduleBodyScrollCueUpdate,
  } = useScrollCue({
    containerRef: bodyScrollRef,
  });

  const searchState = usePublicWatchlistSearch({
    enabled: activeTab === 'search',
    apiClient,
  });

  const mineLists = useMemo(
    () => library?.mine ?? watchlists.filter((w) => w.owned && !w.official),
    [library, watchlists],
  );
  const sharedWithMeLists = useMemo(
    () =>
      library?.sharedWithMe ??
      watchlists.filter((w) => !w.owned && !w.official && (Boolean(w.directlyShared) || w.visibility === 'FRIENDS')),
    [library, watchlists],
  );
  const subscribedLists = useMemo(
    () =>
      library?.subscribed ??
      watchlists.filter((w) => !w.owned && !w.official && !w.directlyShared && w.visibility !== 'FRIENDS'),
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

  useEffect(() => {
    updateBodyScrollCue();
  }, [activeTab, expandedSources, expandedBuckets, mineLists.length, sharedWithMeLists.length, subscribedLists.length, officialLists.length, searchState.community.length, updateBodyScrollCue]);

  const subscribedIds = useMemo(
    () => new Set(subscribedLists.map((w) => w.id)),
    [subscribedLists],
  );

  const mobileSettingsList = useMemo(() => {
    if (!mobileSettingsTarget) return null;
    return (
      [...mineLists, ...sharedWithMeLists, ...subscribedLists, ...officialLists].find(
        (item) => item.id === mobileSettingsTarget.id,
      ) ?? null
    );
  }, [mineLists, mobileSettingsTarget, officialLists, sharedWithMeLists, subscribedLists]);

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
    setSharingId(null);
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
    setSharingId(null);
    setTaggingId(list.id);
  };

  const toggleSharing = (list: WatchlistResponse) => {
    setRenamingId(null);
    setTaggingId(null);
    setSharingId((prev) => (prev === list.id ? null : list.id));
  };

  const saveTags = async (
    list: WatchlistResponse,
    nextTags: WatchlistTagResponse[],
    nextLinks: WatchlistTagLinkResponse[],
  ) => {
    const ok = await onSetWatchlistTags(
      list.id,
      list.name,
      list.tags ?? [],
      nextTags,
      list.tagLinks ?? [],
      nextLinks,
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
    const isSharing = sharingId === list.id;
    const shareCount = list.directShareCount ?? 0;

    return (
      <div
        key={list.id}
        role="treeitem"
        tabIndex={0}
        aria-selected={isSelected}
        className={`rounded border px-3.5 py-3 text-xs transition outline-none focus:ring-1 focus:ring-[#FF2A85] ${
          isSelected
            ? 'border-[#FF2A85] bg-[#FF1E8A]/15'
            : 'border-[#FF1E8A]/30 bg-[#090118]/80 hover:border-[#FF5CA8]/60'
        }`}
      >
        <div className="flex flex-wrap items-center justify-between gap-2.5">
          <div className="min-w-[180px] flex-1">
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
                className="flex w-full items-center gap-2 text-left text-sm font-semibold text-white hover:text-[#FF5CA8]"
              >
                <ListVideo className="h-4 w-4 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
                <span className="truncate">{translateWatchlistName(list.name, list.official)}</span>
                <span className="shrink-0 font-mono text-xs text-purple-300/80">
                  ({formatNumber(list.itemCount)})
                </span>
                {!list.owned && !list.official && list.ownerName && (
                  <span className="shrink-0 text-[11px] font-normal text-pink-200/75">
                    {t('library.byOwnerInline', { owner: list.ownerName })}
                  </span>
                )}
                {!list.owned && !list.official && list.canEdit && (
                  <span className="shrink-0 rounded border border-[#39FF14]/50 bg-[#39FF14]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#39FF14]">
                    {t('library.editorBadge')}
                  </span>
                )}
                {!list.owned && list.visibility === 'FRIENDS' && (
                  <span className="shrink-0 rounded bg-[#FF1E8A]/15 px-1.5 py-0.5 text-[10px] font-semibold text-[#FF8DC7]">
                    {t('library.friendsOnlyBadge')}
                  </span>
                )}
              </button>
            )}
          </div>

          <div className="flex shrink-0 items-center gap-1.5 sm:hidden">
            {canPin && (
              <button
                type="button"
                onClick={() => void onPinWatchlist(list.id, isPinned)}
                title={isPinned ? t('library.unpinAction') : t('library.pinAction')}
                aria-label={isPinned ? t('library.unpinAction') : t('library.pinAction')}
                aria-pressed={isPinned}
                className={`inline-flex items-center justify-center rounded border p-2 transition ${
                  isPinned
                    ? 'border-[#FF2A85] bg-[#FF1E8A]/25 text-[#FF5CA8]'
                    : 'border-pink-500/35 text-pink-200/85 hover:border-[#FF5CA8] hover:text-white'
                }`}
              >
                <Pin className="h-4 w-4" aria-hidden="true" />
              </button>
            )}
            <button
              type="button"
              onClick={() => setMobileSettingsTarget({ id: list.id, canEdit, canPin })}
              title={t('library.settingsAction')}
              aria-label={`${t('library.settingsAction')}: ${translateWatchlistName(list.name, list.official)}`}
              className="inline-flex items-center justify-center rounded border border-pink-500/40 bg-[#14062B]/80 p-2 text-pink-200 transition hover:border-[#FF5CA8] hover:text-white"
            >
              <Settings className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>

          {canEdit && (
            <button
              type="button"
              onClick={() => void requestDeleteWatchlist(list.id, list.name)}
              title={t('library.deleteAction')}
              aria-label={t('library.deleteAction')}
              className="ml-auto hidden shrink-0 items-center gap-1.5 rounded border border-[#FF2E54]/45 px-2.5 py-1.5 text-xs font-semibold text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white sm:inline-flex"
            >
              <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('library.deleteAction')}</span>
            </button>
          )}
        </div>

        <div className="mt-2.5 hidden flex-wrap items-center gap-1.5 text-xs sm:flex">
          {canPin && (
            <button
              type="button"
              onClick={() => void onPinWatchlist(list.id, isPinned)}
              title={isPinned ? t('library.unpinAction') : t('library.pinAction')}
              aria-label={isPinned ? t('library.unpinAction') : t('library.pinAction')}
              aria-pressed={isPinned}
              className={`inline-flex items-center gap-1.5 rounded border px-2.5 py-1.5 text-xs font-semibold transition ${
                isPinned
                  ? 'border-[#FF2A85] bg-[#FF1E8A]/25 text-[#FF5CA8]'
                  : 'border-pink-500/35 text-pink-200/85 hover:border-[#FF5CA8] hover:text-white'
              }`}
            >
              <Pin className="h-3.5 w-3.5" aria-hidden="true" />
              <span className="hidden sm:inline">{isPinned ? t('library.unpinAction') : t('library.pinAction')}</span>
            </button>
          )}
          <button
            type="button"
            disabled={cloningId === list.id}
            onClick={() => void handleClone(list.id)}
            title={clonedId === list.id ? t('library.clonedAction') : t('library.cloneAction')}
            aria-label={clonedId === list.id ? t('library.clonedAction') : t('library.cloneAction')}
            className={`inline-flex items-center gap-1.5 rounded border px-2.5 py-1.5 text-xs font-semibold transition disabled:opacity-50 ${
              clonedId === list.id
                ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14]'
                : 'border-pink-500/35 text-pink-200/85 hover:border-[#FF5CA8] hover:text-white'
            }`}
          >
            {clonedId === list.id ? (
              <Check className="h-3.5 w-3.5" aria-hidden="true" />
            ) : (
              <Copy className="h-3.5 w-3.5" aria-hidden="true" />
            )}
            <span className="hidden sm:inline">
              {clonedId === list.id ? t('library.clonedAction') : t('library.cloneAction')}
            </span>
          </button>
          {!isGuest && onApplyWatchlistOperation && (
            <button
              type="button"
              onClick={() => openMixerWithSource(list.id)}
              title={t('library.mixAction')}
              aria-label={`${t('library.mixAction')}: ${translateWatchlistName(list.name, list.official)}`}
              className="inline-flex items-center gap-1.5 rounded border border-[#00E5FF]/40 px-2.5 py-1.5 text-xs font-semibold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15"
            >
              <Layers className="h-3.5 w-3.5" aria-hidden="true" />
              <span className="hidden sm:inline">{t('library.mixAction')}</span>
            </button>
          )}
          {canEdit && (
            <>
              {onUpdateWatchlistCsv && (
                <button
                  type="button"
                  onClick={() => triggerUpdateCsv(list.id)}
                  title="Update watchlist from CSV"
                  aria-label={`Update ${list.name} from CSV`}
                  className="inline-flex items-center gap-1.5 rounded border border-pink-500/35 px-2.5 py-1.5 text-xs font-semibold text-pink-200/85 transition hover:border-[#FF5CA8] hover:text-white"
                >
                  <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                  <span className="hidden sm:inline">CSV</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => startRename(list)}
                title={t('library.renameAction')}
                aria-label={t('library.renameAction')}
                className="inline-flex items-center gap-1.5 rounded border border-pink-500/35 px-2.5 py-1.5 text-xs font-semibold text-pink-200/85 transition hover:border-[#FF5CA8] hover:text-white"
              >
                <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                <span className="hidden sm:inline">{t('library.renameAction')}</span>
              </button>
              <button
                type="button"
                onClick={() => startTagging(list)}
                title={t('library.tagsAction')}
                aria-label={t('library.tagsAction')}
                className="inline-flex items-center gap-1.5 rounded border border-pink-500/35 px-2.5 py-1.5 text-xs font-semibold text-pink-200/85 transition hover:border-[#FF5CA8] hover:text-white"
              >
                <Tag className="h-3.5 w-3.5" aria-hidden="true" />
                <span className="hidden sm:inline">{t('library.tagsAction')}</span>
              </button>
              {friendsState && (
                <button
                  type="button"
                  onClick={() => toggleSharing(list)}
                  aria-expanded={isSharing}
                  title={t('library.shareWithFriendsAction')}
                  aria-label={`${t('library.shareWithFriendsAction')}: ${list.name}`}
                  className={`inline-flex items-center gap-1.5 rounded border px-2.5 py-1.5 text-xs font-semibold transition ${
                    isSharing || shareCount > 0
                      ? 'border-[#FF2A85] bg-[#FF1E8A]/20 text-[#FF8DC7]'
                      : 'border-pink-500/35 text-pink-200/85 hover:border-[#FF5CA8] hover:text-white'
                  }`}
                >
                  <Users className="h-3.5 w-3.5" aria-hidden="true" />
                  <span className="hidden sm:inline">{t('library.shareWithFriendsAction')}</span>
                  {shareCount > 0 && (
                    <span className="font-mono text-[10px]">({shareCount})</span>
                  )}
                </button>
              )}
            </>
          )}
          {!canEdit && list.directlyShared && onLeaveSharedWatchlist && (
            <button
              type="button"
              onClick={() => void onLeaveSharedWatchlist(list.id)}
              title={t('library.leaveSharedAction')}
              aria-label={`${t('library.leaveSharedAction')}: ${list.name}`}
              className="inline-flex items-center gap-1.5 rounded border border-[#FF2E54]/45 px-2.5 py-1.5 text-xs font-semibold text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white"
            >
              <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
              <span className="hidden sm:inline">{t('library.leaveSharedAction')}</span>
            </button>
          )}
        </div>

        {canEdit && onChangeVisibility && !isTagging && (
          <div className="mt-2 hidden flex-wrap items-center gap-1.5 text-xs sm:flex">
              <div className="flex items-center gap-1.5">
                {(['PRIVATE', 'FRIENDS', 'PUBLIC'] as const).map((vis) => {
                  const active = list.visibility === vis;
                  return (
                    <button
                      key={vis}
                      type="button"
                      aria-pressed={active}
                      onClick={() => void onChangeVisibility(list.id, vis)}
                      className={`inline-flex items-center gap-1.5 rounded px-2.5 py-1.5 font-bold transition ${
                        active ? 'bg-[#FF2A85] text-white' : 'bg-[#090118]/70 text-pink-200/75 hover:text-white'
                      }`}
                    >
                      {vis === 'PRIVATE' && <Lock className="h-3.5 w-3.5" aria-hidden="true" />}
                      {vis === 'FRIENDS' && <Users className="h-3.5 w-3.5" aria-hidden="true" />}
                      {vis === 'PUBLIC' && <Globe className="h-3.5 w-3.5" aria-hidden="true" />}
                      <span>
                        {vis === 'PRIVATE'
                          ? t('watchlist.visPrivate')
                          : vis === 'FRIENDS'
                            ? t('watchlist.visFriends')
                            : t('watchlist.visPublic')}
                      </span>
                    </button>
                  );
                })}
              </div>
              {list.shareCode && (
                <button
                  type="button"
                  onClick={() => void copyShareCode(list.id, list.shareCode ?? '')}
                  title="Copy share code"
                  className="inline-flex items-center gap-1.5 rounded border border-[#FF5CA8]/45 bg-[#FF1E8A]/15 px-2.5 py-1.5 font-mono text-xs font-bold text-[#FF8DC7] hover:bg-[#FF1E8A]/25"
                >
                  <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{copiedId === list.id ? t('watchlist.copied') : list.shareCode}</span>
                </button>
              )}
          </div>
        )}

        {(list.tags?.length ?? 0) > 0 && !isTagging && (
          <div className="mt-1.5 flex flex-wrap gap-1">
            {list.tags?.map((tag) => (
              <span
                key={tag.slug}
                className="rounded bg-[#090118] px-1.5 py-0.5 text-[10px] lowercase text-[#FF8DC7] border border-[#FF1E8A]/35"
              >
                {tag.label}
              </span>
            ))}
          </div>
        )}

        {isTagging && (
          <div className="mt-2 hidden sm:block">
            <WatchlistTagEditor
              key={list.id}
              initialTags={list.tags ?? []}
              initialTagLinks={list.tagLinks ?? []}
              onSave={(nextTags, nextLinks) => saveTags(list, nextTags, nextLinks)}
              onCancel={() => setTaggingId(null)}
              saveLabel={t('library.saveTags')}
              apiClient={apiClient}
            />
          </div>
        )}

        {isSharing && friendsState && (
          <div className="mt-2 hidden sm:block">
            <ShareWatchlistWithFriendsPanel
              watchlist={list}
              friends={friendsState.friends}
              onClose={() => setSharingId(null)}
              onOpenFriendsTab={() => {
                setSharingId(null);
                setActiveTab('friends');
              }}
              onSharesChanged={onRefreshLibrary}
              apiClient={apiClient}
            />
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
          className="flex items-center gap-1.5 py-0.5 text-sm font-semibold text-pink-200 hover:text-white focus:outline-none focus:ring-1 focus:ring-[#FF2A85]"
        >
          {bucketOpen ? (
            <ChevronDown className="h-4 w-4 text-[#FF5CA8]" />
          ) : (
            <ChevronRight className="h-4 w-4 text-[#FF5CA8]" />
          )}
          <span className="lowercase">{node.label}</span>
          <span className="font-mono text-xs text-pink-300/75">({totalCount})</span>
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
        <div className="flex items-center justify-between gap-2">
          <button
            type="button"
            role="treeitem"
            aria-expanded={isOpen}
            onClick={() => toggleSource(key)}
            className="flex min-w-0 flex-1 items-center gap-2 rounded px-1.5 py-1.5 text-left text-sm font-bold uppercase tracking-wider text-[#FF5CA8] hover:bg-[#FF1E8A]/10 focus:outline-none focus:ring-1 focus:ring-[#FF2A85]"
          >
            {isOpen ? <ChevronDown className="h-4 w-4 shrink-0" /> : <ChevronRight className="h-4 w-4 shrink-0" />}
            <span>{label}</span>
            <span className="font-mono text-xs text-pink-300/75">({lists.length})</span>
          </button>
          {key === 'mine' && onCreateEmptyWatchlist && (
            <button
              type="button"
              aria-expanded={createEmptyOpen}
              onClick={() => {
                setCreateEmptyOpen((open) => !open);
              }}
              className="inline-flex shrink-0 items-center gap-1 rounded border-2 border-[#FF1E8A] bg-[#FF1E8A]/15 px-2.5 py-1 text-xs font-bold text-[#FF5CA8] transition hover:bg-[#FF1E8A] hover:text-white"
            >
              {createEmptyOpen ? (
                <X className="h-3.5 w-3.5" aria-hidden="true" />
              ) : (
                <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              )}
              <span>{createEmptyOpen ? t('common.cancel') : t('library.createEmptyButton')}</span>
            </button>
          )}
        </div>

        {key === 'mine' && createEmptyOpen && onCreateEmptyWatchlist && (
          <form
            onSubmit={async (e: FormEvent) => {
              e.preventDefault();
              if (!emptyName.trim() || creatingEmpty) return;
              setCreatingEmpty(true);
              try {
                const created = await onCreateEmptyWatchlist(emptyName.trim());
                if (created) {
                  setEmptyName('');
                  setCreateEmptyOpen(false);
                }
              } finally {
                setCreatingEmpty(false);
              }
            }}
            className="ml-4 grid gap-2 rounded border-2 border-[#FF1E8A]/60 bg-[#090118] p-3 sm:grid-cols-[1fr_auto]"
          >
            <input
              type="text"
              aria-label={t('library.createEmptyPlaceholder')}
              value={emptyName}
              onChange={(e) => setEmptyName(e.target.value)}
              placeholder={t('library.createEmptyPlaceholder')}
              className="rounded border-2 border-[#FF1E8A]/50 bg-[#090118] px-3 py-1.5 text-xs text-white placeholder-pink-300/45 focus:border-[#FF2A85] focus:outline-none"
            />
            <button
              type="submit"
              disabled={creatingEmpty || !emptyName.trim()}
              className="rounded border-2 border-[#FF1E8A] bg-[#FF1E8A] px-4 py-1.5 text-xs font-extrabold text-white transition hover:brightness-110 disabled:opacity-40"
            >
              {t('library.createEmptySubmit')}
            </button>
          </form>
        )}

        {isOpen && (
          <div role="group" className="ml-4 space-y-2 border-l border-[#FF1E8A]/35 pl-3">
            {lists.length === 0 ? (
              <div className="space-y-2">
                <p className="text-[11px] text-pink-200/60">{t('library.emptySection')}</p>
                {key === 'mine' && !isGuest && onOpenImport && (
                  <div className="rounded border border-[#00E5FF]/40 bg-[#061326]/70 px-3 py-2 text-[11px] text-cyan-100/90">
                    <p>{t('library.emptyMineHint')}</p>
                    <button
                      type="button"
                      onClick={onOpenImport}
                      className="mt-1.5 inline-flex items-center gap-1.5 rounded border border-[#00E5FF]/70 bg-[#00E5FF]/15 px-2.5 py-1 text-[11px] font-bold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#090118]"
                    >
                      <Upload className="h-3 w-3" aria-hidden="true" />
                      <span>{t('library.importButton')}</span>
                    </button>
                  </div>
                )}
              </div>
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
                {!hit.official && (
                  isSub ? (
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
                  )
                )}
                <button
                  type="button"
                  disabled={cloningId === hit.id}
                  onClick={() => void handleClone(hit.id)}
                  title={clonedId === hit.id ? t('library.clonedAction') : t('library.cloneAction')}
                  aria-label={clonedId === hit.id ? t('library.clonedAction') : t('library.cloneAction')}
                  className={`rounded border p-1 transition disabled:opacity-50 ${
                    clonedId === hit.id
                      ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14]'
                      : 'border-pink-500/35 text-pink-200 hover:border-[#FF5CA8] hover:text-white'
                  }`}
                >
                  {clonedId === hit.id ? (
                    <Check className="h-3.5 w-3.5" aria-hidden="true" />
                  ) : (
                    <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                  )}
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
                className={`rounded border px-1.5 py-0.5 text-[10px] lowercase transition ${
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
      closeDisabled={closeDisabled || mixerFiltersOpen}
      wrapperClassName="w-full max-w-5xl"
      panelClassName="neo-panel-pink h-[88dvh] sm:h-[78dvh] w-full !p-3.5 sm:!p-5 text-white"
    >
      <div
        className={`${
          mobileSettingsList ? 'hidden sm:flex' : 'flex'
        } items-center justify-between gap-3 border-b border-[#FF1E8A]/35 pb-3`}
      >
        <div className="flex items-center gap-2.5">
          {!mobileSettingsList && (
            <button
              type="button"
              onClick={onClose}
              aria-label={t('common.back')}
              className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-pink-500/40 bg-[#090118]/90 text-pink-100 transition active:scale-95 hover:border-[#FF5CA8] hover:text-white sm:hidden"
            >
              <ArrowLeft className="h-5 w-5" aria-hidden="true" />
            </button>
          )}
          <FolderOpen className="h-4 w-4 text-[#FF5CA8]" aria-hidden="true" />
          <h2 id="library-modal-title" className="font-display text-base font-bold text-[#FF5CA8]">
            {isGuest ? t('library.guestSearchButton') : t('library.modalTitle')}
          </h2>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label={t('common.close')}
          className="hidden sm:inline-flex rounded border border-pink-500/40 p-1 text-pink-200 hover:border-[#FF2E54] hover:text-[#FF2E54]"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      {!isGuest && !mobileSettingsList && (
        <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-b border-[#FF1E8A]/25 pb-2 text-xs font-bold">
          <div className="flex gap-2">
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
            {onApplyWatchlistOperation && (
              <button
                type="button"
                onClick={() => setActiveTab('mixer')}
                className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 transition ${
                  activeTab === 'mixer'
                    ? 'bg-[#00E5FF] text-[#061326]'
                    : 'text-cyan-200/85 hover:bg-[#00E5FF]/15 hover:text-[#00E5FF]'
                }`}
              >
                <Layers className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('library.tabMixer')}</span>
              </button>
            )}
            {friendsState && (
              <button
                type="button"
                onClick={() => setActiveTab('friends')}
                className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 transition ${
                  activeTab === 'friends'
                    ? 'bg-[#FF2A85] text-white'
                    : 'text-pink-200/80 hover:bg-[#FF1E8A]/15 hover:text-white'
                }`}
              >
                <Users className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('library.tabFriends')}</span>
                {friendsState.incomingRequests.length > 0 && (
                  <span className="rounded-full bg-[#39FF14] px-1.5 py-0.2 font-mono text-[10px] font-extrabold text-[#090118]">
                    {friendsState.incomingRequests.length}
                  </span>
                )}
              </button>
            )}
          </div>

          {activeTab === 'tree' && onOpenImport && (
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={onOpenImport}
                className="inline-flex items-center gap-1.5 rounded border-2 border-[#00E5FF]/70 bg-[#061326] px-3 py-1 text-xs font-bold text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15"
              >
                <Upload className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('library.importButton')}</span>
              </button>
            </div>
          )}
        </div>
      )}

      <input
        ref={updateInputRef}
        type="file"
        accept=".csv,text/csv"
        aria-label="Update watchlist CSV file"
        onChange={handleUpdateFile}
        className="hidden"
      />

      {mobileSettingsList && mobileSettingsTarget ? (
        <MobileWatchlistSettings
          list={mobileSettingsList}
          canEdit={mobileSettingsTarget.canEdit}
          canPin={mobileSettingsTarget.canPin}
          copied={copiedId === mobileSettingsList.id}
          cloning={cloningId === mobileSettingsList.id}
          cloned={clonedId === mobileSettingsList.id}
          friends={friendsState?.friends}
          onBack={() => setMobileSettingsTarget(null)}
          onPinWatchlist={onPinWatchlist}
          onUpdateWatchlistCsv={onUpdateWatchlistCsv ? triggerUpdateCsv : undefined}
          onChangeVisibility={onChangeVisibility}
          onRenameWatchlist={onRenameWatchlist}
          onCloneWatchlist={handleClone}
          onDeleteWatchlist={requestDeleteWatchlist}
          onSetWatchlistTags={onSetWatchlistTags}
          onCopyShareCode={copyShareCode}
          onLeaveSharedWatchlist={onLeaveSharedWatchlist}
          onOpenFriendsTab={
            friendsState
              ? () => {
                  setMobileSettingsTarget(null);
                  setActiveTab('friends');
                }
              : undefined
          }
          onSharesChanged={onRefreshLibrary}
          apiClient={apiClient}
        />
      ) : activeTab === 'friends' && !isGuest && friendsState ? (
        <div className="mt-3 min-h-0 flex-1">
          <FriendsTab
            friendCode={friendsState.friendCode}
            friends={friendsState.friends}
            incomingRequests={friendsState.incomingRequests}
            outgoingRequests={friendsState.outgoingRequests}
            loading={friendsState.loading}
            error={friendsState.error}
            onSendRequest={friendsState.sendRequest}
            onAcceptRequest={friendsState.acceptRequest}
            onDeclineRequest={friendsState.declineRequest}
            onRemoveFriend={friendsState.removeFriend}
            onRegenerateCode={friendsState.regenerateCode}
          />
        </div>
      ) : (
        <div className="relative mt-3 flex min-h-0 flex-1 flex-col">
        <div
          ref={bodyScrollRef}
          onScroll={scheduleBodyScrollCueUpdate}
          className="min-h-0 flex-1 overflow-y-auto scrollbar-none pb-6 pr-1"
        >
        {activeTab === 'tree' && !isGuest ? (
          <div
            ref={treeRef}
            role="tree"
            aria-label={t('library.modalTitle')}
            onKeyDown={handleTreeKeyDown}
            className="space-y-3"
          >
            {renderSourceBranch('mine', t('library.sourceMine'), mineLists, true, true)}
            {renderSourceBranch('sharedWithMe', t('library.sourceSharedWithMe'), sharedWithMeLists, false, true)}
            {renderSourceBranch('subscribed', t('library.sourceSubscribed'), subscribedLists, false, true)}
            {renderSourceBranch('official', t('library.sourceOfficial'), officialLists, false, true)}

            <div className="space-y-1.5">
              <button
                type="button"
                role="treeitem"
                aria-expanded={expandedSources.virtual}
                onClick={() => toggleSource('virtual')}
                className="flex w-full items-center gap-2 rounded px-1.5 py-1.5 text-left text-sm font-bold uppercase tracking-wider text-[#FF5CA8] hover:bg-[#FF1E8A]/10 focus:outline-none focus:ring-1 focus:ring-[#FF2A85]"
              >
                {expandedSources.virtual ? (
                  <ChevronDown className="h-4 w-4" />
                ) : (
                  <ChevronRight className="h-4 w-4" />
                )}
                <span>{t('library.sourceVirtual')}</span>
                <span className="font-mono text-xs text-pink-300/75">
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
                        className={`flex items-center justify-between gap-2 rounded border px-3.5 py-3 text-sm outline-none focus:ring-1 focus:ring-[#FF2A85] ${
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
                          className="flex min-w-0 flex-1 items-center gap-2 text-left font-semibold text-white hover:text-[#FF5CA8]"
                        >
                          <Eye className="h-4 w-4 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
                          <span className="truncate">{virtualLabel(v.kind)}</span>
                          <span className="font-mono text-[10px] text-pink-300/80">
                            ({formatNumber(v.itemCount)})
                          </span>
                          <span className="rounded bg-[#FF1E8A]/15 px-1.5 py-0.5 text-[10px] font-normal text-[#FF8DC7]">
                            {t('library.readOnlyBadge')}
                          </span>
                        </button>
                        <div className="flex items-center gap-1.5">
                          {onApplyWatchlistOperation && (
                            <button
                              type="button"
                              onClick={() => openMixerWithSource(v.id)}
                              title={t('library.mixAction')}
                              aria-label={`${t('library.mixAction')}: ${virtualLabel(v.kind)}`}
                              className="rounded border border-[#00E5FF]/40 p-1 text-[#00E5FF] transition hover:border-[#00E5FF] hover:bg-[#00E5FF]/15"
                            >
                              <Layers className="h-3 w-3" aria-hidden="true" />
                            </button>
                          )}
                          <button
                            type="button"
                            disabled={cloningId === v.id}
                            onClick={() => void handleClone(v.id)}
                            title={clonedId === v.id ? t('library.clonedAction') : t('library.cloneAction')}
                            aria-label={clonedId === v.id ? t('library.clonedAction') : t('library.cloneAction')}
                            className={`rounded border p-1 transition disabled:opacity-50 ${
                              clonedId === v.id
                                ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14]'
                                : 'border-pink-500/35 text-pink-200/80 hover:border-[#FF5CA8] hover:text-white'
                            }`}
                          >
                            {clonedId === v.id ? (
                              <Check className="h-3 w-3" aria-hidden="true" />
                            ) : (
                              <Copy className="h-3 w-3" aria-hidden="true" />
                            )}
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>
        ) : activeTab === 'mixer' && !isGuest && onApplyWatchlistOperation ? (
          <WatchlistMixerTab
            mineLists={mineLists}
            sharedWithMeLists={sharedWithMeLists}
            subscribedLists={subscribedLists}
            officialLists={officialLists}
            virtualLists={effectiveVirtual}
            selectedWatchlistId={selectedWatchlistId}
            preset={mixerPreset}
            filter={filter}
            quickSearch={quickSearch}
            filterMetadata={filterMetadata}
            queryFlavor={queryFlavor}
            effectiveWatchRegion={effectiveWatchRegion}
            subscriptionCount={subscriptionCount}
            onFilterChange={onFilterChange}
            onFilterReset={onFilterReset}
            onOpenWatchSettings={onOpenWatchSettings}
            onFiltersModalOpenChange={setMixerFiltersOpen}
            onApplyOperation={onApplyWatchlistOperation}
            onAppliedClose={onClose}
            apiClient={apiClient}
          />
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
                {isGuest && searchState.official.length > 0 && (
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
                  {searchState.community.length === 0 && (!isGuest || searchState.official.length === 0) ? (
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
        <ScrollCue
          visible={showBodyScrollCue && activeTab !== 'mixer'}
          iconClassName="h-4 w-4 animate-bounce text-[#FF5CA8]"
          testId="library-scroll-cue"
        />
      </div>
      )}

      {deleteConfirmTarget && (
        <ConfirmDialog
          title={t('library.confirmDeleteTitle')}
          description={t('library.confirmDeleteDesc', { name: deleteConfirmTarget.name })}
          confirmLabel={t('library.deleteAction')}
          busy={deleting}
          onConfirm={confirmDeleteWatchlist}
          onCancel={() => {
            if (!deleting) setDeleteConfirmTarget(null);
          }}
        />
      )}
    </Modal>
  );
}
