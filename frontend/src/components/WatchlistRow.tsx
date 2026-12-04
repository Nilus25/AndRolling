import { memo, type MouseEvent } from 'react';
import { Check, Clock, ExternalLink, Eye, Play, Star, Users } from 'lucide-react';
import { useI18n } from '../i18n';
import { telemetry } from '../telemetry';
import type { MediaItemResponse } from '../types/api';
import {
  formatRuntime,
  formatVotes,
  isEpisodicMediaType,
  sanitizeExternalUrl,
} from '../utils/formatters';

interface WatchlistRowProps {
  item: MediaItemResponse;
  seen: boolean;
  inProgress?: boolean;
  isGuest?: boolean;
  onToggleSeen: (imdbId: string, currentlySeen: boolean) => Promise<void>;
  onToggleProgress?: (mediaId: string, currentlyInProgress: boolean) => Promise<void>;
  onOpenReview?: (item: MediaItemResponse) => void;
}

export const WatchlistRow = memo(function WatchlistRow({
  item,
  seen,
  inProgress = false,
  isGuest = false,
  onToggleSeen,
  onToggleProgress,
  onOpenReview,
}: WatchlistRowProps) {
  const { t, translateMediaType } = useI18n();
  const isEpisodic = isEpisodicMediaType(item.mediaType);
  const showOriginal = Boolean(
    item.originalTitle && item.originalTitle.toLowerCase() !== item.title.toLowerCase(),
  );
  const safeHref = sanitizeExternalUrl(item.imdbUrl);

  const handleRowClick = (event: MouseEvent<HTMLDivElement>) => {
    if (!safeHref) return;
    if ((event.target as HTMLElement | null)?.closest('a, button')) return;
    telemetry.trackEvent('title_action', { action: 'imdb_click', surface: 'cinematheque' });
    window.open(safeHref, '_blank', 'noopener,noreferrer');
  };

  return (
    <div
      onClick={handleRowClick}
      className={`film-cell group flex items-stretch select-none caret-transparent ${
        seen ? 'film-cell-seen' : inProgress ? 'film-cell-started' : ''
      }`}
    >
      <div aria-hidden="true" className="film-cell-rail border-r border-orange-500/35" />

      <div className="flex min-w-0 flex-1 flex-col gap-1.5 px-3 py-2.5">
        <div className="min-w-0">
          {safeHref ? (
            <a
              href={safeHref}
              target="_blank"
              rel="noreferrer"
              className="inline-flex max-w-full items-center gap-1.5 text-sm font-bold text-white transition group-hover:text-[#FFE600] focus:outline-none"
            >
              <span className="truncate">{item.title}</span>
              <ExternalLink
                className="h-3 w-3 shrink-0 text-[#FF9E44] transition group-hover:text-[#FFE600]"
                aria-hidden="true"
              />
            </a>
          ) : (
            <span className="inline-flex max-w-full items-center gap-1.5 text-sm font-bold text-white">
              <span className="truncate">{item.title}</span>
            </span>
          )}
          {showOriginal && (
            <p className="truncate text-[11px] italic text-purple-200/55">{item.originalTitle}</p>
          )}
        </div>

        <div className="flex items-end justify-between gap-2">
          <div className="flex min-w-0 flex-wrap items-center gap-2 text-xs font-semibold text-orange-100/70">
            {item.releaseYear && <span>{item.releaseYear}</span>}
            {item.rating !== null && (
              <span className="inline-flex items-center gap-0.5 font-extrabold text-[#FFE600]">
                <Star className="h-3 w-3 fill-[#FFE600]" aria-hidden="true" />
                {item.rating}
              </span>
            )}
            {(item.appRatingCount ?? 0) > 0 && item.appRating !== null && item.appRating !== undefined && (
              <span
                className="inline-flex items-center gap-0.5 font-bold text-[#C8B2FF]"
                title={t('review.appScore')}
              >
                <Star className="h-3 w-3 fill-[#9B6BFF] text-[#9B6BFF]" aria-hidden="true" />
                {item.appRating.toFixed(2)} ({item.appRatingCount})
              </span>
            )}
            {item.runtimeMinutes !== null && (
              <span className="inline-flex items-center gap-0.5 text-[#00E5FF]">
                <Clock className="h-3 w-3" aria-hidden="true" />
                {formatRuntime(item.runtimeMinutes)}
              </span>
            )}
            {item.numVotes !== null && (
              <span className="inline-flex items-center gap-0.5 text-purple-200/70">
                <Users className="h-3 w-3" aria-hidden="true" />
                {formatVotes(item.numVotes)}
              </span>
            )}
            <span className="text-[#FF5CA8]">{translateMediaType(item.mediaType)}</span>
            {item.director && <span className="truncate">{item.director}</span>}
          </div>

          {!isGuest && (
            <div className="relative z-10 flex shrink-0 flex-col items-stretch gap-1">
              {isEpisodic && !seen && onToggleProgress && (
                <button
                  type="button"
                  aria-pressed={inProgress}
                  aria-label={inProgress ? `Clear started on ${item.title}` : `Mark ${item.title} started`}
                  onClick={() => {
                    telemetry.trackEvent('title_action', {
                      action: inProgress ? 'clear_progress' : 'start_progress',
                      surface: 'cinematheque',
                    });
                    void onToggleProgress(item.id, inProgress);
                  }}
                  className={`inline-flex shrink-0 self-end items-center gap-1 rounded-full border px-2 py-0 text-[9px] font-extrabold uppercase tracking-widest leading-[15px] transition ${
                    inProgress
                      ? 'border-[#9B6BFF] bg-[#9B6BFF] text-[#090118] shadow-[0_0_8px_rgba(155,107,255,0.5)]'
                      : 'border-[#9B6BFF]/50 bg-[#090118] text-[#C8B2FF]/80 hover:border-[#9B6BFF] hover:text-[#9B6BFF]'
                  }`}
                >
                  <Play className={`h-2 w-2 ${inProgress ? 'fill-[#090118]' : ''}`} aria-hidden="true" />
                  <span>{inProgress ? t('browser.started') : t('browser.start')}</span>
                </button>
              )}
              {seen && onOpenReview && (
                <button
                  type="button"
                  aria-label={`${t('review.modalTitle')}: ${item.title}`}
                  onClick={() => onOpenReview(item)}
                  className={`inline-flex w-full shrink-0 items-center justify-center gap-1.5 rounded border-2 px-2.5 py-0.5 text-xs font-bold transition ${
                    item.userRating !== null && item.userRating !== undefined
                      ? 'border-[#9B6BFF] bg-[#9B6BFF] text-[#090118] shadow-[0_0_8px_rgba(155,107,255,0.45)]'
                      : item.lastWatchedAt
                        ? 'border-[#9B6BFF] bg-[#9B6BFF]/25 text-[#E9D5FF]'
                        : 'border-[#9B6BFF]/60 bg-[#090118] text-[#C8B2FF] hover:border-[#9B6BFF] hover:text-[#9B6BFF]'
                  }`}
                >
                  <Star
                    className={`h-3.5 w-3.5 ${
                      item.userRating !== null && item.userRating !== undefined ? 'fill-[#090118]' : ''
                    }`}
                    aria-hidden="true"
                  />
                  <span>
                    {item.userRating !== null && item.userRating !== undefined
                      ? item.userRating.toFixed(1)
                      : item.lastWatchedAt
                        ? t('review.badgeReviewed')
                        : t('review.badgeAdd')}
                  </span>
                </button>
              )}
              <button
                type="button"
                aria-pressed={seen}
                aria-label={seen ? `Mark ${item.title} unseen` : `Mark ${item.title} seen`}
                onClick={() => {
                  if (!seen) {
                    telemetry.trackEvent('title_action', { action: 'mark_seen', surface: 'cinematheque' });
                  }
                  void onToggleSeen(item.id, seen);
                }}
                className={`inline-flex w-full shrink-0 items-center justify-center gap-1.5 rounded border-2 px-2.5 py-0.5 text-xs font-bold transition ${
                  seen
                    ? 'border-[#39FF14] bg-[#39FF14] text-[#090118]'
                    : 'border-[#FF7A00]/60 bg-[#090118] text-orange-100 hover:border-[#39FF14] hover:text-[#39FF14]'
                }`}
              >
                {seen ? (
                  <Check className="h-3.5 w-3.5" aria-hidden="true" />
                ) : (
                  <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                )}
                <span>{seen ? t('browser.seen') : t('browser.mark')}</span>
              </button>
            </div>
          )}
        </div>
      </div>

      <div aria-hidden="true" className="film-cell-rail border-l border-orange-500/35" />
    </div>
  );
});
