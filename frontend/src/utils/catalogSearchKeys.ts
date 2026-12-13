import type { CatalogSearchItemResponse } from '../types/api';

export function getSearchItemKey(item: CatalogSearchItemResponse): string {
  if (item.mediaId) return `local:${item.mediaId}`;
  return `tmdb:${item.mediaType}:${item.tmdbId ?? item.title}`;
}
