import { memo, useEffect, useRef, useState } from 'react';
import { Check, Clapperboard, Eye, LogOut, Popcorn, Settings, Sparkles } from 'lucide-react';
import { useI18n } from '../i18n';
import type { PwaState } from '../hooks/usePwa';
import type { MediaItemResponse } from '../types/api';
import { handleMiddleClickNewTab, preventMiddleClickScroll } from '../utils/titleLink';
import { InstallAppAction } from './ui/InstallAppAction';

export interface ProfileStats {
  totalSeen: number;
  seenInWatchlist: number;
  watchlistTotal: number;
  topGenre: string | null;
}

interface ProfileBarProps {
  username: string;
  onOpenAccount: () => void;
  onLogout: () => Promise<void>;
  lastGeneratedPrompt: MediaItemResponse | null;
  recentSeen: MediaItemResponse[];
  onMarkLastSeen: (imdbId: string) => Promise<void>;
  onDismissPrompt: () => void;
  onOpenDetails?: (item: MediaItemResponse) => void;
  stats: ProfileStats;
  pwa?: Pick<PwaState, 'canInstall' | 'isStandalone' | 'showIosInstallTip' | 'promptInstall'>;
}

export const ProfileBar = memo(function ProfileBar({
  username,
  onOpenAccount,
  onLogout,
  lastGeneratedPrompt,
  recentSeen,
  onMarkLastSeen,
  onDismissPrompt,
  onOpenDetails,
  stats,
  pwa,
}: ProfileBarProps) {
  const { t, translateGenre, formatNumber } = useI18n();
  const progressPct =
    stats.watchlistTotal > 0 ? Math.round((stats.seenInWatchlist / stats.watchlistTotal) * 100) : 0;

  const [markedPromptId, setMarkedPromptId] = useState<string | null>(null);
  const [fadingPromptId, setFadingPromptId] = useState<string | null>(null);
  const fadeTimerRef = useRef<number | null>(null);
  const commitTimerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (fadeTimerRef.current !== null) window.clearTimeout(fadeTimerRef.current);
      if (commitTimerRef.current !== null) window.clearTimeout(commitTimerRef.current);
    };
  }, []);

  const isPromptMarked = Boolean(lastGeneratedPrompt && markedPromptId === lastGeneratedPrompt.imdbId);
  const isPromptFading = Boolean(lastGeneratedPrompt && fadingPromptId === lastGeneratedPrompt.imdbId);

  const handleMarkPromptSeen = (imdbId: string) => {
    if (isPromptMarked) return;
    setMarkedPromptId(imdbId);
    if (fadeTimerRef.current !== null) window.clearTimeout(fadeTimerRef.current);
    if (commitTimerRef.current !== null) window.clearTimeout(commitTimerRef.current);
    fadeTimerRef.current = window.setTimeout(() => {
      setFadingPromptId(imdbId);
    }, 280);
    commitTimerRef.current = window.setTimeout(() => {
      void onMarkLastSeen(imdbId);
    }, 580);
  };

  return (
    <div className="space-y-3">
      <div className="neo-panel-green p-4 space-y-3">
        <div className="flex items-center justify-between gap-2 border-b border-[#39FF14]/30 pb-2">
          <div className="flex items-center gap-2 font-display text-sm font-bold text-[#39FF14] min-w-0">
            <Popcorn className="h-4 w-4 shrink-0 text-[#39FF14]" aria-hidden="true" />
            <span className="truncate">{username}</span>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              type="button"
              onClick={onOpenAccount}
              title={t('profile.settings')}
              aria-label={t('profile.settings')}
              className="inline-flex min-h-[34px] min-w-[34px] items-center justify-center rounded border border-[#39FF14]/50 bg-[#090118] p-1.5 text-green-200 transition hover:border-[#00E5FF] hover:text-[#00E5FF] sm:min-h-0 sm:min-w-0 sm:p-1"
            >
              <Settings className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={onLogout}
              title={t('profile.signOut')}
              className="inline-flex min-h-[34px] items-center gap-1 rounded border border-[#39FF14]/50 bg-[#090118] px-2.5 py-1 text-[11px] font-bold text-green-200 transition hover:border-[#FF2E54] hover:text-[#FF2E54] sm:min-h-0 sm:px-2 sm:py-0.5"
            >
              <LogOut className="h-3 w-3" aria-hidden="true" />
              <span>{t('profile.signOut')}</span>
            </button>
          </div>
        </div>

        <div className="space-y-2.5 text-xs">
          <div className="grid grid-cols-2 gap-2">
            <div className="rounded border border-[#39FF14]/35 bg-[#090118]/80 p-2">
              <p className="text-[10px] uppercase tracking-wider text-green-300/70">{t('profile.totalSeen')}</p>
              <p className="font-display text-lg font-extrabold text-[#39FF14]">{formatNumber(stats.totalSeen)}</p>
            </div>
            <div className="rounded border border-[#39FF14]/35 bg-[#090118]/80 p-2">
              <p className="text-[10px] uppercase tracking-wider text-green-300/70">{t('profile.topGenre')}</p>
              <p className="truncate font-display text-sm font-bold text-white pt-0.5">
                {stats.topGenre ? translateGenre(stats.topGenre) : '—'}
              </p>
            </div>
          </div>

          {stats.watchlistTotal > 0 && (
            <div className="space-y-1">
              <div className="flex justify-between text-[11px] font-semibold text-green-200/80">
                <span>{t('profile.listProgress')}</span>
                <span className="text-[#39FF14]">
                  {stats.seenInWatchlist}/{stats.watchlistTotal} ({progressPct}%)
                </span>
              </div>
              <div
                role="progressbar"
                aria-valuenow={progressPct}
                aria-valuemin={0}
                aria-valuemax={100}
                aria-label="Watchlist progress"
                className="h-2 w-full overflow-hidden rounded border border-[#39FF14]/40 bg-[#090118]"
              >
                <div
                  className="h-full bg-[#39FF14] transition-all duration-300"
                  style={{ width: `${progressPct}%` }}
                />
              </div>
            </div>
          )}

          {recentSeen.length > 0 && (
            <div className="border-t border-[#39FF14]/25 pt-2 space-y-1.5">
              <div className="flex items-center gap-1.5 font-mono text-[10px] font-bold uppercase tracking-wider text-green-300/75">
                <Clapperboard className="h-3 w-3 text-[#39FF14]" aria-hidden="true" />
                <span>{t('profile.recentlyScreened')}</span>
              </div>
              <div className="space-y-1">
                {recentSeen.map((item) =>
                  onOpenDetails ? (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => onOpenDetails(item)}
                      onMouseDown={preventMiddleClickScroll}
                      onAuxClick={(e) => handleMiddleClickNewTab(e, { mediaId: item.id, title: item.title, releaseYear: item.releaseYear }, false)}
                      className="group flex w-full items-center justify-between gap-2 rounded border border-[#39FF14]/25 bg-[#090118]/80 px-2 py-1 text-left text-[11px] font-semibold text-green-100 transition hover:border-[#FFE600] hover:text-[#FFE600]"
                    >
                      <span className="truncate">{item.title}</span>
                      <span className="shrink-0 font-mono text-[10px] text-green-300/70 transition group-hover:text-[#FFE600]/70">
                        {item.releaseYear ?? '—'}
                      </span>
                    </button>
                  ) : (
                    <div
                      key={item.id}
                      className="flex items-center justify-between gap-2 rounded border border-[#39FF14]/25 bg-[#090118]/80 px-2 py-1 text-[11px] font-semibold text-green-100"
                    >
                      <span className="truncate">{item.title}</span>
                      <span className="shrink-0 font-mono text-[10px] text-green-300/70">
                        {item.releaseYear ?? '—'}
                      </span>
                    </div>
                  ),
                )}
              </div>
            </div>
          )}

          {pwa && (
            <div className="pt-0.5">
              <InstallAppAction pwa={pwa} variant="sidebar" />
            </div>
          )}
        </div>
      </div>

      {lastGeneratedPrompt && (
        <div
          className={`animate-pop-card flex flex-col gap-2.5 rounded-md border-2 border-[#FF7A00] bg-[#240D02] px-3.5 py-3 text-xs font-semibold text-orange-100 shadow-[4px_4px_0px_#FF7A00] transition-all duration-300 ${
            isPromptFading ? 'opacity-0 scale-95' : 'opacity-100 scale-100'
          }`}
        >
          <div className="flex items-start gap-2">
            <Sparkles className="h-4 w-4 shrink-0 text-[#FFE600] mt-0.5" aria-hidden="true" />
            <span>
              {t('profile.lastSessionLead')}{' '}
              {onOpenDetails ? (
                <button
                  type="button"
                  onClick={() => onOpenDetails(lastGeneratedPrompt)}
                  onMouseDown={preventMiddleClickScroll}
                  onAuxClick={(e) =>
                    handleMiddleClickNewTab(e, { mediaId: lastGeneratedPrompt.id, title: lastGeneratedPrompt.title, releaseYear: lastGeneratedPrompt.releaseYear }, false)
                  }
                  className="inline font-bold text-[#FF9E44] underline decoration-[#FF9E44]/55 underline-offset-2 transition hover:text-[#FFE600] hover:decoration-[#FFE600] text-left"
                >
                  {lastGeneratedPrompt.title}
                  {lastGeneratedPrompt.releaseYear ? ` (${lastGeneratedPrompt.releaseYear})` : ''}
                </button>
              ) : (
                <strong className="font-bold text-[#FF9E44]">
                  {lastGeneratedPrompt.title}
                  {lastGeneratedPrompt.releaseYear ? ` (${lastGeneratedPrompt.releaseYear})` : ''}
                </strong>
              )}
              . {t('profile.lastSessionQuestion')}
            </span>
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              disabled={isPromptMarked}
              onClick={() => handleMarkPromptSeen(lastGeneratedPrompt.id)}
              className={`inline-flex flex-1 items-center justify-center gap-1 rounded border-2 px-2.5 py-1 font-bold transition ${
                isPromptMarked
                  ? 'border-[#39FF14] bg-[#39FF14] font-extrabold text-[#090118]'
                  : 'border-[#FF7A00]/60 bg-[#1A0801] text-orange-200 hover:border-[#39FF14] hover:text-[#39FF14]'
              }`}
            >
              {isPromptMarked ? (
                <Check className="h-3.5 w-3.5" aria-hidden="true" />
              ) : (
                <Eye className="h-3.5 w-3.5" aria-hidden="true" />
              )}
              <span>{isPromptMarked ? t('profile.seen') : t('profile.markSeen')}</span>
            </button>
            <button
              type="button"
              disabled={isPromptMarked}
              onClick={onDismissPrompt}
              className="rounded border-2 border-[#FF7A00]/60 bg-[#1A0801] px-2.5 py-1 font-bold text-orange-200 transition hover:border-[#FF9E44] hover:text-white disabled:opacity-50"
            >
              {t('profile.skip')}
            </button>
          </div>
        </div>
      )}
    </div>
  );
});
