import type { TranslationKey } from '../i18n';
import type { MediaItemResponse } from '../types/api';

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
