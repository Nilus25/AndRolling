import type {
  AttachTitleTagResponse,
  CatalogBrowseResponse,
  CatalogSearchResponse,
  CommunityTagOptionResponse,
  MediaDetailsResponse,
  VoteTitleTagResponse,
} from '../types/api';
import { buildFilterParams, request } from './http';
import type { ApiClient } from './types';

type MediaApiKeys =
  | 'getMediaDetails'
  | 'browseCatalog'
  | 'searchCatalog'
  | 'resolveTmdbMedia'
  | 'syncMediaWatchlists'
  | 'searchCommunityTags'
  | 'attachTitleTag'
  | 'voteTitleTag';

export const mediaApi: Pick<ApiClient, MediaApiKeys> = {
  getMediaDetails: (mediaId, region, signal) => {
    const query = region ? `?region=${encodeURIComponent(region)}` : '';
    return request<MediaDetailsResponse>(`/api/media/${encodeURIComponent(mediaId)}/details${query}`, { signal });
  },

  browseCatalog: (options, signal) => {
    const params = options?.filter ? buildFilterParams(options.filter) : new URLSearchParams();
    if (options?.filter) {
      params.set('applyFilters', 'true');
    }
    if (options?.type) {
      params.set('type', options.type);
    }
    if (options?.offset !== undefined) {
      params.set('offset', String(options.offset));
    }
    if (options?.limit !== undefined) {
      params.set('limit', String(options.limit));
    }
    const qs = params.toString();
    return request<CatalogBrowseResponse>(`/api/media/catalog${qs ? `?${qs}` : ''}`, { signal });
  },

  searchCatalog: (query, limit, signal, options) => {
    const params = options?.filter ? buildFilterParams(options.filter) : new URLSearchParams();
    params.set('q', query);
    if (options?.filter) {
      params.set('applyFilters', 'true');
    }
    if (limit !== undefined) {
      params.set('limit', String(limit));
    }
    if (options?.type && options.type !== 'all') {
      params.set('type', options.type);
    }
    if (options?.includeTmdb) {
      params.set('includeTmdb', 'true');
    }
    if (options?.offset !== undefined) {
      params.set('offset', String(options.offset));
    }
    return request<CatalogSearchResponse>(`/api/media/search?${params.toString()}`, { signal });
  },

  resolveTmdbMedia: (tmdbId, mediaType, region, signal) =>
    request<MediaDetailsResponse>('/api/media/resolve-tmdb', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ tmdbId, mediaType, region }),
      signal,
    }),

  syncMediaWatchlists: (mediaId, watchlistIds) =>
    request<{ watchlistIds: string[] }>(`/api/media/${encodeURIComponent(mediaId)}/watchlists`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ watchlistIds }),
    }),

  searchCommunityTags: (query, limit = 10, signal) => {
    const params = new URLSearchParams();
    if (query.trim()) params.set('q', query.trim());
    params.set('limit', String(limit));
    return request<CommunityTagOptionResponse[]>(`/api/tags/community?${params.toString()}`, { signal });
  },

  attachTitleTag: (mediaId, payload) =>
    request<AttachTitleTagResponse>(`/api/media/${encodeURIComponent(mediaId)}/tags`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  voteTitleTag: (mediaId, slug, vote) =>
    request<VoteTitleTagResponse>(
      `/api/media/${encodeURIComponent(mediaId)}/tags/${encodeURIComponent(slug)}/vote`,
      {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ vote }),
      },
    ),
};
