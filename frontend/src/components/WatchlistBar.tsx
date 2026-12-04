import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react';
import { useI18n } from '../i18n';
import {
  ChevronDown,
  Copy,
  FolderOpen,
  Globe,
  Link2,
  Lock,
  Plus,
  RefreshCw,
  Search,
  Star,
  Ticket,
  Trash2,
  Upload,
  Users,
  X,
} from 'lucide-react';
import type { VirtualWatchlistResponse, WatchlistResponse, WatchlistVisibility } from '../types/api';
import { CLIPBOARD_RESET_MS } from '../utils/constants';
import { ConfirmDialog } from './ui/ConfirmDialog';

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
  onImportWatchlist: (name: string, file: File) => Promise<boolean>;
  onUpdateWatchlistCsv: (id: string, file: File) => Promise<boolean>;
  onChangeVisibility: (id: string, visibility: WatchlistVisibility) => Promise<boolean>;
  onSubscribeByCode: (shareCode: string) => Promise<boolean>;
  onSubscribePublic: (id: string) => Promise<boolean>;
  onUnsubscribe: (id: string) => Promise<boolean>;
  onDeleteWatchlist: (id: string) => Promise<boolean>;
  stats: WatchlistStats | null;
}

export function WatchlistBar({
  watchlists,
  publicWatchlists,
  virtualLists = [],
  selectedWatchlistId,
  isGuest = false,
  onSelectWatchlist,
  onOpenLibrary,
  onImportWatchlist,
  onUpdateWatchlistCsv,
  onChangeVisibility,
  onSubscribeByCode,
  onSubscribePublic,
  onUnsubscribe,
  onDeleteWatchlist,
  stats,
}: WatchlistBarProps) {
  const { t, translateGenre, translateWatchlistName, formatNumber } = useI18n();
  const [panelMode, setPanelMode] = useState<'none' | 'import' | 'subscribe'>('none');
  const [newName, setNewName] = useState('');
  const [newFile, setNewFile] = useState<File | null>(null);
  const [shareCodeInput, setShareCodeInput] = useState('');
  const [copied, setCopied] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const updateInputRef = useRef<HTMLInputElement>(null);
  const copyTimerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
    };
  }, []);

  const selected = isGuest
    ? null
    : (watchlists.find((w) => w.id === selectedWatchlistId) ??
      publicWatchlists.find((w) => w.id === selectedWatchlistId) ??
      null);
  const isSubscribed = selected ? watchlists.some((w) => w.id === selected.id) : false;

  const handleImport = async (e: FormEvent) => {
    e.preventDefault();
    if (!newName.trim() || !newFile) return;
    const ok = await onImportWatchlist(newName.trim(), newFile);
    if (ok) {
      setNewName('');
      setNewFile(null);
      setPanelMode('none');
    }
  };

  const handleSubscribeCode = async (e: FormEvent) => {
    e.preventDefault();
    if (!shareCodeInput.trim()) return;
    const ok = await onSubscribeByCode(shareCodeInput.trim());
    if (ok) {
      setShareCodeInput('');
      setPanelMode('none');
    }
  };

  const handleUpdateFile = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (file && selectedWatchlistId) {
      await onUpdateWatchlistCsv(selectedWatchlistId, file);
      e.target.value = '';
    }
  };

  const copyShareCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      setCopied(true);
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
      copyTimerRef.current = window.setTimeout(() => setCopied(false), CLIPBOARD_RESET_MS);
    } catch {
      setCopied(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!selected) return;
    setDeleting(true);
    try {
      await onDeleteWatchlist(selected.id);
      setConfirmingDelete(false);
    } finally {
      setDeleting(false);
    }
  };

  const pinnedLists = watchlists.filter((w) => w.pinned);
  const ownedLists = watchlists.filter((w) => w.owned && !w.pinned);
  const subscribedLists = watchlists.filter((w) => !w.owned && !w.pinned);
  const officialPublic = isGuest
    ? publicWatchlists
    : publicWatchlists.filter(
        (pub) => pub.official && !watchlists.some((mine) => mine.id === pub.id),
      );
  const discoverablePublic = publicWatchlists.filter(
    (pub) => !watchlists.some((mine) => mine.id === pub.id),
  );
  const virtualLabel = (kind: VirtualWatchlistResponse['kind']) => {
    if (kind === 'SEEN') return t('watchlist.virtualSeen');
    if (kind === 'IN_PROGRESS') return t('watchlist.virtualInProgress');
    return t('watchlist.virtualReviewed');
  };

  return (
    <div className="neo-panel-pink p-4 space-y-3">
      <div className="flex items-center justify-between gap-2 border-b border-[#FF1E8A]/35 pb-2">
        <div className="flex items-center gap-2 font-display text-sm font-bold text-[#FF5CA8]">
          <Ticket className="h-4 w-4" aria-hidden="true" />
          <span>{t('watchlist.title')}</span>
        </div>

        <div className="flex items-center gap-1.5">
          {onOpenLibrary && (
            <button
              type="button"
              onClick={onOpenLibrary}
              className="inline-flex items-center gap-1 rounded border border-[#FF5CA8]/50 bg-[#FF1E8A]/10 px-2 py-0.5 text-[11px] font-bold text-[#FF8DC7] transition hover:border-[#FF1E8A] hover:text-white"
            >
              {isGuest ? (
                <Search className="h-3 w-3" aria-hidden="true" />
              ) : (
                <FolderOpen className="h-3 w-3" aria-hidden="true" />
              )}
              <span>{isGuest ? t('library.guestSearchButton') : t('library.openButton')}</span>
            </button>
          )}
          {!isGuest && (
            <div className="hidden lg:flex items-center gap-1.5">
              <button
                type="button"
                aria-expanded={panelMode === 'subscribe'}
                onClick={() => setPanelMode((m) => (m === 'subscribe' ? 'none' : 'subscribe'))}
                className="inline-flex items-center gap-1 rounded border border-[#FF5CA8]/50 bg-[#FF1E8A]/10 px-2 py-0.5 text-[11px] font-bold text-[#FF8DC7] transition hover:border-[#FF1E8A] hover:text-white"
              >
                <Users className="h-3 w-3" aria-hidden="true" />
                <span>{panelMode === 'subscribe' ? t('common.close') : t('watchlist.follow')}</span>
              </button>
              <button
                type="button"
                aria-expanded={panelMode === 'import'}
                onClick={() => setPanelMode((m) => (m === 'import' ? 'none' : 'import'))}
                className="inline-flex items-center gap-1 rounded border-2 border-[#FF1E8A] bg-[#FF1E8A]/15 px-2 py-0.5 text-[11px] font-bold text-[#FF5CA8] transition hover:bg-[#FF1E8A] hover:text-white"
              >
                {panelMode === 'import' ? (
                  <X className="h-3 w-3" aria-hidden="true" />
                ) : (
                  <Plus className="h-3 w-3" aria-hidden="true" />
                )}
                <span>{panelMode === 'import' ? t('common.cancel') : t('watchlist.importShort')}</span>
              </button>
            </div>
          )}
        </div>
      </div>

      {!isGuest && panelMode === 'import' && (
        <form
          onSubmit={handleImport}
          className="hidden lg:block space-y-2 rounded border-2 border-[#FF1E8A]/60 bg-[#090118] p-3"
        >
          <input
            type="text"
            aria-label="New watchlist name"
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="Watchlist name..."
            className="w-full rounded border-2 border-pink-500/50 bg-[#1F0722] px-3 py-1.5 text-xs text-white placeholder-pink-300/40 focus:border-[#FF7A00] focus:outline-none"
          />
          <label className="flex cursor-pointer items-center justify-center gap-2 rounded border-2 border-dashed border-[#FF7A00]/80 bg-[#1F0722] px-3 py-2 text-xs font-bold text-[#FF9E44] hover:border-[#FF1E8A]">
            <Upload className="h-3.5 w-3.5" aria-hidden="true" />
            <span className="truncate">{newFile ? newFile.name : 'Choose IMDb CSV...'}</span>
            <input
              type="file"
              accept=".csv,text/csv"
              onChange={(e) => setNewFile(e.target.files?.[0] ?? null)}
              className="hidden"
            />
          </label>
          <button
            type="submit"
            disabled={!newName.trim() || !newFile}
            className="w-full rounded border-2 border-[#FF1E8A] bg-[#FF1E8A] px-3 py-1.5 text-xs font-extrabold text-white hover:brightness-110 disabled:opacity-40"
          >
            Upload Watchlist
          </button>
        </form>
      )}

      {!isGuest && panelMode === 'subscribe' && (
        <div className="hidden lg:block space-y-2.5 rounded border-2 border-purple-500/60 bg-[#090118] p-3 text-xs">
          <form onSubmit={handleSubscribeCode} className="flex gap-1.5">
            <input
              type="text"
              aria-label="Watchlist share code"
              value={shareCodeInput}
              onChange={(e) => setShareCodeInput(e.target.value)}
              placeholder="Paste share code..."
              className="flex-1 min-w-0 rounded border border-purple-500/60 bg-[#14062B] px-2.5 py-1.5 text-xs text-white placeholder-purple-300/40 focus:border-[#FF2A85] focus:outline-none"
            />
            <button
              type="submit"
              className="rounded bg-[#FF2A85] px-2.5 py-1.5 text-xs font-bold text-white hover:brightness-110"
            >
              Add
            </button>
          </form>

          {discoverablePublic.length > 0 && (
            <div className="space-y-1.5 border-t border-purple-800/60 pt-2">
              <p className="text-[10px] font-bold uppercase tracking-wider text-purple-300">Public Lists</p>
              <div className="max-h-28 space-y-1 overflow-y-auto">
                {discoverablePublic.map((pub) => (
                  <div key={pub.id} className="flex items-center justify-between gap-2 rounded bg-[#14062B] px-2 py-1">
                    <span className="truncate text-purple-100">
                      {pub.name} <span className="text-purple-400">by {pub.ownerName}</span>
                    </span>
                    <button
                      type="button"
                      onClick={() => void onSubscribePublic(pub.id)}
                      className="shrink-0 rounded bg-[#FF2A85] px-2 py-0.5 text-[10px] font-extrabold text-white transition hover:bg-[#FF5CA8]"
                    >
                      Follow
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      <div className="flex flex-wrap gap-2">
        <div className="relative min-w-[140px] flex-1">
          <select
            aria-label="Active watchlist"
            value={selectedWatchlistId ?? ''}
            onChange={(e) => onSelectWatchlist(e.target.value || null)}
            className="w-full appearance-none rounded border-2 border-[#FF1E8A]/50 bg-[#090118] pl-2.5 pr-8 py-2 text-xs font-semibold text-white focus:border-[#FF1E8A] focus:outline-none"
          >
            <option value="">{t('watchlist.selectPlaceholder')}</option>
            {pinnedLists.length > 0 && (
              <optgroup label={t('watchlist.pinnedGroup')}>
                {pinnedLists.map((w) => (
                  <option key={w.id} value={w.id}>
                    {translateWatchlistName(w.name, w.official)} ({w.itemCount})
                  </option>
                ))}
              </optgroup>
            )}
            {ownedLists.length > 0 && (
              <optgroup label={t('watchlist.myWatchlistsGroup')}>
                {ownedLists.map((w) => (
                  <option key={w.id} value={w.id}>
                    {w.name} ({w.itemCount})
                  </option>
                ))}
              </optgroup>
            )}
            {subscribedLists.length > 0 && (
              <optgroup label={t('watchlist.sharedGroup')}>
                {subscribedLists.map((w) => (
                  <option key={w.id} value={w.id}>
                    {t('watchlist.sharedItemLabel', {
                      name: translateWatchlistName(w.name, w.official),
                      owner: w.ownerName,
                      count: w.itemCount,
                    })}
                  </option>
                ))}
              </optgroup>
            )}
            {officialPublic.length > 0 && (
              <optgroup label={t('watchlist.publicGroup')}>
                {officialPublic.map((w) => (
                  <option key={w.id} value={w.id}>
                    {translateWatchlistName(w.name, w.official)} ({w.itemCount})
                  </option>
                ))}
              </optgroup>
            )}
            {!isGuest && virtualLists.length > 0 && (
              <optgroup label={t('watchlist.virtualGroup')}>
                {virtualLists.map((v) => (
                  <option key={v.id} value={v.id}>
                    {virtualLabel(v.kind)} ({v.itemCount})
                  </option>
                ))}
              </optgroup>
            )}
          </select>
          <ChevronDown
            className="pointer-events-none absolute right-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-[#FF5CA8]"
            aria-hidden="true"
          />
        </div>

        {!isGuest && selected && (
          <div className="hidden lg:flex items-center gap-1.5">
            {selected.owned ? (
              <>
                <input
                  ref={updateInputRef}
                  type="file"
                  accept=".csv,text/csv"
                  aria-label="Update watchlist CSV file"
                  onChange={handleUpdateFile}
                  className="hidden"
                />
                <button
                  type="button"
                  onClick={() => updateInputRef.current?.click()}
                  title="Update watchlist from CSV"
                  aria-label="Update watchlist from CSV"
                  className="inline-flex items-center gap-1 rounded border-2 border-[#FF1E8A] bg-[#FF1E8A]/15 px-2.5 py-2 text-xs font-bold text-[#FF5CA8] transition hover:bg-[#FF1E8A] hover:text-white"
                >
                  <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                </button>
                <button
                  type="button"
                  onClick={() => setConfirmingDelete(true)}
                  title="Delete watchlist"
                  aria-label="Delete watchlist"
                  className="inline-flex items-center justify-center rounded border-2 border-[#FF2E54] bg-[#FF2E54]/15 px-2.5 py-2 text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white"
                >
                  <Trash2 className="h-4 w-4" aria-hidden="true" />
                </button>
              </>
            ) : isSubscribed ? (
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

      {!isGuest && selected?.owned && (
        <div className="hidden lg:flex flex-wrap items-center justify-between gap-2 rounded border border-[#FF1E8A]/30 bg-[#090118]/75 px-2.5 py-1.5 text-[11px]">
          <div className="flex items-center gap-1">
            {(['PRIVATE', 'SHARED', 'PUBLIC'] as const).map((vis) => {
              const active = selected.visibility === vis;
              return (
                <button
                  key={vis}
                  type="button"
                  aria-pressed={active}
                  onClick={() => void onChangeVisibility(selected.id, vis)}
                  className={`inline-flex items-center gap-1 rounded px-2 py-0.5 font-bold transition ${
                    active ? 'bg-[#FF2A85] text-white' : 'text-pink-200/70 hover:text-white'
                  }`}
                >
                  {vis === 'PRIVATE' && <Lock className="h-2.5 w-2.5" aria-hidden="true" />}
                  {vis === 'SHARED' && <Link2 className="h-2.5 w-2.5" aria-hidden="true" />}
                  {vis === 'PUBLIC' && <Globe className="h-2.5 w-2.5" aria-hidden="true" />}
                    <span>
                      {vis === 'PRIVATE'
                        ? t('watchlist.visPrivate')
                        : vis === 'SHARED'
                          ? t('watchlist.visShared')
                          : t('watchlist.visPublic')}
                    </span>
                </button>
              );
            })}
          </div>

          {selected.shareCode && (
            <button
              type="button"
              onClick={() => void copyShareCode(selected.shareCode ?? '')}
              title="Copy share code"
              className="inline-flex items-center gap-1 rounded border border-[#FF5CA8]/45 bg-[#FF1E8A]/15 px-2 py-0.5 font-mono text-[11px] font-bold text-[#FF8DC7] hover:bg-[#FF1E8A]/25"
            >
              <Copy className="h-2.5 w-2.5" aria-hidden="true" />
              <span>{copied ? t('watchlist.copied') : selected.shareCode}</span>
            </button>
          )}
        </div>
      )}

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

      {!isGuest && confirmingDelete && selected && (
        <ConfirmDialog
          title={t('watchlist.deleteConfirmTitle')}
          description={t('watchlist.deleteConfirmBody', {
            name: translateWatchlistName(selected.name, selected.official),
          })}
          confirmLabel={t('watchlist.deleteConfirmAction')}
          busy={deleting}
          onConfirm={handleConfirmDelete}
          onCancel={() => setConfirmingDelete(false)}
        />
      )}
    </div>
  );
}
