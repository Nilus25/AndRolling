import { Clock, Star, Users } from 'lucide-react';
import { useI18n, type TranslationKey } from '../i18n';
import type { MediaItemResponse } from '../types/api';
import { formatRuntime, formatVotes } from '../utils/formatters';

interface TitleOriginalSubtitleProps {
  item: MediaItemResponse;
  className?: string;
}

export function TitleOriginalSubtitle({
  item,
  className = 'truncate text-[11px] italic text-purple-200/55',
}: TitleOriginalSubtitleProps) {
  const { t } = useI18n();
  if (!item.originalTitle || item.originalTitle.toLowerCase() === item.title.toLowerCase()) {
    return null;
  }
  return (
    <p className={className} title={`${t('preview.originalTitle')}: ${item.originalTitle}`}>
      {item.originalTitle}
    </p>
  );
}

interface TitleMetaPreviewProps {
  item: MediaItemResponse;
  className?: string;
}

export type ScoreSourcePrefix = 'AndRolling' | 'TMDB' | 'IMDb';

export function resolveScoreSourcePrefix(item: MediaItemResponse): ScoreSourcePrefix | null {
  if (item.rating === null || item.rating === undefined) {
    return null;
  }
  const isAndRolling =
    (item.appRatingCount ?? 0) > 0 &&
    item.appRating !== null &&
    item.appRating !== undefined &&
    item.rating === item.appRating;
  if (isAndRolling) {
    return 'AndRolling';
  }
  if (item.tmdbRating !== null && item.tmdbRating !== undefined && item.rating === item.tmdbRating) {
    return item.imdbRating === item.tmdbRating ? 'IMDb' : 'TMDB';
  }
  if (item.imdbRating !== null && item.imdbRating !== undefined && item.rating === item.imdbRating) {
    return 'IMDb';
  }
  return null;
}

export function resolveScoreTooltipKey(item: MediaItemResponse): TranslationKey {
  const source = resolveScoreSourcePrefix(item);
  if (source === 'AndRolling') {
    return 'review.appScore';
  }
  if (source === 'TMDB') {
    return 'preview.tmdbScore';
  }
  if (source === 'IMDb') {
    return item.imdbRating === item.tmdbRating ? 'preview.score' : 'preview.imdbScore';
  }
  return 'preview.score';
}

function resolveVotesTooltipKey(item: MediaItemResponse): TranslationKey {
  const isAndRolling = (item.appRatingCount ?? 0) > 0 && item.numVotes === item.appRatingCount;
  if (isAndRolling) {
    return 'preview.appVotes';
  }
  if (item.tmdbVotes !== null && item.tmdbVotes !== undefined && item.numVotes === item.tmdbVotes) {
    return item.imdbVotes === item.tmdbVotes ? 'preview.votes' : 'preview.tmdbVotes';
  }
  if (item.imdbVotes !== null && item.imdbVotes !== undefined && item.numVotes === item.imdbVotes) {
    return 'preview.imdbVotes';
  }
  return 'preview.votes';
}

export function TitleMetaPreview({
  item,
  className = 'text-xs font-semibold text-orange-100/70',
}: TitleMetaPreviewProps) {
  const { t, translateMediaType } = useI18n();
  const isAndRollingScore =
    (item.appRatingCount ?? 0) > 0 &&
    item.appRating !== null &&
    item.appRating !== undefined &&
    item.rating === item.appRating;
  const scoreTooltip = t(resolveScoreTooltipKey(item));
  const votesTooltip = t(resolveVotesTooltipKey(item));

  return (
    <div className={`flex min-w-0 flex-wrap items-center gap-2 ${className}`}>
      {item.releaseYear && <span title={t('preview.releaseYear')}>{item.releaseYear}</span>}
      {item.rating !== null && (
        <span
          className="inline-flex items-center gap-0.5 font-extrabold text-[#FFE600]"
          title={scoreTooltip}
        >
          <Star className="h-3 w-3 fill-[#FFE600]" aria-hidden="true" />
          {isAndRollingScore ? item.rating.toFixed(2) : item.rating}
        </span>
      )}
      {item.runtimeMinutes !== null && (
        <span
          className="inline-flex items-center gap-0.5 text-[#00E5FF]"
          title={t('preview.runtime')}
        >
          <Clock className="h-3 w-3" aria-hidden="true" />
          {formatRuntime(item.runtimeMinutes)}
        </span>
      )}
      {item.numVotes !== null && (
        <span
          className="inline-flex items-center gap-0.5 text-purple-200/70"
          title={votesTooltip}
        >
          <Users className="h-3 w-3" aria-hidden="true" />
          {formatVotes(item.numVotes)}
        </span>
      )}
      <span className="text-[#FF5CA8]" title={t('preview.mediaType')}>
        {translateMediaType(item.mediaType)}
      </span>
      {item.director && (
        <span className="truncate" title={`${t('preview.director')}: ${item.director}`}>
          {item.director}
        </span>
      )}
    </div>
  );
}
