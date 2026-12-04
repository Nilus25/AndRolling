import { Clock, Star, Users } from 'lucide-react';
import { useI18n } from '../i18n';
import type { MediaItemResponse } from '../types/api';
import { formatRuntime, formatVotes } from '../utils/formatters';

interface TitleMetaPreviewProps {
  item: MediaItemResponse;
  appRatingOverride?: number | null;
  appRatingCountOverride?: number;
  className?: string;
}

export function TitleMetaPreview({
  item,
  appRatingOverride,
  appRatingCountOverride,
  className = 'text-xs font-semibold text-orange-100/70',
}: TitleMetaPreviewProps) {
  const { t, translateMediaType } = useI18n();
  const appRating = appRatingOverride !== undefined ? appRatingOverride : (item.appRating ?? null);
  const appRatingCount =
    appRatingCountOverride !== undefined ? appRatingCountOverride : (item.appRatingCount ?? 0);

  return (
    <div className={`flex min-w-0 flex-wrap items-center gap-2 ${className}`}>
      {item.releaseYear && <span>{item.releaseYear}</span>}
      {item.rating !== null && (
        <span className="inline-flex items-center gap-0.5 font-extrabold text-[#FFE600]">
          <Star className="h-3 w-3 fill-[#FFE600]" aria-hidden="true" />
          {item.rating}
        </span>
      )}
      {appRatingCount > 0 && appRating !== null && (
        <span
          className="inline-flex items-center gap-0.5 font-bold text-[#C8B2FF]"
          title={t('review.appScore')}
        >
          <Star className="h-3 w-3 fill-[#9B6BFF] text-[#9B6BFF]" aria-hidden="true" />
          {appRating.toFixed(2)} ({appRatingCount})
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
  );
}
