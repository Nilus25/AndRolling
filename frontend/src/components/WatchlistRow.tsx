import { memo, type MouseEvent } from 'react';
import { BookmarkMinus, BookmarkPlus, Check, ExternalLink, Eye, Play, Star } from 'lucide-react';
import { useI18n } from '../i18n';
import { telemetry } from '../telemetry';
import type { MatchedStreamingOfferResponse, MediaItemResponse } from '../types/api';
import { isEpisodicMediaType, sanitizeExternalUrl } from '../utils/formatters';
import { handleMiddleClickNewTab, preventMiddleClickScroll } from '../utils/titleLink';
import { TitleMetaPreview, TitleOriginalSubtitle } from './TitleMetaPreview';

interface WatchlistRowProps {
  item: MediaItemResponse;
  seen: boolean;
  inProgress?: boolean;
  matchedOffers?: MatchedStreamingOfferResponse[];
  isGuest?: boolean;
  onToggleSeen: (imdbId: string, currentlySeen: boolean) => Promise<void>;
  onToggleProgress?: (mediaId: string, currentlyInProgress: boolean) => Promise<void>;
  onOpenReview?: (item: MediaItemResponse) => void;
  onOpenDetails?: (item: MediaItemResponse) => void;
  onRemoveItem?: (item: MediaItemResponse) => Promise<void> | void;
  onBookmarkItem?: (item: MediaItemResponse) => void;
  inAnyOwnedWatchlist?: boolean;
}

export const WatchlistRow = memo(function WatchlistRow({
  item,
  seen,
  inProgress = false,
  matchedOffers: _matchedOffers,
  isGuest = false,
  onToggleSeen,
  onToggleProgress,
  onOpenReview,
  onOpenDetails,
  onRemoveItem,
  onBookmarkItem,
  inAnyOwnedWatchlist = false,
}: WatchlistRowProps) {
  const { t } = useI18n();
  const isEpisodic = isEpisodicMediaType(item.mediaType);
  const safeHref = sanitizeExternalUrl(item.imdbUrl);

  const handleRowClick = (event: MouseEvent<HTMLDivElement>) => {
    if ((event.target as HTMLElement | null)?.closest('a, button')) return;
    if (onOpenDetails) {
      onOpenDetails(item);
      return;
    }
    if (!safeHref) return;
    telemetry.trackEvent('title_action', { action: 'imdb_click', surface: 'cinematheque' });
    window.open(safeHref, '_blank', 'noopener,noreferrer');
  };

  const handleRowMouseDown = (event: MouseEvent<HTMLDivElement>) => {
    if (event.button !== 1) return;
    if ((event.target as HTMLElement | null)?.closest('a')) return;
    if (onOpenDetails) {
      event.preventDefault();
    }
  };

  const handleRowAuxClick = (event: MouseEvent<HTMLDivElement>) => {
    if (event.button !== 1) return;
    if ((event.target as HTMLElement | null)?.closest('a, button')) return;
    if (!onOpenDetails) return;
    handleMiddleClickNewTab(event, { mediaId: item.id, title: item.title, releaseYear: item.releaseYear }, isGuest);
  };

  return (
    <div
      onClick={handleRowClick}
      onMouseDown={handleRowMouseDown}
      onAuxClick={handleRowAuxClick}
      className={`film-cell group flex items-stretch select-none caret-transparent ${
        seen ? 'film-cell-seen' : inProgress ? 'film-cell-started' : ''
      }`}
    >
      <div aria-hidden="true" className="film-cell-rail border-r border-orange-500/35" />

      <div className="flex min-w-0 flex-1 flex-col gap-1.5 px-3 py-2.5">
        <div className="flex items-start justify-between gap-2">
          <div className="min-w-0 flex-1">
            {onOpenDetails ? (
              <button
                type="button"
                onClick={() => onOpenDetails(item)}
                onMouseDown={preventMiddleClickScroll}
                onAuxClick={(e) => handleMiddleClickNewTab(e, { mediaId: item.id, title: item.title, releaseYear: item.releaseYear }, isGuest)}
                className="inline-flex max-w-full items-center gap-1.5 text-left text-sm font-bold text-white transition group-hover:text-[#FFE600] hover:text-[#FFE600] focus:outline-none focus-visible:text-[#FFE600]"
              >
                <span className="truncate">{item.title}</span>
              </button>
            ) : safeHref ? (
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
            <TitleOriginalSubtitle item={item} />
          </div>

          {!isGuest && onRemoveItem ? (
            <button
              type="button"
              aria-label={`${t('browser.removeFromWatchlist')}: ${item.title}`}
              title={t('browser.removeFromWatchlist')}
              onClick={() => void onRemoveItem(item)}
              className="relative z-10 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded border border-[#D9534F]/30 bg-[#1C0A0C]/70 text-[#E06C65]/75 transition hover:border-[#E06C65]/75 hover:bg-[#3B1014]/85 hover:text-[#FCA5A5] focus:outline-none focus-visible:ring-1 focus-visible:ring-[#E06C65]"
            >
              <BookmarkMinus className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          ) : (
            !isGuest && onBookmarkItem && (
              <button
                type="button"
                aria-label={`${t('titleViewer.manageWatchlists')}: ${item.title}`}
                title={
                  inAnyOwnedWatchlist
                    ? `${t('titleViewer.manageWatchlists')} · ${t('catalogSearch.inList')}`
                    : t('titleViewer.manageWatchlists')
                }
                onClick={(e) => {
                  e.stopPropagation();
                  onBookmarkItem(item);
                }}
                className={`relative z-10 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded border transition focus:outline-none focus-visible:ring-1 focus-visible:ring-[#00E5FF] ${
                  inAnyOwnedWatchlist
                    ? 'border-[#00E5FF]/65 bg-[#090118] text-[#00E5FF] hover:border-[#00E5FF] hover:bg-[#00E5FF]/15'
                    : 'border-[#FF7A00]/40 bg-[#090118] text-orange-200/80 hover:border-[#00E5FF] hover:text-[#00E5FF]'
                }`}
              >
                <BookmarkPlus className="h-3.5 w-3.5" aria-hidden="true" />
              </button>
            )
          )}
        </div>

        <div className="flex items-end justify-between gap-2">
          <div className="min-w-0 flex-1">
            <TitleMetaPreview item={item} />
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
                      : 'border-[#9B6BFF]/35 bg-[#090118] text-[#C8B2FF]/65 opacity-60 hover:border-[#9B6BFF] hover:text-[#9B6BFF] hover:opacity-100'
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
