import { useEffect, useMemo, useState } from 'react';
import { Check, UserPlus, Users, X } from 'lucide-react';
import { api, type ApiClient } from '../api/client';
import { useI18n } from '../i18n';
import type {
  DirectShareRecipientResponse,
  FriendSummaryResponse,
  WatchlistResponse,
} from '../types/api';
import { getErrorMessage, isAbortError } from '../utils/errors';

interface ShareWatchlistWithFriendsPanelProps {
  watchlist: WatchlistResponse;
  friends: FriendSummaryResponse[];
  onClose?: () => void;
  onOpenFriendsTab?: () => void;
  onSharesChanged?: () => Promise<void> | void;
  apiClient?: ApiClient;
}

interface LoadedSharesState {
  watchlistId: string;
  recipients: DirectShareRecipientResponse[];
  error: string | null;
}

export function ShareWatchlistWithFriendsPanel({
  watchlist,
  friends,
  onClose,
  onOpenFriendsTab,
  onSharesChanged,
  apiClient = api,
}: ShareWatchlistWithFriendsPanelProps) {
  const { t } = useI18n();
  const [loaded, setLoaded] = useState<LoadedSharesState | null>(null);
  const [busyFriendId, setBusyFriendId] = useState<string | null>(null);
  const [mutationError, setMutationError] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    apiClient
      .listWatchlistDirectShares(watchlist.id, controller.signal)
      .then((list) => {
        if (controller.signal.aborted) return;
        setLoaded({ watchlistId: watchlist.id, recipients: list, error: null });
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted || isAbortError(err)) return;
        setLoaded({ watchlistId: watchlist.id, recipients: [], error: getErrorMessage(err) });
      });
    return () => controller.abort();
  }, [apiClient, watchlist.id]);

  const isCurrent = loaded?.watchlistId === watchlist.id;
  const loading = !isCurrent;
  const recipients = useMemo(
    () => (isCurrent ? loaded.recipients : []),
    [isCurrent, loaded],
  );
  const error = mutationError ?? (isCurrent ? loaded.error : null);

  const sharedSet = useMemo(
    () => new Set(recipients.map((r) => r.userId)),
    [recipients],
  );

  const toggleFriendShare = async (friend: FriendSummaryResponse) => {
    if (busyFriendId) return;
    const isShared = sharedSet.has(friend.userId);
    setBusyFriendId(friend.userId);
    setMutationError(null);
    try {
      if (isShared) {
        await apiClient.revokeWatchlistDirectShare(watchlist.id, friend.userId);
        setLoaded((prev) =>
          prev && prev.watchlistId === watchlist.id
            ? {
                ...prev,
                recipients: prev.recipients.filter((r) => r.userId !== friend.userId),
              }
            : prev,
        );
      } else {
        await apiClient.shareWatchlistWithFriend(watchlist.id, friend.userId);
        setLoaded((prev) =>
          prev && prev.watchlistId === watchlist.id
            ? {
                ...prev,
                recipients: [
                  ...prev.recipients,
                  {
                    userId: friend.userId,
                    username: friend.username,
                    sharedAt: new Date().toISOString(),
                  },
                ],
              }
            : prev,
        );
      }
      await onSharesChanged?.();
    } catch (err: unknown) {
      setMutationError(getErrorMessage(err));
    } finally {
      setBusyFriendId(null);
    }
  };

  return (
    <div className="space-y-2 rounded border border-[#FF1E8A]/45 bg-[#14062B]/90 p-2.5 text-xs">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5 font-bold text-[#FF8DC7]">
          <Users className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
          <span>{t('friends.shareWithFriendsTitle')}</span>
        </div>
        {onClose && (
          <button
            type="button"
            onClick={onClose}
            aria-label={t('common.close')}
            className="rounded border border-pink-500/40 p-0.5 text-pink-200 hover:border-[#FF5CA8] hover:text-white"
          >
            <X className="h-3 w-3" aria-hidden="true" />
          </button>
        )}
      </div>

      {watchlist.visibility === 'FRIENDS' && (
        <p className="rounded border border-[#FF1E8A]/30 bg-[#090118]/75 px-2.5 py-1.5 text-[11px] text-pink-100/90">
          {t('friends.friendsVisibilityAutoNote')}
        </p>
      )}

      {error && <p className="text-[11px] text-[#FF2E54]">{error}</p>}

      {loading ? (
        <div className="h-8 rounded bg-[#FF1E8A]/10" aria-hidden="true" />
      ) : friends.length === 0 ? (
        <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-pink-200/75">
          <span>{t('friends.noFriendsToShare')}</span>
          {onOpenFriendsTab && (
            <button
              type="button"
              onClick={onOpenFriendsTab}
              className="inline-flex items-center gap-1 rounded border border-[#FF5CA8]/50 px-2 py-0.5 text-[11px] font-semibold text-[#FF8DC7] hover:border-[#FF1E8A] hover:text-white"
            >
              <UserPlus className="h-3 w-3" aria-hidden="true" />
              <span>{t('friends.openFriendsTabAction')}</span>
            </button>
          )}
        </div>
      ) : (
        <div className="max-h-40 space-y-1 overflow-y-auto scrollbar-none">
          {friends.map((friend) => {
            const isShared = sharedSet.has(friend.userId);
            const busy = busyFriendId === friend.userId;
            return (
              <div
                key={friend.userId}
                className="flex items-center justify-between gap-2 rounded border border-[#FF1E8A]/25 bg-[#090118]/80 px-2.5 py-1.5"
              >
                <span className="truncate font-semibold text-white">{friend.username}</span>
                <button
                  type="button"
                  disabled={busy}
                  aria-pressed={isShared}
                  onClick={() => void toggleFriendShare(friend)}
                  className={`inline-flex shrink-0 items-center gap-1 rounded border px-2 py-0.5 text-[11px] font-semibold transition disabled:opacity-40 ${
                    isShared
                      ? 'border-[#39FF14]/60 bg-[#39FF14]/15 text-[#39FF14] hover:border-[#FF2E54] hover:bg-[#FF2E54]/15 hover:text-[#FF2E54]'
                      : 'border-pink-500/40 text-pink-200 hover:border-[#FF5CA8] hover:text-white'
                  }`}
                >
                  {isShared && <Check className="h-3 w-3" aria-hidden="true" />}
                  <span>
                    {isShared ? t('friends.sharedBadge') : t('friends.shareAction')}
                  </span>
                </button>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
