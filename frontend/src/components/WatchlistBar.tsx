import { ChevronDown, FolderOpen, Search, Star, Ticket } from 'lucide-react';
import { useI18n } from '../i18n';
import type { VirtualWatchlistResponse, WatchlistResponse } from '../types/api';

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

  const selected = isGuest
    ? null
    : (watchlists.find((w) => w.id === selectedWatchlistId) ??
      publicWatchlists.find((w) => w.id === selectedWatchlistId) ??
      null);
  const isSubscribed = selected ? watchlists.some((w) => w.id === selected.id) : false;

  const pinnedLists = [
    ...watchlists.filter((w) => w.pinned),
    ...publicWatchlists.filter(
      (pub) => pub.official && pub.pinned && !watchlists.some((mine) => mine.id === pub.id),
    ),
  ];
  const ownedLists = watchlists.filter((w) => w.owned && !w.pinned);
  const subscribedLists = watchlists.filter((w) => !w.owned && !w.pinned);
  const officialPublic = isGuest
    ? publicWatchlists
    : publicWatchlists.filter(
        (pub) => pub.official && !pub.pinned && !watchlists.some((mine) => mine.id === pub.id),
      );

  const virtualLabel = (kind: VirtualWatchlistResponse['kind']) => {
    if (kind === 'SEEN') return t('watchlist.virtualSeen');
    if (kind === 'IN_PROGRESS') return t('watchlist.virtualInProgress');
    return t('watchlist.virtualReviewed');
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
