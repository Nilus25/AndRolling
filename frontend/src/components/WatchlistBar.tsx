import { memo } from 'react';
import { FolderOpen, Search, Star, Ticket, UserPlus } from 'lucide-react';
import { useI18n } from '../i18n';
import type { VirtualWatchlistResponse, WatchlistResponse } from '../types/api';
import { WatchlistTreeSelector } from './WatchlistTreeSelector';

export interface WatchlistStats {
  total: number;
  unseenCount: number;
  avgRating: string | null;
  topGenre: string | null;
}

type WatchlistBarProps = {
  watchlists: WatchlistResponse[];
  publicWatchlists: WatchlistResponse[];
  virtualLists?: VirtualWatchlistResponse[];
  selectedWatchlistId: string | null;
  isGuest?: boolean;
  onSelectWatchlist: (id: string | null) => void;
  onOpenLibrary?: () => void;
  incomingFriendRequestsCount?: number;
  onSubscribePublic: (id: string) => Promise<boolean>;
  onUnsubscribe: (id: string) => Promise<boolean>;
  stats: WatchlistStats | null;
};

export const WatchlistBar = memo(function WatchlistBar({
  watchlists,
  publicWatchlists,
  virtualLists = [],
  selectedWatchlistId,
  isGuest = false,
  onSelectWatchlist,
  onOpenLibrary,
  incomingFriendRequestsCount = 0,
  onSubscribePublic,
  onUnsubscribe,
  stats,
}: WatchlistBarProps) {
  const { t, translateGenre, formatNumber } = useI18n();

  const selected = isGuest
    ? null
    : (watchlists.find((w) => w.id === selectedWatchlistId) ??
      publicWatchlists.find((w) => w.id === selectedWatchlistId) ??
      null);
  const isSubscribed = selected ? watchlists.some((w) => w.id === selected.id) : false;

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
            title={
              !isGuest && incomingFriendRequestsCount > 0
                ? t('library.openButtonWithFriendRequests', { count: incomingFriendRequestsCount })
                : undefined
            }
            aria-label={
              !isGuest && incomingFriendRequestsCount > 0
                ? t('library.openButtonWithFriendRequests', { count: incomingFriendRequestsCount })
                : undefined
            }
            className="inline-flex items-center gap-1.5 rounded border-2 border-[#FF1E8A] bg-[#FF1E8A]/20 px-3 py-1 text-xs font-extrabold text-white transition hover:bg-[#FF1E8A] hover:shadow-[0_0_12px_rgba(255,30,138,0.5)]"
          >
            {isGuest ? (
              <Search className="h-3.5 w-3.5" aria-hidden="true" />
            ) : (
              <FolderOpen className="h-3.5 w-3.5" aria-hidden="true" />
            )}
            <span>{isGuest ? t('library.guestSearchButton') : t('library.openButton')}</span>
            {!isGuest && incomingFriendRequestsCount > 0 && (
              <span
                data-testid="manage-friend-requests-badge"
                className="inline-flex items-center gap-0.5 rounded-full bg-[#39FF14] px-1.5 py-0.5 font-mono text-[10px] font-extrabold leading-none text-[#090118]"
              >
                <UserPlus className="h-2.5 w-2.5 shrink-0" aria-hidden="true" />
                <span>{incomingFriendRequestsCount}</span>
              </span>
            )}
          </button>
        )}
      </div>

      <div className="flex flex-wrap gap-2">
        <WatchlistTreeSelector
          watchlists={watchlists}
          publicWatchlists={publicWatchlists}
          virtualLists={virtualLists}
          selectedWatchlistId={selectedWatchlistId}
          isGuest={isGuest}
          onSelectWatchlist={onSelectWatchlist}
        />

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
});
