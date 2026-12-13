import { api } from '../api/client';
import { seedMediaDetailsCache } from '../hooks/useMediaDetails';
import { telemetry } from '../telemetry';
import type {
  CatalogSearchItemResponse,
  MediaDetailsResponse,
  MediaItemResponse,
} from '../types/api';
import { EMPTY_STRING_ARRAY } from './constants';

export function toMediaItemResponseFromSearchHit(
  hit: CatalogSearchItemResponse,
  resolvedMediaId?: string,
): MediaItemResponse {
  return {
    id: resolvedMediaId ?? hit.mediaId ?? '',
    imdbId: null,
    tmdbId: hit.tmdbId,
    title: hit.title,
    originalTitle: hit.originalTitle ?? null,
    director: '',
    releaseYear: hit.releaseYear,
    rating: hit.rating,
    runtimeMinutes: hit.runtimeMinutes ?? null,
    numVotes: null,
    imdbRating: hit.imdbRating,
    tmdbRating: hit.tmdbRating,
    appRating: hit.appRating,
    appRatingCount: hit.appRatingCount ?? undefined,
    userRating: hit.userRating ?? null,
    posterPath: hit.posterPath,
    overview: hit.overview,
    mediaType: hit.mediaType,
    imdbUrl: null,
    genres: hit.genres ?? EMPTY_STRING_ARRAY,
  };
}

export async function resolveCatalogTmdbMedia({
  tmdbId,
  mediaType,
  watchRegion,
  signal,
}: {
  tmdbId: number;
  mediaType: string;
  watchRegion: string;
  signal?: AbortSignal;
}): Promise<MediaDetailsResponse> {
  telemetry.trackEvent('title_action', { action: 'resolve_tmdb', surface: 'catalog_search' });
  const resolved = await api.resolveTmdbMedia(tmdbId, mediaType, watchRegion, signal);
  if (!signal?.aborted) {
    seedMediaDetailsCache(resolved, watchRegion);
  }
  return resolved;
}
