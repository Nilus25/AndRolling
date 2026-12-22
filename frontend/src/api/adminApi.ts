import type {
  AdminCommunityTagsResponse,
  AdminMergeTagsResponse,
  AdminOverviewResponse,
  AdminRoomModerationResponse,
  AdminUserResponse,
  CatalogSyncReportResponse,
  ResolveSuggestionResponse,
  TelemetrySummaryResponse,
  WatchlistResponse,
  WatchlistTagResponse,
  WatchlistUpdatePreviewResponse,
} from '../types/api';
import { request } from './http';
import type { ApiClient } from './types';

type AdminApiKeys =
  | 'getAdminOverview'
  | 'listAdminUsers'
  | 'updateAdminUserRole'
  | 'resetAdminUserPassword'
  | 'deleteAdminUser'
  | 'listOfficialWatchlistsAdmin'
  | 'createOfficialWatchlist'
  | 'previewOfficialWatchlistCsv'
  | 'updateOfficialWatchlistCsv'
  | 'renameOfficialWatchlist'
  | 'setAdminOfficialWatchlistTags'
  | 'listAdminCuratedTags'
  | 'createAdminTag'
  | 'setAdminTagCurated'
  | 'deleteOfficialWatchlist'
  | 'reseedOfficialWatchlists'
  | 'triggerCatalogSync'
  | 'getAdminTelemetrySummary'
  | 'listAdminRoomModeration'
  | 'deleteAdminRoomComment'
  | 'deleteAdminRoomSuggestion'
  | 'moderateAdminOfficialSuggestion'
  | 'listAdminCommunityTags'
  | 'unlinkAdminTitleTag'
  | 'setAdminTagBlocked'
  | 'deleteAdminCommunityTag'
  | 'mergeAdminCommunityTags';

export const adminApi: Pick<ApiClient, AdminApiKeys> = {
  getAdminOverview: (signal) => request<AdminOverviewResponse>('/api/admin/overview', { signal }),

  getAdminTelemetrySummary: (range, route, device, signal) => {
    const params = new URLSearchParams({ range });
    if (route && route !== 'all') params.set('route', route);
    if (device && device !== 'all') params.set('device', device);
    return request<TelemetrySummaryResponse>(`/api/admin/telemetry/summary?${params.toString()}`, { signal });
  },

  listAdminUsers: (signal) => request<AdminUserResponse[]>('/api/admin/users', { signal }),

  updateAdminUserRole: (userId, role) =>
    request<void>(`/api/admin/users/${encodeURIComponent(userId)}/role`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ role }),
    }),

  resetAdminUserPassword: (userId, newPassword) =>
    request<void>(`/api/admin/users/${encodeURIComponent(userId)}/password`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ newPassword }),
    }),

  deleteAdminUser: (userId) =>
    request<void>(`/api/admin/users/${encodeURIComponent(userId)}`, { method: 'DELETE' }),

  listOfficialWatchlistsAdmin: (signal) =>
    request<WatchlistResponse[]>('/api/admin/official-watchlists', { signal }),

  createOfficialWatchlist: (name, file) => {
    const form = new FormData();
    form.append('name', name);
    form.append('file', file);
    return request<WatchlistResponse>('/api/admin/official-watchlists', { method: 'POST', body: form });
  },

  previewOfficialWatchlistCsv: (watchlistId, file) => {
    const form = new FormData();
    form.append('file', file);
    return request<WatchlistUpdatePreviewResponse>(
      `/api/admin/official-watchlists/${encodeURIComponent(watchlistId)}/import/preview`,
      { method: 'POST', body: form },
    );
  },

  updateOfficialWatchlistCsv: (watchlistId, file, options) => {
    const form = new FormData();
    form.append('file', file);
    if (options?.excludeAddedIds.length) {
      form.append('excludeAddedIds', options.excludeAddedIds.join(','));
    }
    if (options?.keepRemovedIds.length) {
      form.append('keepRemovedIds', options.keepRemovedIds.join(','));
    }
    return request<WatchlistResponse>(
      `/api/admin/official-watchlists/${encodeURIComponent(watchlistId)}/import`,
      { method: 'PUT', body: form },
    );
  },

  renameOfficialWatchlist: (watchlistId, name) =>
    request<WatchlistResponse>(`/api/admin/official-watchlists/${encodeURIComponent(watchlistId)}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name }),
    }),

  setAdminOfficialWatchlistTags: (watchlistId, tagSlugs, tagLinks = []) =>
    request<WatchlistResponse>(
      `/api/admin/official-watchlists/${encodeURIComponent(watchlistId)}/tags`,
      {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ tagSlugs, tagLinks }),
      },
    ),

  listAdminCuratedTags: (signal) =>
    request<WatchlistTagResponse[]>('/api/admin/tags/curated', { signal }),

  createAdminTag: (label, curated) =>
    request<WatchlistTagResponse>('/api/admin/tags', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ label, curated }),
    }),

  setAdminTagCurated: (slug, curated) =>
    request<WatchlistTagResponse>(
      `/api/admin/tags/${encodeURIComponent(slug)}/curated`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ curated }),
      },
    ),

  deleteOfficialWatchlist: (watchlistId) =>
    request<void>(`/api/admin/official-watchlists/${encodeURIComponent(watchlistId)}`, {
      method: 'DELETE',
    }),

  reseedOfficialWatchlists: () =>
    request<WatchlistResponse[]>('/api/admin/official-watchlists/reseed', { method: 'POST' }),

  triggerCatalogSync: () =>
    request<CatalogSyncReportResponse>('/api/admin/catalog/sync', { method: 'POST' }),

  listAdminRoomModeration: (options, signal) => {
    const params = new URLSearchParams();
    if (options?.watchlistId) params.set('watchlistId', options.watchlistId);
    if (options?.status) params.set('status', options.status);
    if (options?.limit !== undefined) params.set('limit', String(options.limit));
    if (options?.offset !== undefined) params.set('offset', String(options.offset));
    const qs = params.toString();
    return request<AdminRoomModerationResponse>(
      `/api/admin/rooms/moderation${qs ? `?${qs}` : ''}`,
      { signal },
    );
  },

  deleteAdminRoomComment: (commentId) =>
    request<void>(`/api/admin/rooms/comments/${encodeURIComponent(commentId)}`, {
      method: 'DELETE',
    }),

  deleteAdminRoomSuggestion: (suggestionId) =>
    request<void>(`/api/admin/rooms/suggestions/${encodeURIComponent(suggestionId)}`, {
      method: 'DELETE',
    }),

  moderateAdminOfficialSuggestion: (suggestionId, action) =>
    request<ResolveSuggestionResponse>(
      `/api/admin/rooms/suggestions/${encodeURIComponent(suggestionId)}`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action }),
      },
    ),

  listAdminCommunityTags: (options, signal) => {
    const params = new URLSearchParams();
    if (options?.source && options.source !== 'ALL') params.set('source', options.source);
    if (options?.status && options.status !== 'ALL') params.set('status', options.status);
    if (options?.q?.trim()) params.set('q', options.q.trim());
    if (options?.limit !== undefined) params.set('limit', String(options.limit));
    if (options?.offset !== undefined) params.set('offset', String(options.offset));
    const qs = params.toString();
    return request<AdminCommunityTagsResponse>(
      `/api/admin/community-tags${qs ? `?${qs}` : ''}`,
      { signal },
    );
  },

  unlinkAdminTitleTag: (mediaId, slug) =>
    request<void>(
      `/api/admin/community-tags/titles/${encodeURIComponent(mediaId)}/${encodeURIComponent(slug)}`,
      { method: 'DELETE' },
    ),

  setAdminTagBlocked: (slug, blocked) =>
    request<WatchlistTagResponse>(
      `/api/admin/community-tags/${encodeURIComponent(slug)}/block`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ blocked }),
      },
    ),

  deleteAdminCommunityTag: (slug) =>
    request<void>(`/api/admin/community-tags/${encodeURIComponent(slug)}`, {
      method: 'DELETE',
    }),

  mergeAdminCommunityTags: (sourceSlug, targetSlug) =>
    request<AdminMergeTagsResponse>('/api/admin/community-tags/merge', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sourceSlug, targetSlug }),
    }),
};
