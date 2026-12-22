import { useMemo, useState } from 'react';
import { ArrowLeft, Pin, X } from 'lucide-react';
import { useI18n } from '../i18n';
import type { WatchlistResponse } from '../types/api';
import { Modal } from './ui/Modal';

interface WatchlistMembershipPickerProps {
  title: string;
  mediaId: string;
  ownedWatchlists: WatchlistResponse[];
  containingWatchlistIds: string[];
  draftWatchlistIds: string[];
  onDraftChange: (nextIds: string[]) => void;
  onSave: (
    mediaId: string,
    title: string,
    previousIds: string[],
    nextIds: string[],
  ) => Promise<string[] | null>;
  onSaved?: (updatedIds: string[]) => void;
  onCreateEmptyWatchlist?: (name: string) => Promise<WatchlistResponse | null>;
  onClose: () => void;
  headerText?: string;
}

export function WatchlistMembershipPicker({
  title,
  mediaId,
  ownedWatchlists,
  containingWatchlistIds,
  draftWatchlistIds,
  onDraftChange,
  onSave,
  onSaved,
  onCreateEmptyWatchlist,
  onClose,
  headerText,
}: WatchlistMembershipPickerProps) {
  const { t } = useI18n();
  const [saving, setSaving] = useState(false);
  const [newWatchlistName, setNewWatchlistName] = useState('');
  const [creatingWatchlist, setCreatingWatchlist] = useState(false);

  const orderedWatchlists = useMemo(() => {
    const pinnedOwned: WatchlistResponse[] = [];
    const pinnedShared: WatchlistResponse[] = [];
    const unpinnedOwned: WatchlistResponse[] = [];
    const unpinnedShared: WatchlistResponse[] = [];
    for (const wl of ownedWatchlists) {
      if (wl.pinned) {
        if (wl.owned) {
          pinnedOwned.push(wl);
        } else {
          pinnedShared.push(wl);
        }
      } else if (wl.owned) {
        unpinnedOwned.push(wl);
      } else {
        unpinnedShared.push(wl);
      }
    }
    return [...pinnedOwned, ...pinnedShared, ...unpinnedOwned, ...unpinnedShared];
  }, [ownedWatchlists]);

  return (
    <div className="rounded-lg border-2 border-[#00E5FF]/55 bg-[#061326]/95 p-3 space-y-2.5">
      <div className="flex items-center justify-between gap-2">
        <h3 className="truncate text-xs font-extrabold uppercase tracking-wider text-[#00E5FF]">
          {headerText ?? t('titleViewer.watchlistPickerTitle')}
        </h3>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close watchlist picker"
          className="shrink-0 text-purple-200/70 hover:text-white"
        >
          <X className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>

      {ownedWatchlists.length === 0 ? (
        <p className="text-xs text-purple-200/75">{t('titleViewer.noOwnedWatchlists')}</p>
      ) : (
        <div className="scrollbar-none max-h-48 space-y-1 overflow-y-auto pr-1">
          {orderedWatchlists.map((wl) => {
            const alreadySaved = containingWatchlistIds.includes(wl.id);
            const checked = alreadySaved || draftWatchlistIds.includes(wl.id);
            return (
              <label
                key={wl.id}
                className={`flex items-center justify-between gap-2 rounded border px-2.5 py-1.5 text-xs text-white transition ${
                  alreadySaved
                    ? 'cursor-not-allowed border-[#00E5FF]/40 bg-[#00E5FF]/10 opacity-80'
                    : checked
                      ? 'cursor-pointer border-[#00E5FF]/60 bg-[#00E5FF]/10'
                      : 'cursor-pointer border-purple-500/25 bg-[#090118] hover:border-[#00E5FF]/60'
                }`}
              >
                <span className="flex min-w-0 items-center gap-2">
                  <input
                    type="checkbox"
                    checked={checked}
                    disabled={alreadySaved}
                    onChange={() => {
                      if (alreadySaved) return;
                      onDraftChange(
                        checked
                          ? draftWatchlistIds.filter((id) => id !== wl.id)
                          : [...draftWatchlistIds, wl.id],
                      );
                    }}
                    className="h-3.5 w-3.5 accent-[#00E5FF] disabled:cursor-not-allowed disabled:opacity-70"
                  />
                  <span className="truncate font-semibold">{wl.name}</span>
                  {!wl.owned && wl.ownerName && (
                    <span className="shrink-0 text-[10px] font-normal text-purple-200/70">
                      {t('library.byOwnerInline', { owner: wl.ownerName })}
                    </span>
                  )}
                  {!wl.owned && (
                    <span className="shrink-0 rounded border border-[#39FF14]/45 bg-[#39FF14]/15 px-1.5 py-0.25 text-[10px] font-bold text-[#39FF14]">
                      {t('library.editorBadge')}
                    </span>
                  )}
                  {wl.pinned && (
                    <span
                      title={t('watchlist.pinnedGroup')}
                      className="inline-flex shrink-0 items-center text-[#FF1E8A]"
                    >
                      <Pin className="h-3 w-3" aria-hidden="true" />
                    </span>
                  )}
                </span>
                <span className="flex shrink-0 items-center gap-1.5">
                  {alreadySaved && (
                    <span className="rounded border border-[#00E5FF]/50 bg-[#00E5FF]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#00E5FF]">
                      {t('catalogSearch.inList')}
                    </span>
                  )}
                  <span className="text-[10px] text-purple-200/65">
                    {wl.itemCount}
                  </span>
                </span>
              </label>
            );
          })}
        </div>
      )}

      {onCreateEmptyWatchlist && (
        <div className="flex items-center gap-2">
          <input
            type="text"
            value={newWatchlistName}
            onChange={(e) => setNewWatchlistName(e.target.value)}
            placeholder={t('titleViewer.newWatchlistPlaceholder')}
            aria-label={t('titleViewer.newWatchlistPlaceholder')}
            className="flex-1 rounded border border-[#00E5FF]/40 bg-[#090118] px-2.5 py-1 text-xs text-white placeholder:text-purple-300/40 focus:border-[#00E5FF] focus:outline-none"
          />
          <button
            type="button"
            disabled={creatingWatchlist || !newWatchlistName.trim()}
            onClick={async () => {
              if (!newWatchlistName.trim()) return;
              setCreatingWatchlist(true);
              try {
                const created = await onCreateEmptyWatchlist(newWatchlistName.trim());
                if (created) {
                  onDraftChange(
                    draftWatchlistIds.includes(created.id)
                      ? draftWatchlistIds
                      : [...draftWatchlistIds, created.id],
                  );
                  setNewWatchlistName('');
                }
              } finally {
                setCreatingWatchlist(false);
              }
            }}
            className="rounded border border-[#00E5FF] bg-[#00E5FF]/15 px-2.5 py-1 text-xs font-bold text-[#00E5FF] hover:bg-[#00E5FF] hover:text-[#061326] disabled:opacity-40"
          >
            {t('titleViewer.createWatchlist')}
          </button>
        </div>
      )}

      <div className="flex justify-end">
        <button
          type="button"
          disabled={saving}
          onClick={async () => {
            setSaving(true);
            try {
              const nextIds = Array.from(new Set([...containingWatchlistIds, ...draftWatchlistIds]));
              const updated = await onSave(
                mediaId,
                title,
                containingWatchlistIds,
                nextIds,
              );
              if (updated) {
                onSaved?.(updated);
                onClose();
              }
            } finally {
              setSaving(false);
            }
          }}
          className="rounded border-2 border-[#39FF14] bg-[#39FF14] px-3.5 py-1 text-xs font-extrabold text-[#090118] hover:brightness-110 disabled:opacity-40"
        >
          {t('titleViewer.saveWatchlists')}
        </button>
      </div>
    </div>
  );
}

interface WatchlistMembershipModalProps {
  title: string;
  mediaId: string;
  ownedWatchlists: WatchlistResponse[];
  containingWatchlistIds: string[];
  onSave: (
    mediaId: string,
    title: string,
    previousIds: string[],
    nextIds: string[],
  ) => Promise<string[] | null>;
  onSaved?: (updatedIds: string[]) => void;
  onCreateEmptyWatchlist?: (name: string) => Promise<WatchlistResponse | null>;
  onClose: () => void;
}

export function WatchlistMembershipModal({
  title,
  mediaId,
  ownedWatchlists,
  containingWatchlistIds,
  onSave,
  onSaved,
  onCreateEmptyWatchlist,
  onClose,
}: WatchlistMembershipModalProps) {
  const { t } = useI18n();
  const [draftWatchlistIds, setDraftWatchlistIds] = useState<string[]>(containingWatchlistIds);

  return (
    <Modal
      titleId="watchlist-membership-modal-title"
      onClose={onClose}
      panelClassName="neo-panel-purple w-full max-w-md border-[#00E5FF]/70 p-4"
      wrapperClassName="w-full max-w-md"
    >
      <div className="mb-2.5 flex items-center gap-2">
        <button
          type="button"
          onClick={onClose}
          aria-label={t('common.back')}
          className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-purple-400/35 bg-[#090118]/90 text-purple-100 transition active:scale-95 hover:border-[#00E5FF] hover:text-[#00E5FF] sm:hidden"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        </button>
        <h2 id="watchlist-membership-modal-title" className="min-w-0 truncate text-sm font-extrabold text-white">
          {t('titleViewer.manageWatchlists')}: {title}
        </h2>
      </div>
      <WatchlistMembershipPicker
        title={title}
        mediaId={mediaId}
        ownedWatchlists={ownedWatchlists}
        containingWatchlistIds={containingWatchlistIds}
        draftWatchlistIds={draftWatchlistIds}
        onDraftChange={setDraftWatchlistIds}
        onSave={onSave}
        onSaved={onSaved}
        onCreateEmptyWatchlist={onCreateEmptyWatchlist}
        onClose={onClose}
      />
    </Modal>
  );
}
