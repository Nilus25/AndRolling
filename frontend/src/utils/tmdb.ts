export type TmdbImageSize = 'w342' | 'w500' | 'w780';

const TMDB_IMAGE_BASE_URL = 'https://image.tmdb.org/t/p';
const SAFE_TMDB_PATH_PATTERN = /^\/[A-Za-z0-9_.-]+\.(jpg|jpeg|png|webp)$/i;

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
