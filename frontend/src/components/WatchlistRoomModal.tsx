import { memo, useCallback, useEffect, useId, useRef, useState, type FormEvent } from 'react';
import {
  Check,
  Film,
  Lock,
  LockOpen,
  MessageSquare,
  Pencil,
  RotateCcw,
  Search,
  Sparkles,
  Star,
  ThumbsUp,
  Trash2,
  X,
} from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import type { RoomSuggestionFilter } from '../api/roomsApi';
import { useDebouncedValue } from '../hooks/useDebouncedValue';
import { useScrollCue } from '../hooks/useScrollCue';
import { useWatchlistRoom } from '../hooks/useWatchlistRoom';
import { useI18n } from '../i18n';
import type {
  CatalogSearchItemResponse,
  MediaItemResponse,
  ResolveSuggestionResponse,
  SuggestionResolutionAction,
  WatchlistCommentResponse,
  WatchlistResponse,
  WatchlistSuggestionResponse,
} from '../types/api';
import { isAbortError } from '../utils/errors';
import { buildTmdbImageUrl } from '../utils/tmdb';
import { ConfirmDialog } from './ui/ConfirmDialog';
import { Modal } from './ui/Modal';
import { ScrollCue } from './ui/ScrollCue';

const MAX_NOTE_LENGTH = 300;
const MAX_COMMENT_LENGTH = 1000;

const DATE_FORMATTERS = new Map<string, Intl.DateTimeFormat>();

function formatRoomTimestamp(iso: string, locale: string): string {
  let formatter = DATE_FORMATTERS.get(locale);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat(locale === 'ca' ? 'ca-ES' : 'en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
    });
    DATE_FORMATTERS.set(locale, formatter);
  }
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? '' : formatter.format(date);
}

interface SuggestionRowProps {
  suggestion: WatchlistSuggestionResponse;
  isGuest: boolean;
  roomsEnabled: boolean;
  busyKey: string | null;
  locale: string;
  onToggleVote: (suggestionId: string) => void;
  onResolve: (suggestion: WatchlistSuggestionResponse, action: SuggestionResolutionAction) => void;
  onRequestDelete: (suggestion: WatchlistSuggestionResponse) => void;
  onOpenTitle?: (media: MediaItemResponse) => void;
}

const SuggestionRow = memo(function SuggestionRow({
  suggestion,
  isGuest,
  roomsEnabled,
  busyKey,
  locale,
  onToggleVote,
  onResolve,
  onRequestDelete,
  onOpenTitle,
}: SuggestionRowProps) {
  const { t } = useI18n();
  const posterUrl = buildTmdbImageUrl(suggestion.media.posterPath, 'w342');
  const isPending = suggestion.status === 'PENDING';
  const canVote = !isGuest && roomsEnabled && isPending;
  const isBusy =
    busyKey === `resolve:${suggestion.id}` || busyKey === `delete-suggestion:${suggestion.id}`;

  return (
    <article className="flex gap-3 rounded-lg border border-purple-500/30 bg-[#090118]/90 p-3 transition hover:border-purple-400/50">
      <div className="h-20 w-14 shrink-0 overflow-hidden rounded border border-purple-500/35 bg-[#14062B]">
        {posterUrl ? (
          <img
            src={posterUrl}
            alt={suggestion.media.title}
            loading="lazy"
            decoding="async"
            className="h-full w-full object-cover"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center text-purple-300/40">
            <Film className="h-5 w-5" aria-hidden="true" />
          </div>
        )}
      </div>

      <div className="min-w-0 flex-1 space-y-1.5">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-1.5">
              {onOpenTitle ? (
                <button
                  type="button"
                  onClick={() => onOpenTitle(suggestion.media)}
                  className="truncate text-left text-sm font-bold text-white transition hover:text-[#FFE600]"
                >
                  {suggestion.media.title}
                </button>
              ) : (
                <span className="truncate text-sm font-bold text-white">
                  {suggestion.media.title}
                </span>
              )}
              {suggestion.media.releaseYear && (
                <span className="text-xs font-medium text-purple-200/70">
                  ({suggestion.media.releaseYear})
                </span>
              )}
              {suggestion.media.rating !== null && (
                <span className="inline-flex items-center gap-0.5 text-xs font-bold text-[#FFE600]">
                  <Star className="h-3 w-3 fill-[#FFE600]" aria-hidden="true" />
                  {suggestion.media.rating.toFixed(1)}
                </span>
              )}
            </div>

            <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-[11px] text-purple-200/65">
              <span>{t('room.suggestedBy', { author: suggestion.authorName })}</span>
              <span>·</span>
              <span>{formatRoomTimestamp(suggestion.createdAt, locale)}</span>
              {suggestion.status === 'ACCEPTED' && (
                <span className="rounded border border-[#39FF14]/50 bg-[#39FF14]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#39FF14]">
                  {t('room.statusAccepted')}
                </span>
              )}
              {suggestion.status === 'DISMISSED' && (
                <span className="rounded border border-purple-400/35 bg-purple-950/60 px-1.5 py-0.5 text-[10px] font-bold text-purple-200/75">
                  {t('room.statusDismissed')}
                </span>
              )}
              {suggestion.alreadyInWatchlist && isPending && (
                <span className="rounded border border-[#00E5FF]/45 bg-[#061326] px-1.5 py-0.5 text-[10px] font-bold text-[#00E5FF]">
                  {t('room.alreadyInListBadge')}
                </span>
              )}
            </div>
          </div>

          <button
            type="button"
            disabled={!canVote}
            onClick={() => onToggleVote(suggestion.id)}
            aria-pressed={suggestion.viewerVoted}
            aria-label={
              suggestion.viewerVoted ? t('room.removeUpvoteAction') : t('room.upvoteAction')
            }
            className={`inline-flex shrink-0 items-center gap-1.5 rounded-md border px-2.5 py-1 text-xs font-bold transition ${
              suggestion.viewerVoted
                ? 'border-[#39FF14] bg-[#39FF14] text-[#090118]'
                : 'border-purple-400/45 bg-[#14062B] text-purple-100 hover:border-[#39FF14] hover:text-[#39FF14]'
            } disabled:cursor-not-allowed disabled:opacity-50`}
          >
            <ThumbsUp className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{suggestion.voteCount}</span>
          </button>
        </div>

        {suggestion.note && (
          <p className="whitespace-pre-wrap break-words text-xs text-purple-100/90">
            {suggestion.note}
          </p>
        )}

        {(suggestion.canModerate || suggestion.canWithdraw) && (
          <div className="flex flex-wrap items-center gap-1.5 pt-1">
            {suggestion.canModerate && isPending && (
              <>
                <button
                  type="button"
                  disabled={isBusy}
                  onClick={() => onResolve(suggestion, 'ACCEPT')}
                  className="inline-flex items-center gap-1 rounded border border-[#39FF14]/55 bg-[#090118] px-2.5 py-1 text-[11px] font-bold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118] disabled:opacity-45"
                >
                  <Check className="h-3 w-3" aria-hidden="true" />
                  <span>{t('room.acceptAction')}</span>
                </button>
                <button
                  type="button"
                  disabled={isBusy}
                  onClick={() => onResolve(suggestion, 'DISMISS')}
                  className="inline-flex items-center gap-1 rounded border border-purple-400/40 bg-[#090118] px-2.5 py-1 text-[11px] font-bold text-purple-200/85 transition hover:border-[#FF2E54] hover:text-[#FF2E54] disabled:opacity-45"
                >
                  <X className="h-3 w-3" aria-hidden="true" />
                  <span>{t('room.dismissAction')}</span>
                </button>
              </>
            )}

            {suggestion.canModerate && !isPending && (
              <button
                type="button"
                disabled={isBusy}
                onClick={() => onResolve(suggestion, 'REOPEN')}
                className="inline-flex items-center gap-1 rounded border border-[#00E5FF]/45 bg-[#061326] px-2.5 py-1 text-[11px] font-bold text-[#00E5FF] transition hover:border-[#00E5FF] disabled:opacity-45"
              >
                <RotateCcw className="h-3 w-3" aria-hidden="true" />
                <span>{t('room.reopenAction')}</span>
              </button>
            )}

            {suggestion.canWithdraw && (
              <button
                type="button"
                disabled={isBusy}
                onClick={() => onRequestDelete(suggestion)}
                className="inline-flex items-center gap-1 rounded border border-[#FF2E54]/45 bg-[#090118] px-2 py-1 text-[11px] font-bold text-[#FF6B84] transition hover:border-[#FF2E54] hover:text-[#FF2E54] disabled:opacity-45"
              >
                <Trash2 className="h-3 w-3" aria-hidden="true" />
                <span>
                  {suggestion.canModerate && !isPending
                    ? t('room.deleteAction')
                    : t('room.withdrawAction')}
                </span>
              </button>
            )}
          </div>
        )}
      </div>
    </article>
  );
});

interface CommentRowProps {
  comment: WatchlistCommentResponse;
  locale: string;
  busyKey: string | null;
  onUpdate: (commentId: string, body: string) => Promise<WatchlistCommentResponse | null>;
  onRequestDelete: (comment: WatchlistCommentResponse) => void;
}

const CommentRow = memo(function CommentRow({
  comment,
  locale,
  busyKey,
  onUpdate,
  onRequestDelete,
}: CommentRowProps) {
  const { t } = useI18n();
  const [editing, setEditing] = useState(false);
  const [draft, setDraft] = useState(comment.body);
  const isBusy =
    busyKey === `edit-comment:${comment.id}` || busyKey === `delete-comment:${comment.id}`;

  const handleSave = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = draft.trim();
    if (!trimmed) return;
    const saved = await onUpdate(comment.id, trimmed);
    if (saved) {
      setEditing(false);
    }
  };

  return (
    <article className="rounded-lg border border-purple-500/25 bg-[#090118]/90 p-3 space-y-1.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-1.5 text-xs">
          <span className="font-bold text-white">{comment.authorName}</span>
          {comment.authorIsOwner && (
            <span className="rounded border border-[#FF7A00]/50 bg-[#FF7A00]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#FF9E44]">
              {t('room.ownerBadge')}
            </span>
          )}
          {comment.authorIsAdmin && (
            <span className="rounded border border-[#00E5FF]/50 bg-[#061326] px-1.5 py-0.5 text-[10px] font-bold text-[#00E5FF]">
              {t('room.adminBadge')}
            </span>
          )}
          <span className="text-[11px] text-purple-200/60">
            {formatRoomTimestamp(comment.createdAt, locale)}
          </span>
          {comment.edited && (
            <span className="text-[10px] italic text-purple-200/50">
              ({t('room.editedBadge')})
            </span>
          )}
        </div>

        {(comment.canEdit || comment.canDelete) && !editing && (
          <div className="flex items-center gap-1">
            {comment.canEdit && (
              <button
                type="button"
                disabled={isBusy}
                onClick={() => {
                  setDraft(comment.body);
                  setEditing(true);
                }}
                aria-label={t('room.editAction')}
                className="rounded border border-purple-400/35 px-2 py-0.5 text-[11px] font-semibold text-purple-200/80 transition hover:border-[#00E5FF] hover:text-[#00E5FF] disabled:opacity-40"
              >
                <Pencil className="inline h-3 w-3 mr-1" aria-hidden="true" />
                {t('room.editAction')}
              </button>
            )}
            {comment.canDelete && (
              <button
                type="button"
                disabled={isBusy}
                onClick={() => onRequestDelete(comment)}
                aria-label={t('room.deleteAction')}
                className="rounded border border-[#FF2E54]/40 px-2 py-0.5 text-[11px] font-semibold text-[#FF6B84] transition hover:border-[#FF2E54] hover:text-[#FF2E54] disabled:opacity-40"
              >
                <Trash2 className="inline h-3 w-3 mr-1" aria-hidden="true" />
                {t('room.deleteAction')}
              </button>
            )}
          </div>
        )}
      </div>

      {editing ? (
        <form onSubmit={handleSave} className="space-y-2 pt-1">
          <textarea
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            maxLength={MAX_COMMENT_LENGTH}
            rows={3}
            className="w-full rounded border border-[#00E5FF]/55 bg-[#0D0620] px-2.5 py-2 text-xs text-white focus:border-[#00E5FF] focus:outline-none"
          />
          <div className="flex items-center justify-between gap-2">
            <span className="font-mono text-[10px] text-purple-200/60">
              {draft.length}/{MAX_COMMENT_LENGTH}
            </span>
            <div className="flex items-center gap-1.5">
              <button
                type="button"
                onClick={() => setEditing(false)}
                className="rounded border border-purple-400/35 px-2.5 py-1 text-[11px] font-bold text-purple-200/80 hover:text-white"
              >
                {t('room.cancelEditAction')}
              </button>
              <button
                type="submit"
                disabled={isBusy || !draft.trim()}
                className="rounded border border-[#39FF14]/60 bg-[#39FF14]/15 px-2.5 py-1 text-[11px] font-bold text-[#39FF14] hover:bg-[#39FF14] hover:text-[#090118] disabled:opacity-45"
              >
                {t('room.saveEditAction')}
              </button>
            </div>
          </div>
        </form>
      ) : (
        <p className="whitespace-pre-wrap break-words text-xs leading-relaxed text-purple-100/90">
          {comment.body}
        </p>
      )}
    </article>
  );
});

export interface WatchlistRoomModalProps {
  watchlist: WatchlistResponse;
  isGuest: boolean;
  closeDisabled?: boolean;
  onClose: () => void;
  onUnauthorized?: () => void;
  onOpenTitle?: (media: MediaItemResponse) => void;
  onWatchlistMutated?: () => Promise<void> | void;
  onRegisterUndo?: (command: {
    label: string;
    undo: () => Promise<void>;
    redo: () => Promise<void>;
  }) => void;
  apiClient?: ApiClient;
}

export function WatchlistRoomModal({
  watchlist,
  isGuest,
  closeDisabled = false,
  onClose,
  onUnauthorized,
  onOpenTitle,
  onWatchlistMutated,
  onRegisterUndo,
  apiClient = api,
}: WatchlistRoomModalProps) {
  const { t, locale } = useI18n();
  const titleId = useId();
  const [activeTab, setActiveTab] = useState<'suggestions' | 'discussion'>(
    watchlist.liveLinked ? 'discussion' : 'suggestions',
  );
  const [statusFilter, setStatusFilter] = useState<RoomSuggestionFilter>('PENDING');

  const [searchQuery, setSearchQuery] = useState('');
  const debouncedSearch = useDebouncedValue(searchQuery, 260);
  const [searchState, setSearchState] = useState<{
    query: string;
    items: CatalogSearchItemResponse[];
    done: boolean;
  }>({ query: '', items: [], done: true });
  const [selectedTitle, setSelectedTitle] = useState<CatalogSearchItemResponse | null>(null);
  const [pitchNote, setPitchNote] = useState('');

  const [commentBody, setCommentBody] = useState('');
  const [pendingDeleteComment, setPendingDeleteComment] =
    useState<WatchlistCommentResponse | null>(null);
  const [pendingDeleteSuggestion, setPendingDeleteSuggestion] =
    useState<WatchlistSuggestionResponse | null>(null);

  const scrollContainerRef = useRef<HTMLDivElement | null>(null);
  const { atBottom, updateScrollCue, scheduleScrollCueUpdate } = useScrollCue({
    containerRef: scrollContainerRef,
  });

  const {
    room,
    loading,
    loadingMoreSuggestions,
    loadingMoreComments,
    error,
    busyKey,
    loadMoreSuggestions,
    loadMoreComments,
    submitSuggestion,
    toggleVote,
    resolveSuggestion,
    deleteSuggestion,
    createComment,
    updateComment,
    deleteComment,
    toggleRoomsEnabled,
  } = useWatchlistRoom({
    watchlistId: watchlist.id,
    statusFilter,
    onUnauthorized,
    apiClient,
  });

  const trimmedSearch = debouncedSearch.trim();
  const shouldSearch = Boolean(trimmedSearch) && !isGuest && !selectedTitle;

  useEffect(() => {
    if (!shouldSearch) {
      return;
    }
    const controller = new AbortController();
    apiClient
      .searchCatalog(trimmedSearch, 8, controller.signal, { includeTmdb: true })
      .then((res) => {
        if (!controller.signal.aborted) {
          setSearchState({ query: trimmedSearch, items: res.items, done: true });
        }
      })
      .catch((err: unknown) => {
        if (!isAbortError(err) && !controller.signal.aborted) {
          setSearchState({ query: trimmedSearch, items: [], done: true });
        }
      });
    return () => controller.abort();
  }, [apiClient, shouldSearch, trimmedSearch]);

  const searchResults =
    shouldSearch && searchState.query === trimmedSearch ? searchState.items : [];
  const searching = shouldSearch && searchState.query !== trimmedSearch;

  const suggestions = room?.suggestions ?? [];
  const comments = room?.comments ?? [];
  const hasMoreSuggestions = Boolean(room && suggestions.length < room.totalSuggestions);
  const hasMoreComments = Boolean(room && comments.length < room.totalComments);
  const hasMoreActive = activeTab === 'suggestions' ? hasMoreSuggestions : hasMoreComments;

  useEffect(() => {
    updateScrollCue();
  }, [activeTab, suggestions.length, comments.length, updateScrollCue]);

  const handleSuggestSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedTitle) return;
    const created = await submitSuggestion(selectedTitle, pitchNote);
    if (created) {
      setSelectedTitle(null);
      setSearchQuery('');
      setPitchNote('');
      await onWatchlistMutated?.();
    }
  };

  const handleResolve = useCallback(
    async (suggestion: WatchlistSuggestionResponse, action: SuggestionResolutionAction) => {
      const result: ResolveSuggestionResponse | null = await resolveSuggestion(
        suggestion.id,
        action,
        false,
      );
      if (!result) return;
      if (action === 'ACCEPT' || action === 'DISMISS') {
        await onWatchlistMutated?.();
        if (onRegisterUndo && !isGuest) {
          const undoLabel =
            action === 'ACCEPT'
              ? t('room.undoAcceptedLabel', { title: suggestion.media.title })
              : t('room.undoDismissedLabel', { title: suggestion.media.title });
          const removeAdded = action === 'ACCEPT' && result.addedToWatchlist;
          onRegisterUndo({
            label: undoLabel,
            undo: async () => {
              await resolveSuggestion(suggestion.id, 'REOPEN', removeAdded);
              await onWatchlistMutated?.();
            },
            redo: async () => {
              await resolveSuggestion(suggestion.id, action, false);
              await onWatchlistMutated?.();
            },
          });
        }
      } else {
        await onWatchlistMutated?.();
      }
    },
    [isGuest, onRegisterUndo, onWatchlistMutated, resolveSuggestion, t],
  );

  const handleConfirmDeleteSuggestion = async () => {
    if (!pendingDeleteSuggestion) return;
    const deleted = await deleteSuggestion(pendingDeleteSuggestion.id);
    setPendingDeleteSuggestion(null);
    if (deleted) {
      await onWatchlistMutated?.();
    }
  };

  const handleCreateComment = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = commentBody.trim();
    if (!trimmed) return;
    const created = await createComment(trimmed);
    if (created) {
      setCommentBody('');
    }
  };

  const handleConfirmDeleteComment = async () => {
    if (!pendingDeleteComment) return;
    await deleteComment(pendingDeleteComment.id);
    setPendingDeleteComment(null);
  };

  const handleToggleRoom = async () => {
    if (!room) return;
    const ok = await toggleRoomsEnabled(!room.roomsEnabled);
    if (ok) {
      await onWatchlistMutated?.();
    }
  };

  const roomsEnabled = room ? room.roomsEnabled : (watchlist.roomsEnabled ?? true);
  const canContribute = room ? room.canContribute : !isGuest && roomsEnabled;
  const canToggleRoom = room ? room.canToggleRoom : watchlist.owned;
  const pendingCount = room ? room.pendingSuggestionCount : (watchlist.pendingSuggestionCount ?? 0);
  const totalComments = room ? room.totalComments : 0;

  return (
    <>
      <Modal
        titleId={titleId}
        onClose={onClose}
        closeDisabled={
          closeDisabled || Boolean(pendingDeleteComment) || Boolean(pendingDeleteSuggestion)
        }
        panelClassName="neo-panel-purple flex max-h-[88dvh] w-full max-w-2xl flex-col overflow-hidden bg-[#0D0620]"
        wrapperClassName="w-full max-w-2xl"
      >
        <h2 id={titleId} className="sr-only">
          {t('room.dialogTitle', { name: watchlist.name })}
        </h2>

        <div className="flex items-end justify-between gap-2 border-b border-purple-500/35 bg-[#090118] px-3 pt-2.5">
          <div role="tablist" aria-label={watchlist.name} className="flex items-end gap-1">
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'suggestions'}
              onClick={() => setActiveTab('suggestions')}
              className={`inline-flex items-center gap-1.5 rounded-t-md border border-b-0 px-3 py-1.5 text-xs font-bold transition -mb-px ${
                activeTab === 'suggestions'
                  ? 'border-purple-400/60 bg-[#0D0620] text-[#39FF14]'
                  : 'border-transparent bg-transparent text-purple-200/70 hover:text-white'
              }`}
            >
              <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('room.tabSuggestions')}</span>
              <span className="rounded bg-purple-900/70 px-1.5 py-0.5 font-mono text-[10px] text-purple-100">
                {pendingCount}
              </span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'discussion'}
              onClick={() => setActiveTab('discussion')}
              className={`inline-flex items-center gap-1.5 rounded-t-md border border-b-0 px-3 py-1.5 text-xs font-bold transition -mb-px ${
                activeTab === 'discussion'
                  ? 'border-purple-400/60 bg-[#0D0620] text-[#00E5FF]'
                  : 'border-transparent bg-transparent text-purple-200/70 hover:text-white'
              }`}
            >
              <MessageSquare className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('room.tabDiscussion')}</span>
              <span className="rounded bg-purple-900/70 px-1.5 py-0.5 font-mono text-[10px] text-purple-100">
                {totalComments}
              </span>
            </button>
          </div>

          <div className="flex items-center gap-2 pb-1.5">
            {!roomsEnabled && (
              <span className="inline-flex items-center gap-1 rounded border border-[#FF2E54]/45 bg-[#FF2E54]/10 px-2 py-0.5 text-[10px] font-bold text-[#FF6B84]">
                <Lock className="h-3 w-3" aria-hidden="true" />
                {t('room.closedBadge')}
              </span>
            )}
            {canToggleRoom && (
              <button
                type="button"
                disabled={busyKey === 'toggle-room'}
                onClick={() => void handleToggleRoom()}
                className="inline-flex items-center gap-1 rounded border border-purple-400/40 bg-[#14062B] px-2 py-1 text-[11px] font-bold text-purple-100 transition hover:border-[#00E5FF] hover:text-[#00E5FF] disabled:opacity-45"
              >
                {roomsEnabled ? (
                  <>
                    <Lock className="h-3 w-3" aria-hidden="true" />
                    <span>{t('room.closeRoomAction')}</span>
                  </>
                ) : (
                  <>
                    <LockOpen className="h-3 w-3" aria-hidden="true" />
                    <span>{t('room.openRoomAction')}</span>
                  </>
                )}
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              aria-label="Close"
              className="rounded p-1 text-purple-200/75 transition hover:bg-purple-900/50 hover:text-[#FF2E54]"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        </div>

        <div className="flex items-center justify-between gap-2 border-b border-purple-500/20 bg-[#0D0620] px-4 py-2 text-xs">
          <div className="min-w-0 truncate font-semibold text-purple-100">
            <span>{watchlist.name}</span>
            <span className="ml-1.5 text-[11px] font-normal text-purple-200/65">
              {t('library.byOwnerInline', { owner: room?.ownerName ?? watchlist.ownerName })}
            </span>
          </div>
          {activeTab === 'suggestions' && (
            <div className="inline-flex w-fit shrink-0 items-center rounded border border-purple-500/35 bg-[#090118] p-0.5">
              <button
                type="button"
                onClick={() => setStatusFilter('PENDING')}
                className={`rounded px-2 py-0.5 text-[11px] font-bold transition ${
                  statusFilter === 'PENDING'
                    ? 'bg-[#39FF14] text-[#090118]'
                    : 'text-purple-200/75 hover:text-white'
                }`}
              >
                {t('room.filterPending')}
              </button>
              <button
                type="button"
                onClick={() => setStatusFilter('ALL')}
                className={`rounded px-2 py-0.5 text-[11px] font-bold transition ${
                  statusFilter === 'ALL'
                    ? 'bg-[#39FF14] text-[#090118]'
                    : 'text-purple-200/75 hover:text-white'
                }`}
              >
                {t('room.filterAll')}
              </button>
            </div>
          )}
        </div>

        {error && (
          <div className="mx-4 mt-3 rounded border border-[#FF2E54]/60 bg-[#FF2E54]/10 px-3 py-2 text-xs font-semibold text-[#FF8DA1]">
            {error}
          </div>
        )}

        {!roomsEnabled && (
          <div className="mx-4 mt-3 rounded border border-purple-400/35 bg-[#14062B] px-3 py-2 text-xs text-purple-200/85">
            {t('room.closedNotice')}
          </div>
        )}

        {isGuest && roomsEnabled && (
          <div className="mx-4 mt-3 rounded border border-[#00E5FF]/35 bg-[#061326] px-3 py-2 text-xs text-[#9CF2FF]">
            {t('room.guestReadOnlyHint')}
          </div>
        )}

        <div className="relative min-h-0 flex-1">
          <div
            ref={scrollContainerRef}
            onScroll={scheduleScrollCueUpdate}
            className="scrollbar-none h-full max-h-[64dvh] overflow-y-auto p-4 space-y-4"
          >
            {activeTab === 'suggestions' ? (
              <>
                {watchlist.liveLinked ? (
                  <div className="rounded-lg border border-[#00E5FF]/35 bg-[#061326] px-3 py-2.5 text-xs text-cyan-100/90">
                    {t('room.liveSuggestionsDisabled')}
                  </div>
                ) : (
                  canContribute && (
                    <form
                    onSubmit={handleSuggestSubmit}
                    className="space-y-2.5 rounded-lg border border-purple-500/35 bg-[#090118]/90 p-3"
                  >
                    {selectedTitle ? (
                      <div className="flex items-center justify-between gap-2 rounded border border-[#39FF14]/50 bg-[#14062B] px-2.5 py-1.5 text-xs">
                        <div className="min-w-0 truncate">
                          <span className="font-bold text-white">{selectedTitle.title}</span>
                          {selectedTitle.releaseYear && (
                            <span className="ml-1 text-purple-200/70">
                              ({selectedTitle.releaseYear})
                            </span>
                          )}
                          {!selectedTitle.inLocalCatalog && (
                            <span className="ml-1.5 rounded border border-[#00E5FF]/50 bg-[#061326] px-1 py-0.5 text-[10px] font-bold text-[#00E5FF]">
                              {t('room.suggestTmdbBadge')}
                            </span>
                          )}
                        </div>
                        <button
                          type="button"
                          onClick={() => setSelectedTitle(null)}
                          aria-label={t('room.suggestSelectedClear')}
                          className="shrink-0 text-purple-200/70 hover:text-[#FF2E54]"
                        >
                          <X className="h-3.5 w-3.5" aria-hidden="true" />
                        </button>
                      </div>
                    ) : (
                      <div className="relative">
                        <Search
                          className="pointer-events-none absolute left-2.5 top-2 h-3.5 w-3.5 text-purple-300/70"
                          aria-hidden="true"
                        />
                        <input
                          type="text"
                          value={searchQuery}
                          onChange={(e) => setSearchQuery(e.target.value)}
                          placeholder={t('room.suggestSearchPlaceholder')}
                          aria-label={t('room.suggestSearchPlaceholder')}
                          className="w-full rounded border border-purple-500/45 bg-[#0D0620] pl-8 pr-7 py-1.5 text-xs text-white placeholder-purple-200/45 focus:border-[#00E5FF] focus:outline-none"
                        />
                        {searchQuery && (
                          <button
                            type="button"
                            onClick={() => setSearchQuery('')}
                            aria-label="Clear search"
                            className="absolute right-2 top-2 text-purple-200/70 hover:text-white"
                          >
                            <X className="h-3.5 w-3.5" aria-hidden="true" />
                          </button>
                        )}
                      </div>
                    )}

                    {!selectedTitle && debouncedSearch.trim() && (
                      <div className="scrollbar-none max-h-44 overflow-y-auto rounded border border-purple-500/30 bg-[#0D0620] divide-y divide-purple-500/15">
                        {searching && searchResults.length === 0 ? (
                          <p className="px-3 py-2 text-xs text-purple-200/60">...</p>
                        ) : searchResults.length === 0 ? (
                          <p className="px-3 py-2 text-xs text-purple-200/60">
                            {t('room.suggestNoSearchMatches')}
                          </p>
                        ) : (
                          searchResults.map((hit) => {
                            const key = hit.mediaId ?? `${hit.mediaType}:${hit.tmdbId}`;
                            return (
                              <button
                                key={key}
                                type="button"
                                onClick={() => setSelectedTitle(hit)}
                                className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-xs transition hover:bg-purple-900/35"
                              >
                                <span className="min-w-0 truncate font-semibold text-white">
                                  {hit.title}
                                  {hit.releaseYear ? ` (${hit.releaseYear})` : ''}
                                </span>
                                <span className="flex shrink-0 items-center gap-1.5 text-[10px] text-purple-200/70">
                                  {!hit.inLocalCatalog && (
                                    <span className="rounded border border-[#00E5FF]/45 px-1 text-[#00E5FF]">
                                      {t('room.suggestTmdbBadge')}
                                    </span>
                                  )}
                                  <span>{hit.mediaType}</span>
                                </span>
                              </button>
                            );
                          })
                        )}
                      </div>
                    )}

                    <div className="flex flex-wrap items-center gap-2">
                      <input
                        type="text"
                        value={pitchNote}
                        onChange={(e) => setPitchNote(e.target.value)}
                        maxLength={MAX_NOTE_LENGTH}
                        placeholder={t('room.suggestNotePlaceholder')}
                        aria-label={t('room.suggestNotePlaceholder')}
                        className="min-w-[180px] flex-1 rounded border border-purple-500/35 bg-[#0D0620] px-2.5 py-1.5 text-xs text-white placeholder-purple-200/45 focus:border-[#00E5FF] focus:outline-none"
                      />
                      <button
                        type="submit"
                        disabled={!selectedTitle || busyKey === 'suggest'}
                        className="inline-flex w-fit shrink-0 items-center gap-1.5 rounded border border-[#39FF14]/65 bg-[#39FF14]/15 px-3 py-1.5 text-xs font-bold text-[#39FF14] transition hover:bg-[#39FF14] hover:text-[#090118] disabled:cursor-not-allowed disabled:opacity-40"
                      >
                        <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>{t('room.suggestAction')}</span>
                      </button>
                    </div>
                  </form>
                  )
                )}

                {loading && suggestions.length === 0 ? (
                  <p className="py-8 text-center text-xs text-purple-200/65">...</p>
                ) : suggestions.length === 0 ? (
                  <p className="py-8 text-center text-xs font-medium text-purple-200/70">
                    {statusFilter === 'PENDING'
                      ? t('room.emptySuggestionsPending')
                      : t('room.emptySuggestionsAll')}
                  </p>
                ) : (
                  <div className="space-y-2.5">
                    {suggestions.map((suggestion) => (
                      <SuggestionRow
                        key={suggestion.id}
                        suggestion={suggestion}
                        isGuest={isGuest}
                        roomsEnabled={roomsEnabled}
                        busyKey={busyKey}
                        locale={locale}
                        onToggleVote={(id) => void toggleVote(id)}
                        onResolve={(s, action) => void handleResolve(s, action)}
                        onRequestDelete={setPendingDeleteSuggestion}
                        onOpenTitle={onOpenTitle}
                      />
                    ))}

                    {hasMoreSuggestions && (
                      <div className="flex justify-center pt-1">
                        <button
                          type="button"
                          disabled={loadingMoreSuggestions}
                          onClick={() => void loadMoreSuggestions()}
                          className="rounded border border-purple-400/40 bg-[#14062B] px-3 py-1.5 text-xs font-bold text-purple-100 hover:border-[#00E5FF] hover:text-[#00E5FF] disabled:opacity-45"
                        >
                          {t('room.loadMoreSuggestions')}
                        </button>
                      </div>
                    )}
                  </div>
                )}
              </>
            ) : (
              <>
                {canContribute && (
                  <form
                    onSubmit={handleCreateComment}
                    className="space-y-2 rounded-lg border border-purple-500/35 bg-[#090118]/90 p-3"
                  >
                    <textarea
                      value={commentBody}
                      onChange={(e) => setCommentBody(e.target.value)}
                      maxLength={MAX_COMMENT_LENGTH}
                      rows={3}
                      placeholder={t('room.commentPlaceholder')}
                      aria-label={t('room.commentPlaceholder')}
                      className="w-full rounded border border-purple-500/35 bg-[#0D0620] px-2.5 py-2 text-xs text-white placeholder-purple-200/45 focus:border-[#00E5FF] focus:outline-none"
                    />
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono text-[10px] text-purple-200/55">
                        {commentBody.length}/{MAX_COMMENT_LENGTH}
                      </span>
                      <button
                        type="submit"
                        disabled={!commentBody.trim() || busyKey === 'create-comment'}
                        className="inline-flex w-fit shrink-0 items-center gap-1.5 rounded border border-[#00E5FF]/60 bg-[#061326] px-3 py-1.5 text-xs font-bold text-[#00E5FF] transition hover:bg-[#00E5FF] hover:text-[#090118] disabled:cursor-not-allowed disabled:opacity-40"
                      >
                        <MessageSquare className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>{t('room.postCommentAction')}</span>
                      </button>
                    </div>
                  </form>
                )}

                {loading && comments.length === 0 ? (
                  <p className="py-8 text-center text-xs text-purple-200/65">...</p>
                ) : comments.length === 0 ? (
                  <p className="py-8 text-center text-xs font-medium text-purple-200/70">
                    {t('room.emptyComments')}
                  </p>
                ) : (
                  <div className="space-y-2.5">
                    {comments.map((comment) => (
                      <CommentRow
                        key={comment.id}
                        comment={comment}
                        locale={locale}
                        busyKey={busyKey}
                        onUpdate={updateComment}
                        onRequestDelete={setPendingDeleteComment}
                      />
                    ))}

                    {hasMoreComments && (
                      <div className="flex justify-center pt-1">
                        <button
                          type="button"
                          disabled={loadingMoreComments}
                          onClick={() => void loadMoreComments()}
                          className="rounded border border-purple-400/40 bg-[#14062B] px-3 py-1.5 text-xs font-bold text-purple-100 hover:border-[#00E5FF] hover:text-[#00E5FF] disabled:opacity-45"
                        >
                          {t('room.loadMoreComments')}
                        </button>
                      </div>
                    )}
                  </div>
                )}
              </>
            )}
          </div>

          <ScrollCue
            visible={hasMoreActive || !atBottom}
            fadeClassName="pointer-events-none absolute inset-x-0 bottom-0 h-10 bg-gradient-to-t from-[#0D0620] via-[#0D0620]/70 to-transparent"
          />
        </div>
      </Modal>

      {pendingDeleteComment && (
        <ConfirmDialog
          title={t('room.confirmDeleteCommentTitle')}
          description={t('room.confirmDeleteCommentDesc')}
          confirmLabel={t('room.deleteAction')}
          onConfirm={() => void handleConfirmDeleteComment()}
          onCancel={() => setPendingDeleteComment(null)}
        />
      )}

      {pendingDeleteSuggestion && (
        <ConfirmDialog
          title={t('room.confirmDeleteSuggestionTitle')}
          description={t('room.confirmDeleteSuggestionDesc')}
          confirmLabel={t('room.deleteAction')}
          onConfirm={() => void handleConfirmDeleteSuggestion()}
          onCancel={() => setPendingDeleteSuggestion(null)}
        />
      )}
    </>
  );
}
