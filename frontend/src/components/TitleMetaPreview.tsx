import { Clock, Star, Users } from 'lucide-react';
import { useI18n } from '../i18n';
import type { MediaItemResponse } from '../types/api';
import { formatRuntime, formatVotes } from '../utils/formatters';

interface TitleMetaPreviewProps {
  item: MediaItemResponse;
  className?: string;
}

export function TitleMetaPreview({
  item,
  className = 'text-xs font-semibold text-orange-100/70',
}: TitleMetaPreviewProps) {
  const { translateMediaType } = useI18n();
  const isAndRollingScore =
    (item.appRatingCount ?? 0) > 0 &&
    item.appRating !== null &&
    item.appRating !== undefined &&
    item.rating === item.appRating;

  return (
    <div className={`flex min-w-0 flex-wrap items-center gap-2 ${className}`}>
      {item.releaseYear && <span>{item.releaseYear}</span>}
      {item.rating !== null && (
        <span className="inline-flex items-center gap-0.5 font-extrabold text-[#FFE600]">
          <Star className="h-3 w-3 fill-[#FFE600]" aria-hidden="true" />
          {isAndRollingScore ? item.rating.toFixed(2) : item.rating}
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
