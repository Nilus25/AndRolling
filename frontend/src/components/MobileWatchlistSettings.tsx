import { useEffect, useRef, useState, type FormEvent } from 'react';
import {
  ArrowLeft,
  Check,
  Copy,
  Globe,
  ListVideo,
  Lock,
  LogOut,
  Pin,
  RefreshCw,
  Trash2,
  Users,
} from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import type {
  FriendSummaryResponse,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
  WatchlistVisibility,
} from '../types/api';
import { registerModalHistory } from '../utils/modalHistory';
import { ShareWatchlistWithFriendsPanel } from './ShareWatchlistWithFriendsPanel';
import { WatchlistTagEditor } from './WatchlistTagEditor';

interface MobileWatchlistSettingsProps {
  list: WatchlistResponse;
  canEdit: boolean;
  canPin: boolean;
  copied: boolean;
  cloning?: boolean;
  cloned?: boolean;
  friends?: FriendSummaryResponse[];
  onBack: () => void;
  onPinWatchlist: (id: string, currentlyPinned: boolean) => Promise<boolean>;
  onUpdateWatchlistCsv?: (id: string) => void;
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
  onCopyShareCode: (id: string, code: string) => Promise<void>;
  onLeaveSharedWatchlist?: (id: string) => Promise<boolean>;
  onOpenFriendsTab?: () => void;
  onSharesChanged?: () => Promise<void> | void;
  apiClient?: ApiClient;
}

export function MobileWatchlistSettings({
  list,
  canEdit,
  canPin,
  copied,
  cloning = false,
  cloned = false,
  friends,
  onBack,
  onPinWatchlist,
  onUpdateWatchlistCsv,
  onChangeVisibility,
  onRenameWatchlist,
  onCloneWatchlist,
  onDeleteWatchlist,
  onSetWatchlistTags,
  onCopyShareCode,
  onLeaveSharedWatchlist,
  onOpenFriendsTab,
  onSharesChanged,
  apiClient = api,
}: MobileWatchlistSettingsProps) {
  const { t, translateWatchlistName, formatNumber } = useI18n();
  const listKey = `${list.id}\u0000${list.name}`;
  const [prevListKey, setPrevListKey] = useState(listKey);
  const [renameDraft, setRenameDraft] = useState(list.name);
  if (prevListKey !== listKey) {
    setPrevListKey(listKey);
    setRenameDraft(list.name);
  }
  const [savingRename, setSavingRename] = useState(false);
  const [savingTags, setSavingTags] = useState(false);
  const onBackRef = useRef(onBack);

  useEffect(() => {
    onBackRef.current = onBack;
  }, [onBack]);

  useEffect(
    () =>
      registerModalHistory({
        onClose: () => onBackRef.current(),
        isCloseDisabled: () => false,
      }),
    [],
  );

  const isPinned = Boolean(list.pinned);
  const hasVirtualLiveSource = Boolean(
    list.liveLinked && list.liveSources?.some((s) => s.kind === 'VIRTUAL'),
  );
  const trimmedRename = renameDraft.trim();
  const canSubmitRename = Boolean(trimmedRename) && trimmedRename !== list.name && !savingRename;

  const handleRenameSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!canSubmitRename) return;
    setSavingRename(true);
    try {
      await onRenameWatchlist(list.id, list.name, trimmedRename);
    } finally {
      setSavingRename(false);
    }
  };

  const handleSaveTags = async (
    nextTags: WatchlistTagResponse[],
    nextLinks: WatchlistTagLinkResponse[],
  ) => {
    setSavingTags(true);
    try {
      await onSetWatchlistTags(
        list.id,
        list.name,
        list.tags ?? [],
        nextTags,
        list.tagLinks ?? [],
        nextLinks,
      );
    } finally {
      setSavingTags(false);
    }
  };

  const handleDelete = () => {
    void onDeleteWatchlist(list.id, list.name);
  };

  return (
    <div className="mt-1 flex min-h-0 flex-1 flex-col space-y-4 sm:mt-3">
      <div className="flex items-center gap-2.5 border-b border-[#FF1E8A]/25 pb-2.5">
        <button
          type="button"
          onClick={onBack}
          className="inline-flex shrink-0 items-center gap-1.5 rounded-lg border border-pink-500/40 bg-[#090118] px-2.5 py-2 text-xs font-semibold text-pink-200 transition active:scale-95 hover:border-[#FF5CA8] hover:text-white"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>{t('library.backToLibrary')}</span>
        </button>
        <div className="flex min-w-0 flex-1 items-center gap-1.5">
          <ListVideo className="h-4 w-4 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
          <span className="truncate text-sm font-bold text-white">
            {translateWatchlistName(list.name, list.official)}
          </span>
          <span className="shrink-0 font-mono text-xs text-purple-300/80">
            ({formatNumber(list.itemCount)})
          </span>
        </div>
      </div>

      <div className="min-h-0 flex-1 space-y-4 overflow-y-auto overscroll-contain scrollbar-none pr-0.5">
        {canEdit && (
          <form
            onSubmit={(e) => void handleRenameSubmit(e)}
            className="space-y-2 rounded border border-[#FF1E8A]/30 bg-[#090118]/80 p-3"
          >
            <label
              htmlFor={`mobile-rename-${list.id}`}
              className="block text-xs font-bold uppercase tracking-wider text-pink-300/80"
            >
              {t('library.renameAction')}
            </label>
            <div className="flex flex-col gap-2">
              <input
                id={`mobile-rename-${list.id}`}
                type="text"
                value={renameDraft}
                maxLength={100}
                onChange={(e) => setRenameDraft(e.target.value)}
                className="w-full rounded border border-[#FF5CA8]/60 bg-[#14062B] px-3 py-2 text-sm text-white focus:border-[#FF2A85] focus:outline-none"
              />
              <button
                type="submit"
                disabled={!canSubmitRename}
                className="inline-flex w-full items-center justify-center gap-1.5 rounded bg-[#FF2A85] px-3 py-2 text-xs font-bold text-white transition hover:brightness-110 disabled:opacity-40"
              >
                <Check className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('library.saveNameAction')}</span>
              </button>
            </div>
          </form>
        )}

        {canEdit && onChangeVisibility && (
          <div className="space-y-2 rounded border border-[#FF1E8A]/30 bg-[#090118]/80 p-3">
            <p className="text-xs font-bold uppercase tracking-wider text-pink-300/80">
              {t('library.visibilitySection')}
            </p>
            <div className="flex flex-col gap-1.5">
              {(['PRIVATE', 'FRIENDS', 'PUBLIC'] as const).map((vis) => {
                const active = list.visibility === vis;
                const blockedByVirtual = hasVirtualLiveSource && vis !== 'PRIVATE';
                return (
                  <button
                    key={vis}
                    type="button"
                    disabled={blockedByVirtual}
                    title={blockedByVirtual ? t('library.liveVirtualPrivateOnly') : undefined}
                    aria-pressed={active}
                    onClick={() => void onChangeVisibility(list.id, vis)}
                    className={`flex w-full items-center justify-between rounded border px-3 py-2.5 text-sm font-bold transition disabled:cursor-not-allowed disabled:opacity-40 ${
                      active
                        ? 'border-[#FF2A85] bg-[#FF2A85] text-white'
                        : 'border-pink-500/30 bg-[#14062B]/70 text-pink-200/85 hover:border-[#FF5CA8] hover:text-white'
                    }`}
                  >
                    <span className="inline-flex items-center gap-2">
                      {vis === 'PRIVATE' && <Lock className="h-4 w-4" aria-hidden="true" />}
                      {vis === 'FRIENDS' && <Users className="h-4 w-4" aria-hidden="true" />}
                      {vis === 'PUBLIC' && <Globe className="h-4 w-4" aria-hidden="true" />}
                      <span>
                        {vis === 'PRIVATE'
                          ? t('watchlist.visPrivate')
                          : vis === 'FRIENDS'
                            ? t('watchlist.visFriends')
                            : t('watchlist.visPublic')}
                      </span>
                    </span>
                    {active && <Check className="h-4 w-4 shrink-0" aria-hidden="true" />}
                  </button>
                );
              })}
            </div>
            {list.shareCode && (
              <button
                type="button"
                onClick={() => void onCopyShareCode(list.id, list.shareCode ?? '')}
                className="flex w-full items-center justify-center gap-2 rounded border border-[#FF5CA8]/45 bg-[#FF1E8A]/15 px-3 py-2 font-mono text-xs font-bold text-[#FF8DC7] hover:bg-[#FF1E8A]/25"
              >
                <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{copied ? t('watchlist.copied') : list.shareCode}</span>
              </button>
            )}
          </div>
        )}

        {canEdit && friends && !hasVirtualLiveSource && (
          <ShareWatchlistWithFriendsPanel
            watchlist={list}
            friends={friends}
            onOpenFriendsTab={onOpenFriendsTab}
            onSharesChanged={onSharesChanged}
            apiClient={apiClient}
          />
        )}

        {canEdit && (
          <div className="space-y-2 rounded border border-[#FF1E8A]/30 bg-[#090118]/80 p-3">
            <p className="text-xs font-bold uppercase tracking-wider text-pink-300/80">
              {t('library.tagsAction')}
            </p>
            <WatchlistTagEditor
              key={list.id}
              initialTags={list.tags ?? []}
              initialTagLinks={list.tagLinks ?? []}
              onSave={handleSaveTags}
              onCancel={onBack}
              saving={savingTags}
              saveLabel={t('library.saveTags')}
              apiClient={apiClient}
            />
          </div>
        )}

        <div className="space-y-2 rounded border border-[#FF1E8A]/30 bg-[#090118]/80 p-3">
          <p className="text-xs font-bold uppercase tracking-wider text-pink-300/80">
            {t('library.actionsSection')}
          </p>
          <div className="flex flex-col gap-2">
            {canPin && (
              <button
                type="button"
                aria-pressed={isPinned}
                onClick={() => void onPinWatchlist(list.id, isPinned)}
                className={`flex w-full items-center gap-2.5 rounded border px-3 py-2.5 text-sm font-semibold transition ${
                  isPinned
                    ? 'border-[#FF2A85] bg-[#FF1E8A]/25 text-[#FF5CA8]'
                    : 'border-pink-500/35 bg-[#14062B]/60 text-pink-200 hover:border-[#FF5CA8] hover:text-white'
                }`}
              >
                <Pin className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{isPinned ? t('library.unpinAction') : t('library.pinAction')}</span>
              </button>
            )}
            <button
              type="button"
              disabled={cloning}
              onClick={() => void onCloneWatchlist(list.id)}
              className={`flex w-full items-center gap-2.5 rounded border px-3 py-2.5 text-sm font-semibold transition disabled:opacity-50 ${
                cloned
                  ? 'border-[#39FF14] bg-[#39FF14]/15 text-[#39FF14]'
                  : 'border-pink-500/35 bg-[#14062B]/60 text-pink-200 hover:border-[#FF5CA8] hover:text-white'
              }`}
            >
              {cloned ? (
                <Check className="h-4 w-4 shrink-0" aria-hidden="true" />
              ) : (
                <Copy className="h-4 w-4 shrink-0" aria-hidden="true" />
              )}
              <span>{cloned ? t('library.clonedAction') : t('library.cloneAction')}</span>
            </button>
            {canEdit && onUpdateWatchlistCsv && !list.liveLinked && (
              <button
                type="button"
                onClick={() => onUpdateWatchlistCsv(list.id)}
                className="flex w-full items-center gap-2.5 rounded border border-pink-500/35 bg-[#14062B]/60 px-3 py-2.5 text-sm font-semibold text-pink-200 transition hover:border-[#FF5CA8] hover:text-white"
              >
                <RefreshCw className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{t('library.updateCsvAction')}</span>
              </button>
            )}
            {!canEdit && list.directlyShared && onLeaveSharedWatchlist && (
              <button
                type="button"
                onClick={async () => {
                  const ok = await onLeaveSharedWatchlist(list.id);
                  if (ok) onBack();
                }}
                className="flex w-full items-center gap-2.5 rounded border border-[#FF2E54]/50 bg-[#FF2E54]/10 px-3 py-2.5 text-sm font-semibold text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white"
              >
                <LogOut className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{t('library.leaveSharedAction')}</span>
              </button>
            )}
            {canEdit && (
              <button
                type="button"
                onClick={handleDelete}
                className="flex w-full items-center gap-2.5 rounded border border-[#FF2E54]/50 bg-[#FF2E54]/10 px-3 py-2.5 text-sm font-semibold text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white"
              >
                <Trash2 className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{t('library.deleteAction')}</span>
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
