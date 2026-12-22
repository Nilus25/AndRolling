import type {
  BatchWatchlistItemsResponse,
  PagedWatchlistItemsResponse,
  PublicTagTreeNodeResponse,
  PublicWatchlistSearchResponse,
  SelectionResponse,
  ToggleWatchlistLikeResponse,
  WatchlistImportPreviewResponse,
  WatchlistLibraryResponse,
  WatchlistOperationApplyResponse,
  WatchlistOperationPreviewResponse,
  WatchlistResponse,
  WatchlistTagResponse,
  WatchlistUpdatePreviewResponse,
} from '../types/api';
import { DEFAULT_PAGE_SIZE } from '../utils/constants';
import { apiUrl } from './config';
import { buildFilterParams, parseError, request, toFilterCriteriaRequest } from './http';
import type { ApiClient, WatchlistPatchPayload } from './types';

type WatchlistApiKeys =
  | 'createEmptyWatchlist'
  | 'createLiveWatchlist'
  | 'updateLiveWatchlist'
  | 'addWatchlistItem'
  | 'removeWatchlistItem'
  | 'listPublicWatchlists'
  | 'previewWatchlistImport'
  | 'importWatchlist'
  | 'previewWatchlistCsv'
  | 'updateWatchlistCsv'
  | 'updateWatchlist'
  | 'changeVisibility'
  | 'subscribeByCode'
  | 'subscribePublic'
  | 'unsubscribe'
  | 'deleteWatchlist'
  | 'getWatchlistLibrary'
  | 'searchPublicWatchlists'
  | 'getPublicTagTree'
  | 'toggleWatchlistLike'
  | 'searchWatchlistTags'
  | 'renameWatchlist'
  | 'restoreWatchlist'
  | 'cloneWatchlist'
  | 'pinWatchlist'
  | 'unpinWatchlist'
  | 'setWatchlistTags'
  | 'previewWatchlistOperation'
  | 'applyWatchlistOperation'
  | 'patchWatchlistItems'
  | 'getWatchlistItems'
  | 'exportWatchlistCsv'
  | 'selectRandom';

function updateWatchlistRequest(watchlistId: string, patch: WatchlistPatchPayload): Promise<WatchlistResponse> {
  return request<WatchlistResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(patch),
  });
}

export const watchlistApi: Pick<ApiClient, WatchlistApiKeys> = {
  createEmptyWatchlist: (name) =>
    request<WatchlistResponse>('/api/watchlists', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name }),
    }),

  createLiveWatchlist: (payload) =>
    request<WatchlistResponse>('/api/watchlists/live', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  updateLiveWatchlist: (watchlistId, payload) =>
    request<WatchlistResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/live`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  addWatchlistItem: (watchlistId, mediaId) =>
    request<{ added: boolean }>(`/api/watchlists/${encodeURIComponent(watchlistId)}/items`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ mediaId }),
    }),

  removeWatchlistItem: (watchlistId, mediaId) =>
    request<void>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/items/${encodeURIComponent(mediaId)}`,
      { method: 'DELETE' },
    ),

  listPublicWatchlists: (signal, officialOnly) =>
    request<WatchlistResponse[]>(
      officialOnly ? '/api/watchlists/public?official=true' : '/api/watchlists/public',
      { signal },
    ),

  previewWatchlistImport: (file, options) => {
    const form = new FormData();
    form.append('file', file);
    if (options?.applyPersonalData !== undefined) {
      form.append('applyPersonalData', String(options.applyPersonalData));
    }
    if (options?.overwriteConflicts !== undefined) {
      form.append('overwriteConflicts', String(options.overwriteConflicts));
    }
    return request<WatchlistImportPreviewResponse>('/api/watchlists/import/preview', {
      method: 'POST',
      body: form,
    });
  },

  importWatchlist: (name, file, options) => {
    const form = new FormData();
    form.append('name', name);
    form.append('file', file);
    if (options?.applyPersonalData !== undefined) {
      form.append('applyPersonalData', String(options.applyPersonalData));
    }
    if (options?.overwriteConflicts !== undefined) {
      form.append('overwriteConflicts', String(options.overwriteConflicts));
    }
    return request<WatchlistResponse>('/api/watchlists/import', { method: 'POST', body: form });
  },

  previewWatchlistCsv: (watchlistId, file) => {
    const form = new FormData();
    form.append('file', file);
    return request<WatchlistUpdatePreviewResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/import/preview`,
      { method: 'POST', body: form },
    );
  },

  updateWatchlistCsv: (watchlistId, file, options) => {
    const form = new FormData();
    form.append('file', file);
    if (options?.excludeAddedIds.length) {
      form.append('excludeAddedIds', options.excludeAddedIds.join(','));
    }
    if (options?.keepRemovedIds.length) {
      form.append('keepRemovedIds', options.keepRemovedIds.join(','));
    }
    if (options?.markSeenIds.length) {
      form.append('markSeenIds', options.markSeenIds.join(','));
    }
    return request<WatchlistResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/import`, {
      method: 'PUT',
      body: form,
    });
  },

  updateWatchlist: updateWatchlistRequest,

  changeVisibility: (watchlistId, visibility) =>
    updateWatchlistRequest(watchlistId, { visibility }),

  subscribeByCode: (shareCode) =>
    request<void>('/api/watchlists/subscribe', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ shareCode }),
    }),

  subscribePublic: (watchlistId) =>
    request<void>(`/api/watchlists/${encodeURIComponent(watchlistId)}/subscribe`, { method: 'POST' }),

  unsubscribe: (watchlistId) =>
    request<void>(`/api/watchlists/${encodeURIComponent(watchlistId)}/subscribe`, { method: 'DELETE' }),

  deleteWatchlist: (watchlistId) =>
    request<void>(`/api/watchlists/${encodeURIComponent(watchlistId)}`, { method: 'DELETE' }),

  getWatchlistLibrary: (signal) =>
    request<WatchlistLibraryResponse>('/api/watchlists/library', { signal }),

  searchPublicWatchlists: (q, tag, limit = 20, offset = 0, signal, options) => {
    const params = new URLSearchParams();
    if (q.trim()) params.set('q', q.trim());
    if (tag && tag.trim()) params.set('tag', tag.trim());
    if (options?.sort) params.set('sort', options.sort);
    params.set('limit', String(limit));
    if (options?.cursor) {
      params.set('cursor', options.cursor);
    } else {
      params.set('offset', String(offset));
    }
    return request<PublicWatchlistSearchResponse>(`/api/watchlists/public/search?${params.toString()}`, {
      signal,
    });
  },

  getPublicTagTree: (signal) =>
    request<PublicTagTreeNodeResponse[]>('/api/watchlists/public/tag-tree', { signal }),

  toggleWatchlistLike: (watchlistId) =>
    request<ToggleWatchlistLikeResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/like`, {
      method: 'POST',
    }),

  searchWatchlistTags: (query, limit = 10, signal) => {
    const params = new URLSearchParams();
    if (query.trim()) params.set('query', query.trim());
    params.set('limit', String(limit));
    return request<WatchlistTagResponse[]>(`/api/tags/watchlist?${params.toString()}`, { signal });
  },

  renameWatchlist: (watchlistId, name) =>
    updateWatchlistRequest(watchlistId, { name }),

  restoreWatchlist: (watchlistId) =>
    request<WatchlistResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/restore`, {
      method: 'POST',
    }),

  cloneWatchlist: (watchlistId) =>
    request<WatchlistResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/clone`, {
      method: 'POST',
    }),

  pinWatchlist: (watchlistId) =>
    request<void>(`/api/watchlists/${encodeURIComponent(watchlistId)}/pin`, { method: 'PUT' }),

  unpinWatchlist: (watchlistId) =>
    request<void>(`/api/watchlists/${encodeURIComponent(watchlistId)}/pin`, { method: 'DELETE' }),

  setWatchlistTags: (watchlistId, tagSlugs, tagLinks = []) =>
    updateWatchlistRequest(watchlistId, { tagSlugs, tagLinks }),

  previewWatchlistOperation: (payload, signal) =>
    request<WatchlistOperationPreviewResponse>('/api/watchlists/operations/preview', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      signal,
    }),

  applyWatchlistOperation: (payload) =>
    request<WatchlistOperationApplyResponse>('/api/watchlists/operations/apply', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  patchWatchlistItems: (watchlistId, payload) =>
    request<BatchWatchlistItemsResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/items`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      },
    ),

  getWatchlistItems: (
    watchlistId,
    filter,
    sortBy,
    sortDir,
    page = 0,
    size = DEFAULT_PAGE_SIZE,
    quickSearch,
    signal,
  ) => {
    const qs = buildFilterParams(filter, sortBy, sortDir, page, size, quickSearch).toString();
    const encodedId = encodeURIComponent(watchlistId);
    return request<PagedWatchlistItemsResponse>(`/api/watchlists/${encodedId}/items${qs ? `?${qs}` : ''}`, {
      signal,
    });
  },

  exportWatchlistCsv: async (
    watchlistId,
    filter,
    sortBy,
    sortDir,
    quickSearch,
    signal,
  ) => {
    const qs = buildFilterParams(filter, sortBy, sortDir, undefined, undefined, quickSearch).toString();
    const encodedId = encodeURIComponent(watchlistId);
    const res = await fetch(apiUrl(`/api/watchlists/${encodedId}/export${qs ? `?${qs}` : ''}`), {
      credentials: 'include',
      signal,
    });
    if (!res.ok) {
      throw await parseError(res);
    }
    const disposition = res.headers.get('Content-Disposition') ?? '';
    const match = disposition.match(/filename\*=UTF-8''([^;]+)|filename="([^"]+)"|filename=([^;\s]+)/i);
    let filename = 'watchlist-export.csv';
    if (match?.[1]) {
      try {
        filename = decodeURIComponent(match[1]).trim() || 'watchlist-export.csv';
      } catch {
        filename = match[1].trim() || 'watchlist-export.csv';
      }
    } else if (match?.[2] || match?.[3]) {
      filename = (match[2] ?? match[3]).trim() || 'watchlist-export.csv';
    }
    const blob = await res.blob();
    return { blob, filename };
  },

  selectRandom: (watchlistId, filter) =>
    request<SelectionResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/select`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(toFilterCriteriaRequest(filter)),
    }),
};
