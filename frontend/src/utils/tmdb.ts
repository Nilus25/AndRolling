export type TmdbImageSize = 'w45' | 'w92' | 'w185' | 'w342' | 'w500' | 'w780';

const TMDB_IMAGE_BASE_URL = 'https://image.tmdb.org/t/p';
const SAFE_TMDB_PATH_PATTERN = /^\/[A-Za-z0-9_.-]+\.(jpg|jpeg|png|webp)$/i;
const SAFE_YOUTUBE_KEY_PATTERN = /^[A-Za-z0-9_-]{6,32}$/;

export function buildTmdbImageUrl(
  path: string | null | undefined,
  size: TmdbImageSize = 'w342',
): string | null {
  if (!path) {
    return null;
  }
  const trimmed = path.trim();
  if (!SAFE_TMDB_PATH_PATTERN.test(trimmed)) {
    return null;
  }
  return `${TMDB_IMAGE_BASE_URL}/${size}${trimmed}`;
}

export function buildTmdbPersonUrl(tmdbPersonId: number | null | undefined): string | null {
  if (!tmdbPersonId || !Number.isInteger(tmdbPersonId) || tmdbPersonId <= 0) {
    return null;
  }
  return `https://www.themoviedb.org/person/${tmdbPersonId}`;
}

export function buildYoutubeWatchUrl(key: string | null | undefined): string | null {
  if (!key) {
    return null;
  }
  const trimmed = key.trim();
  if (!SAFE_YOUTUBE_KEY_PATTERN.test(trimmed)) {
    return null;
  }
  return `https://www.youtube.com/watch?v=${encodeURIComponent(trimmed)}`;
}
