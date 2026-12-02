import { memo, type MouseEvent } from 'react';
import { Check, Clock, ExternalLink, Eye, Star, Users } from 'lucide-react';
import { useI18n } from '../i18n';
import { telemetry } from '../telemetry';
import type { MediaItemResponse } from '../types/api';
import { formatRuntime, formatVotes, sanitizeExternalUrl } from '../utils/formatters';

interface WatchlistRowProps {
  item: MediaItemResponse;
  seen: boolean;
  isGuest?: boolean;
  onToggleSeen: (imdbId: string, currentlySeen: boolean) => Promise<void>;
}

export const WatchlistRow = memo(function WatchlistRow({
  item,
  seen,
  isGuest = false,
  onToggleSeen,
}: WatchlistRowProps) {
  const { t, translateMediaType } = useI18n();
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
        seen ? 'film-cell-seen' : ''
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
              className={`relative z-10 inline-flex shrink-0 items-center gap-1.5 rounded border-2 px-2.5 py-0.5 text-xs font-bold transition ${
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
          )}
        </div>
      </div>

      <div aria-hidden="true" className="film-cell-rail border-l border-orange-500/35" />
    </div>
  );
});
