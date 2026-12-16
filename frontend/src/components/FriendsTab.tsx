import { memo, useEffect, useRef, useState, type FormEvent } from 'react';
import {
  Check,
  Copy,
  RefreshCw,
  UserMinus,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import { useI18n } from '../i18n';
import { useScrollCue } from '../hooks/useScrollCue';
import type {
  FriendSummaryResponse,
  PendingFriendRequestResponse,
  SendFriendRequestResponse,
} from '../types/api';
import { CLIPBOARD_RESET_MS } from '../utils/constants';
import { ConfirmDialog } from './ui/ConfirmDialog';
import { ScrollCue } from './ui/ScrollCue';

export interface FriendsTabProps {
  friendCode: string | null;
  friends: FriendSummaryResponse[];
  incomingRequests: PendingFriendRequestResponse[];
  outgoingRequests: PendingFriendRequestResponse[];
  loading: boolean;
  error: string | null;
  onSendRequest: (identifier: string) => Promise<SendFriendRequestResponse | null>;
  onAcceptRequest: (requesterUserId: string) => Promise<boolean>;
  onDeclineRequest: (requesterUserId: string) => Promise<boolean>;
  onRemoveFriend: (otherUserId: string) => Promise<boolean>;
  onRegenerateCode: () => Promise<string | null>;
}

const FriendRow = memo(function FriendRow({
  friend,
  busy,
  onRequestUnfriend,
}: {
  friend: FriendSummaryResponse;
  busy: boolean;
  onRequestUnfriend: (friend: FriendSummaryResponse) => void;
}) {
  const { t } = useI18n();
  return (
    <div className="flex items-center justify-between gap-2 rounded border border-[#FF1E8A]/30 bg-[#090118]/80 px-3 py-2 text-xs">
      <div className="flex min-w-0 items-center gap-2">
        <Users className="h-3.5 w-3.5 shrink-0 text-[#FF5CA8]" aria-hidden="true" />
        <span className="truncate font-semibold text-white">{friend.username}</span>
      </div>
      <button
        type="button"
        disabled={busy}
        onClick={() => onRequestUnfriend(friend)}
        className="inline-flex shrink-0 items-center gap-1 rounded border border-[#FF2E54]/45 px-2 py-1 text-[11px] font-semibold text-[#FF2E54] transition hover:bg-[#FF2E54] hover:text-white disabled:opacity-40"
      >
        <UserMinus className="h-3 w-3" aria-hidden="true" />
        <span>{t('friends.unfriendAction')}</span>
      </button>
    </div>
  );
});

export function FriendsTab({
  friendCode,
  friends,
  incomingRequests,
  outgoingRequests,
  loading,
  error,
  onSendRequest,
  onAcceptRequest,
  onDeclineRequest,
  onRemoveFriend,
  onRegenerateCode,
}: FriendsTabProps) {
  const { t } = useI18n();
  const [identifier, setIdentifier] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [busyUserId, setBusyUserId] = useState<string | null>(null);
  const [copiedCode, setCopiedCode] = useState(false);
  const [regenerating, setRegenerating] = useState(false);
  const [confirmRegenerate, setConfirmRegenerate] = useState(false);
  const [confirmUnfriend, setConfirmUnfriend] = useState<FriendSummaryResponse | null>(null);
  const copyTimerRef = useRef<number | null>(null);
  const scrollContainerRef = useRef<HTMLDivElement | null>(null);

  const { canScrollDown: showScrollCue, updateScrollCue, scheduleScrollCueUpdate } = useScrollCue({
    containerRef: scrollContainerRef,
  });

  useEffect(() => {
    updateScrollCue();
  }, [friends.length, incomingRequests.length, outgoingRequests.length, updateScrollCue]);

  useEffect(() => {
    return () => {
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
    };
  }, []);

  const handleCopyCode = async () => {
    if (!friendCode) return;
    try {
      await navigator.clipboard.writeText(friendCode);
      setCopiedCode(true);
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
      copyTimerRef.current = window.setTimeout(() => setCopiedCode(false), CLIPBOARD_RESET_MS);
    } catch {
      setCopiedCode(false);
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = identifier.trim();
    if (!trimmed || submitting) return;
    setSubmitting(true);
    setFeedback(null);
    try {
      const result = await onSendRequest(trimmed);
      if (result) {
        setIdentifier('');
        setFeedback(
          result.status === 'ACCEPTED'
            ? t('friends.autoAcceptedFeedback', { name: result.username })
            : t('friends.requestSentFeedback', { name: result.username }),
        );
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleAccept = async (userId: string) => {
    if (busyUserId) return;
    setBusyUserId(userId);
    setFeedback(null);
    try {
      await onAcceptRequest(userId);
    } finally {
      setBusyUserId(null);
    }
  };

  const handleDecline = async (userId: string) => {
    if (busyUserId) return;
    setBusyUserId(userId);
    setFeedback(null);
    try {
      await onDeclineRequest(userId);
    } finally {
      setBusyUserId(null);
    }
  };

  const handleCancelOutgoing = async (userId: string) => {
    if (busyUserId) return;
    setBusyUserId(userId);
    setFeedback(null);
    try {
      await onRemoveFriend(userId);
    } finally {
      setBusyUserId(null);
    }
  };

  const handleConfirmUnfriend = async () => {
    if (!confirmUnfriend || busyUserId) return;
    const target = confirmUnfriend;
    setBusyUserId(target.userId);
    try {
      await onRemoveFriend(target.userId);
      setConfirmUnfriend(null);
    } finally {
      setBusyUserId(null);
    }
  };

  const handleConfirmRegenerate = async () => {
    if (regenerating) return;
    setRegenerating(true);
    try {
      await onRegenerateCode();
      setConfirmRegenerate(false);
    } finally {
      setRegenerating(false);
    }
  };

  return (
    <div className="relative flex h-full min-h-0 flex-col">
      <div
        ref={scrollContainerRef}
        onScroll={scheduleScrollCueUpdate}
        className="min-h-0 flex-1 space-y-4 overflow-y-auto scrollbar-none pb-6 pr-1"
      >
        <div className="rounded border border-[#FF1E8A]/35 bg-[#090118]/85 p-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-xs font-bold text-white">{t('friends.yourCodeHeading')}</p>
              <p className="text-[11px] text-pink-200/75">{t('friends.yourCodeHint')}</p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <span
                data-testid="my-friend-code"
                className="rounded border border-[#FF5CA8]/50 bg-[#14062B] px-3 py-1.5 font-mono text-xs font-bold tracking-wider text-[#FF8DC7]"
              >
                {friendCode ?? '----'}
              </span>
              <button
                type="button"
                disabled={!friendCode}
                onClick={() => void handleCopyCode()}
                className="inline-flex items-center gap-1.5 rounded border border-pink-500/40 bg-[#14062B] px-2.5 py-1.5 text-xs font-semibold text-pink-100 transition hover:border-[#FF5CA8] hover:text-white disabled:opacity-40"
              >
                {copiedCode ? (
                  <Check className="h-3.5 w-3.5 text-[#39FF14]" aria-hidden="true" />
                ) : (
                  <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                )}
                <span>{copiedCode ? t('watchlist.copied') : t('friends.copyCodeAction')}</span>
              </button>
              <button
                type="button"
                disabled={!friendCode || regenerating}
                onClick={() => setConfirmRegenerate(true)}
                className="inline-flex items-center gap-1.5 rounded border border-pink-500/35 px-2.5 py-1.5 text-xs font-semibold text-pink-200/85 transition hover:border-[#FF5CA8] hover:text-white disabled:opacity-40"
              >
                <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('friends.regenerateCodeAction')}</span>
              </button>
            </div>
          </div>
        </div>

        <form
          onSubmit={handleSubmit}
          className="space-y-2 rounded border border-[#FF1E8A]/35 bg-[#090118]/85 p-3"
        >
          <label htmlFor="add-friend-input" className="block text-xs font-bold text-white">
            {t('friends.addHeading')}
          </label>
          <p className="text-[11px] text-pink-200/75">{t('friends.addHint')}</p>
          <div className="flex flex-wrap items-center gap-2">
            <input
              id="add-friend-input"
              type="text"
              value={identifier}
              onChange={(e) => setIdentifier(e.target.value)}
              placeholder={t('friends.addPlaceholder')}
              aria-label={t('friends.addPlaceholder')}
              className="min-w-[200px] flex-1 rounded border border-[#FF1E8A]/45 bg-[#14062B] px-3 py-1.5 text-xs text-white placeholder-pink-300/45 focus:border-[#FF2A85] focus:outline-none"
            />
            <button
              type="submit"
              disabled={!identifier.trim() || submitting}
              className="inline-flex items-center gap-1.5 rounded border border-[#FF1E8A] bg-[#FF1E8A] px-3 py-1.5 text-xs font-bold text-white transition hover:brightness-110 disabled:opacity-40"
            >
              <UserPlus className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{t('friends.sendRequestAction')}</span>
            </button>
          </div>
          {error && <p className="text-xs text-[#FF2E54]">{error}</p>}
          {feedback && <p className="text-xs text-[#39FF14]">{feedback}</p>}
        </form>

        {incomingRequests.length > 0 && (
          <div className="space-y-1.5">
            <h3 className="text-xs font-bold text-[#39FF14]">
              {t('friends.incomingHeading')} ({incomingRequests.length})
            </h3>
            <div className="space-y-1.5">
              {incomingRequests.map((req) => (
                <div
                  key={req.userId}
                  className="flex items-center justify-between gap-2 rounded border border-[#39FF14]/35 bg-[#090118]/80 px-3 py-2 text-xs"
                >
                  <span className="truncate font-semibold text-white">{req.username}</span>
                  <div className="flex shrink-0 items-center gap-1.5">
                    <button
                      type="button"
                      disabled={busyUserId === req.userId}
                      onClick={() => void handleAccept(req.userId)}
                      className="inline-flex items-center gap-1 rounded bg-[#39FF14] px-2.5 py-1 text-[11px] font-bold text-[#090118] transition hover:brightness-110 disabled:opacity-40"
                    >
                      <Check className="h-3 w-3" aria-hidden="true" />
                      <span>{t('friends.acceptAction')}</span>
                    </button>
                    <button
                      type="button"
                      disabled={busyUserId === req.userId}
                      onClick={() => void handleDecline(req.userId)}
                      className="inline-flex items-center gap-1 rounded border border-pink-500/40 px-2 py-1 text-[11px] font-semibold text-pink-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54] disabled:opacity-40"
                    >
                      <X className="h-3 w-3" aria-hidden="true" />
                      <span>{t('friends.declineAction')}</span>
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

        {outgoingRequests.length > 0 && (
          <div className="space-y-1.5">
            <h3 className="text-xs font-bold text-pink-200">
              {t('friends.outgoingHeading')} ({outgoingRequests.length})
            </h3>
            <div className="space-y-1.5">
              {outgoingRequests.map((req) => (
                <div
                  key={req.userId}
                  className="flex items-center justify-between gap-2 rounded border border-[#FF1E8A]/30 bg-[#090118]/80 px-3 py-2 text-xs"
                >
                  <span className="truncate text-pink-100">{req.username}</span>
                  <button
                    type="button"
                    disabled={busyUserId === req.userId}
                    onClick={() => void handleCancelOutgoing(req.userId)}
                    className="rounded border border-pink-500/40 px-2 py-1 text-[11px] font-semibold text-pink-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54] disabled:opacity-40"
                  >
                    {t('friends.cancelRequestAction')}
                  </button>
                </div>
              ))}
            </div>
          </div>
        )}

        <div className="space-y-1.5">
          <h3 className="text-xs font-bold text-[#FF5CA8]">
            {t('friends.listHeading')} ({friends.length})
          </h3>
          {loading && friends.length === 0 ? (
            <div className="space-y-1.5" aria-hidden="true">
              <div className="h-10 rounded bg-[#FF1E8A]/10" />
              <div className="h-10 rounded bg-[#FF1E8A]/10" />
            </div>
          ) : friends.length === 0 ? (
            <p className="text-xs text-pink-200/70">{t('friends.emptyFriends')}</p>
          ) : (
            <div className="space-y-1.5">
              {friends.map((friend) => (
                <FriendRow
                  key={friend.userId}
                  friend={friend}
                  busy={busyUserId === friend.userId}
                  onRequestUnfriend={setConfirmUnfriend}
                />
              ))}
            </div>
          )}
        </div>
      </div>

      <ScrollCue
        visible={showScrollCue}
        iconClassName="h-4 w-4 animate-bounce text-[#FF5CA8]"
        testId="friends-scroll-cue"
      />

      {confirmRegenerate && (
        <ConfirmDialog
          title={t('friends.confirmRegenerateTitle')}
          description={t('friends.confirmRegenerateDesc')}
          confirmLabel={t('friends.regenerateCodeAction')}
          busy={regenerating}
          onConfirm={handleConfirmRegenerate}
          onCancel={() => {
            if (!regenerating) setConfirmRegenerate(false);
          }}
        />
      )}

      {confirmUnfriend && (
        <ConfirmDialog
          title={t('friends.confirmUnfriendTitle')}
          description={t('friends.confirmUnfriendDesc', { name: confirmUnfriend.username })}
          confirmLabel={t('friends.unfriendAction')}
          busy={busyUserId === confirmUnfriend.userId}
          onConfirm={handleConfirmUnfriend}
          onCancel={() => {
            if (!busyUserId) setConfirmUnfriend(null);
          }}
        />
      )}
    </div>
  );
}
