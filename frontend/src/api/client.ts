import type {
  AccountImportReportResponse,
  AdminOverviewResponse,
  AdminUserResponse,
  BatchWatchlistItemsResponse,
  CatalogBrowseResponse,
  CatalogSearchResponse,
  CatalogTypeFilter,
  CatalogSyncReportResponse,
  FilterMetadata,
  FilterSliceRequest,
  FilterState,
  ImdbRatingsImportReportResponse,
  LetterboxdImportJobStatusResponse,
  LetterboxdImportOptionsPayload,
  LetterboxdImportPreviewResponse,
  MediaDetailsResponse,
  MediaReviewsResponse,
  PagedWatchlistItemsResponse,
  PublicWatchlistSearchResponse,
  QueryFlavor,
  ReviewResponse,
  SelectionResponse,
  SetWatchlistTagsResponse,
  SortBy,
  SortDirection,
  TelemetryRange,
  TelemetrySummaryResponse,
  UpsertReviewRequest,
  UserDetailsResponse,
  UserResponse,
  UserRole,
  UserSubscription,
  WatchlistImportPreviewResponse,
  WatchlistLibraryResponse,
  WatchlistOperationApplyResponse,
  WatchlistOperationPreviewResponse,
  WatchlistOperationRequest,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
  WatchlistUpdateApplyOptions,
  WatchlistUpdatePreviewResponse,
  WatchlistVisibility,
  WatchProviderOption,
} from '../types/api';
import { DEFAULT_PAGE_SIZE } from '../utils/constants';
import { ApiError } from '../utils/errors';

const BASE = import.meta.env.VITE_API_BASE_URL ?? '';

interface ProblemPayload {
  detail?: string;
  message?: string;
  code?: string;
  traceId?: string;
}

async function parseError(res: Response): Promise<ApiError> {
  let message = `HTTP ${res.status}`;
  let code: string | undefined;
  let traceId: string | undefined;
  try {
    const body = (await res.json()) as ProblemPayload;
    const detail = body?.detail ?? body?.message;
    code = body?.code;
    traceId = body?.traceId;
    if (detail) {
      message = res.status >= 500 && traceId ? `${detail} (Ref: ${traceId})` : detail;
    }
  } catch {
    
  }
  return new ApiError(message, res.status, code, traceId);
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${BASE}${path}`, {
    ...init,
    credentials: 'include',
  });
  if (!res.ok) {
    throw await parseError(res);
  }
  if (res.status === 204) {
    return undefined as unknown as T;
  }
  return res.json() as Promise<T>;
}

function buildFilterParams(
  filter: FilterState,
  sortBy?: SortBy,
  sortDir?: SortDirection,
  page?: number,
  size?: number,
  quickSearch?: string,
): URLSearchParams {
  const params = new URLSearchParams();
  if (filter.minRating) params.set('minRating', filter.minRating);
  if (filter.maxRating) params.set('maxRating', filter.maxRating);
  if (filter.minYear) params.set('minYear', filter.minYear);
  if (filter.maxYear) params.set('maxYear', filter.maxYear);
  if (filter.minRuntime) params.set('minRuntime', filter.minRuntime);
  if (filter.maxRuntime) params.set('maxRuntime', filter.maxRuntime);
  if (filter.minVotes) params.set('minVotes', filter.minVotes);
  if (filter.maxVotes) params.set('maxVotes', filter.maxVotes);
  if (filter.genres.length > 0) params.set('genres', filter.genres.join(','));
  if (filter.mediaTypes.length > 0) params.set('mediaTypes', filter.mediaTypes.join(','));
  if (filter.keywords.trim()) params.set('keywords', filter.keywords.trim());
  if (filter.excludeSeen) params.set('excludeSeen', 'true');
  if (filter.startedOnly) params.set('startedOnly', 'true');
  if (filter.query.trim()) params.set('query', filter.query.trim());
  if (filter.originCountries && filter.originCountries.length > 0) {
    params.set('originCountries', filter.originCountries.join(','));
  }
  if (filter.certifications && filter.certifications.length > 0) {
    params.set('certifications', filter.certifications.join(','));
  }
  if (filter.originalLanguages && filter.originalLanguages.length > 0) {
    params.set('originalLanguages', filter.originalLanguages.join(','));
  }
  if (filter.minSeasons) params.set('minSeasons', filter.minSeasons);
  if (filter.maxSeasons) params.set('maxSeasons', filter.maxSeasons);
  if (filter.seriesStatuses && filter.seriesStatuses.length > 0) {
    params.set('seriesStatuses', filter.seriesStatuses.join(','));
  }
  if (filter.excludeSequels) params.set('excludeSequels', 'true');
  if (filter.onlyOnMySubscriptions) params.set('onlyOnMySubscriptions', 'true');
  if (filter.watchRegion) params.set('watchRegion', filter.watchRegion);
  if (filter.subscriptions && filter.subscriptions.length > 0) {
    params.set(
      'subscriptions',
      filter.subscriptions.map((s) => `${s.providerId}:${s.regionCode}`).join(','),
    );
  }
  if (quickSearch && quickSearch.trim()) params.set('quickSearch', quickSearch.trim());
  if (sortBy && sortBy !== 'DEFAULT') {
    params.set('sortBy', sortBy);
    if (sortDir) params.set('sortDir', sortDir);
  }
  if (page !== undefined) params.set('page', String(page));
  if (size !== undefined) params.set('size', String(size));
  return params;
}

export interface ApiClient {
  getFilterMetadata(signal?: AbortSignal): Promise<FilterMetadata>;
  getWatchProviders(region?: string, signal?: AbortSignal): Promise<WatchProviderOption[]>;
  register(username: string, password: string): Promise<UserDetailsResponse>;
  login(username: string, password: string): Promise<UserDetailsResponse>;
  logout(): Promise<void>;
  me(signal?: AbortSignal): Promise<UserDetailsResponse>;
  updatePreferences(queryFlavor?: QueryFlavor, watchRegion?: string | null): Promise<UserResponse>;
  updateSubscriptions(subscriptions: UserSubscription[]): Promise<UserResponse>;
  changePassword(currentPassword: string, newPassword: string): Promise<void>;
  fetchUserExport(signal?: AbortSignal): Promise<{ blob: Blob; filename: string }>;
  previewAccountImport(file: File, overwriteConflicts?: boolean): Promise<AccountImportReportResponse>;
  importAccountBackup(file: File, overwriteConflicts?: boolean): Promise<AccountImportReportResponse>;
  previewImdbRatingsImport(file: File, overwriteConflicts?: boolean): Promise<ImdbRatingsImportReportResponse>;
  importImdbRatings(file: File, overwriteConflicts?: boolean): Promise<ImdbRatingsImportReportResponse>;
  previewLetterboxdImport?(
    file: File,
    options?: Partial<LetterboxdImportOptionsPayload>,
  ): Promise<LetterboxdImportPreviewResponse>;
  startLetterboxdImport?(
    file: File,
    options: LetterboxdImportOptionsPayload,
  ): Promise<LetterboxdImportJobStatusResponse>;
  getActiveLetterboxdImportJob?(signal?: AbortSignal): Promise<LetterboxdImportJobStatusResponse | null>;
  getLetterboxdImportJob?(jobId: string, signal?: AbortSignal): Promise<LetterboxdImportJobStatusResponse>;
  markSeen(mediaId: string): Promise<UserResponse>;
  unmarkSeen(mediaId: string): Promise<UserResponse>;
  startProgress(mediaId: string): Promise<void>;
  clearProgress(mediaId: string): Promise<void>;
  getMediaDetails(mediaId: string, region?: string, signal?: AbortSignal): Promise<MediaDetailsResponse>;
  browseCatalog(
    options?: { type?: CatalogTypeFilter; offset?: number; limit?: number; filter?: FilterState },
    signal?: AbortSignal,
  ): Promise<CatalogBrowseResponse>;
  searchCatalog(
    query: string,
    limit?: number,
    signal?: AbortSignal,
    options?: { type?: CatalogTypeFilter; includeTmdb?: boolean; offset?: number; filter?: FilterState },
  ): Promise<CatalogSearchResponse>;
  resolveTmdbMedia(
    tmdbId: number,
    mediaType: string,
    region?: string,
    signal?: AbortSignal,
  ): Promise<MediaDetailsResponse>;
  syncMediaWatchlists(mediaId: string, watchlistIds: string[]): Promise<{ watchlistIds: string[] }>;
  createEmptyWatchlist(name: string): Promise<WatchlistResponse>;
  addWatchlistItem(watchlistId: string, mediaId: string): Promise<{ added: boolean }>;
  removeWatchlistItem(watchlistId: string, mediaId: string): Promise<void>;
  getMediaReviews(mediaId: string, signal?: AbortSignal): Promise<MediaReviewsResponse>;
  createReview(mediaId: string, payload: UpsertReviewRequest): Promise<ReviewResponse>;
  updateReview(reviewId: string, payload: UpsertReviewRequest): Promise<ReviewResponse>;
  deleteReview(reviewId: string): Promise<void>;
  deleteUserRating(mediaId: string): Promise<void>;
  listWatchlists(signal?: AbortSignal): Promise<WatchlistResponse[]>;
  listPublicWatchlists(signal?: AbortSignal, officialOnly?: boolean): Promise<WatchlistResponse[]>;
  previewWatchlistImport(
    file: File,
    options?: { applyPersonalData?: boolean; overwriteConflicts?: boolean },
  ): Promise<WatchlistImportPreviewResponse>;
  importWatchlist(
    name: string,
    file: File,
    options?: { applyPersonalData?: boolean; overwriteConflicts?: boolean },
  ): Promise<WatchlistResponse>;
  previewWatchlistCsv(watchlistId: string, file: File): Promise<WatchlistUpdatePreviewResponse>;
  updateWatchlistCsv(
    watchlistId: string,
    file: File,
    options?: WatchlistUpdateApplyOptions,
  ): Promise<WatchlistResponse>;
  changeVisibility(watchlistId: string, visibility: WatchlistVisibility): Promise<WatchlistResponse>;
  subscribeByCode(shareCode: string): Promise<void>;
  subscribePublic(watchlistId: string): Promise<void>;
  unsubscribe(watchlistId: string): Promise<void>;
  deleteWatchlist(watchlistId: string): Promise<void>;
  getWatchlistLibrary(signal?: AbortSignal): Promise<WatchlistLibraryResponse>;
  searchPublicWatchlists(
    q: string,
    tag?: string,
    limit?: number,
    offset?: number,
    signal?: AbortSignal,
  ): Promise<PublicWatchlistSearchResponse>;
  searchWatchlistTags(query: string, limit?: number, signal?: AbortSignal): Promise<WatchlistTagResponse[]>;
  renameWatchlist(watchlistId: string, name: string): Promise<WatchlistResponse>;
  restoreWatchlist(watchlistId: string): Promise<WatchlistResponse>;
  cloneWatchlist(watchlistId: string): Promise<WatchlistResponse>;
  pinWatchlist(watchlistId: string): Promise<void>;
  unpinWatchlist(watchlistId: string): Promise<void>;
  setWatchlistTags(
    watchlistId: string,
    tagSlugs: string[],
    tagLinks?: WatchlistTagLinkResponse[],
  ): Promise<SetWatchlistTagsResponse>;
  previewWatchlistOperation(
    payload: WatchlistOperationRequest,
    signal?: AbortSignal,
  ): Promise<WatchlistOperationPreviewResponse>;
  applyWatchlistOperation(
    payload: WatchlistOperationRequest,
  ): Promise<WatchlistOperationApplyResponse>;
  batchAddWatchlistItems(
    watchlistId: string,
    mediaIds: string[],
  ): Promise<BatchWatchlistItemsResponse>;
  batchRemoveWatchlistItems(
    watchlistId: string,
    mediaIds: string[],
  ): Promise<BatchWatchlistItemsResponse>;
  getWatchlistItems(
    watchlistId: string,
    filter: FilterState,
    sortBy?: SortBy,
    sortDir?: SortDirection,
    page?: number,
    size?: number,
    quickSearch?: string,
    signal?: AbortSignal,
  ): Promise<PagedWatchlistItemsResponse>;
  exportWatchlistCsv(
    watchlistId: string,
    filter: FilterState,
    sortBy?: SortBy,
    sortDir?: SortDirection,
    quickSearch?: string,
    signal?: AbortSignal,
  ): Promise<{ blob: Blob; filename: string }>;
  selectRandom(watchlistId: string, filter: FilterState): Promise<SelectionResponse>;
  getAdminOverview(signal?: AbortSignal): Promise<AdminOverviewResponse>;
  listAdminUsers(signal?: AbortSignal): Promise<AdminUserResponse[]>;
  updateAdminUserRole(userId: string, role: UserRole): Promise<void>;
  resetAdminUserPassword(userId: string, newPassword: string): Promise<void>;
  deleteAdminUser(userId: string): Promise<void>;
  listOfficialWatchlistsAdmin(signal?: AbortSignal): Promise<WatchlistResponse[]>;
  createOfficialWatchlist(name: string, file: File): Promise<WatchlistResponse>;
  previewOfficialWatchlistCsv(watchlistId: string, file: File): Promise<WatchlistUpdatePreviewResponse>;
  updateOfficialWatchlistCsv(
    watchlistId: string,
    file: File,
    options?: Pick<WatchlistUpdateApplyOptions, 'excludeAddedIds' | 'keepRemovedIds'>,
  ): Promise<WatchlistResponse>;
  renameOfficialWatchlist(watchlistId: string, name: string): Promise<WatchlistResponse>;
  setAdminOfficialWatchlistTags(
    watchlistId: string,
    tagSlugs: string[],
    tagLinks?: WatchlistTagLinkResponse[],
  ): Promise<WatchlistResponse>;
  listAdminCuratedTags(signal?: AbortSignal): Promise<WatchlistTagResponse[]>;
  createAdminTag(label: string, curated: boolean): Promise<WatchlistTagResponse>;
  addAdminCuratedTag(label: string): Promise<WatchlistTagResponse>;
  setAdminTagCurated(slug: string, curated: boolean): Promise<WatchlistTagResponse>;
  deleteOfficialWatchlist(watchlistId: string): Promise<void>;
  reseedOfficialWatchlists(): Promise<WatchlistResponse[]>;
  triggerCatalogSync(): Promise<CatalogSyncReportResponse>;
  getAdminTelemetrySummary(
    range: TelemetryRange,
    route?: string,
    device?: string,
    signal?: AbortSignal,
  ): Promise<TelemetrySummaryResponse>;
}

export function toFilterSliceRequest(filter: FilterState, quickSearch?: string): FilterSliceRequest {
  return {
    minRating: filter.minRating ? Number(filter.minRating) : null,
    maxRating: filter.maxRating ? Number(filter.maxRating) : null,
    minYear: filter.minYear ? Number(filter.minYear) : null,
    maxYear: filter.maxYear ? Number(filter.maxYear) : null,
    minRuntime: filter.minRuntime ? Number(filter.minRuntime) : null,
    maxRuntime: filter.maxRuntime ? Number(filter.maxRuntime) : null,
    minVotes: filter.minVotes ? Number(filter.minVotes) : null,
    maxVotes: filter.maxVotes ? Number(filter.maxVotes) : null,
    genres: filter.genres,
    mediaTypes: filter.mediaTypes,
    keywords: filter.keywords
      .split(',')
      .map((k) => k.trim())
      .filter(Boolean),
    excludeSeen: filter.excludeSeen,
    startedOnly: filter.startedOnly,
    query: filter.query.trim() || null,
    quickSearch: quickSearch?.trim() || null,
    originCountries: filter.originCountries ?? [],
    certifications: filter.certifications ?? [],
    originalLanguages: filter.originalLanguages ?? [],
    minSeasons: filter.minSeasons ? Number(filter.minSeasons) : null,
    maxSeasons: filter.maxSeasons ? Number(filter.maxSeasons) : null,
    seriesStatuses: filter.seriesStatuses ?? [],
    excludeSequels: Boolean(filter.excludeSequels),
    onlyOnMySubscriptions: Boolean(filter.onlyOnMySubscriptions),
    watchRegion: filter.watchRegion || null,
    subscriptions: (filter.subscriptions ?? []).map((s) => ({
      providerId: s.providerId,
      regionCode: s.regionCode,
    })),
  };
}

export const api: ApiClient = {
  getFilterMetadata: (signal) => request<FilterMetadata>('/api/metadata/filters', { signal }),

  getWatchProviders: (region, signal) => {
    const query = region ? `?region=${encodeURIComponent(region)}` : '';
    return request<WatchProviderOption[]>(`/api/metadata/watch-providers${query}`, { signal });
  },

  register: (username, password) =>
    request<UserDetailsResponse>('/api/auth/register', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    }),

  login: (username, password) =>
    request<UserDetailsResponse>('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    }),

  logout: () => request<void>('/api/auth/logout', { method: 'POST' }),

  me: (signal) => request<UserDetailsResponse>('/api/auth/me', { signal }),

  updatePreferences: (queryFlavor, watchRegion) =>
    request<UserResponse>('/api/users/me/preferences', {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        ...(queryFlavor !== undefined ? { queryFlavor } : {}),
        ...(watchRegion !== undefined ? { watchRegion: watchRegion ?? '' } : {}),
      }),
    }),

  updateSubscriptions: (subscriptions) =>
    request<UserResponse>('/api/users/me/subscriptions', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        subscriptions: subscriptions.map((s) => ({
          providerId: s.providerId,
          regionCode: s.regionCode,
        })),
      }),
    }),

  changePassword: (currentPassword, newPassword) =>
    request<void>('/api/auth/password', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ currentPassword, newPassword }),
    }),

  fetchUserExport: async (signal) => {
    const res = await fetch(`${BASE}/api/users/me/export`, {
      credentials: 'include',
      signal,
    });
    if (!res.ok) {
      throw await parseError(res);
    }
    const disposition = res.headers.get('Content-Disposition') ?? '';
    const match = disposition.match(/filename="([^"]+)"/);
    const filename = match ? match[1] : 'androlling-backup.json';
    const blob = await res.blob();
    return { blob, filename };
  },

  previewAccountImport: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<AccountImportReportResponse>('/api/users/me/import/preview', {
      method: 'POST',
      body: form,
    });
  },

  importAccountBackup: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<AccountImportReportResponse>('/api/users/me/import', {
      method: 'POST',
      body: form,
    });
  },

  previewImdbRatingsImport: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<ImdbRatingsImportReportResponse>('/api/users/me/import/imdb-ratings/preview', {
      method: 'POST',
      body: form,
    });
  },

  importImdbRatings: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<ImdbRatingsImportReportResponse>('/api/users/me/import/imdb-ratings', {
      method: 'POST',
      body: form,
    });
  },

  previewLetterboxdImport: (file, options) => {
    const form = new FormData();
    form.append('file', file);
    if (options) {
      form.append('options', JSON.stringify(options));
    }
    return request<LetterboxdImportPreviewResponse>('/api/users/me/import/letterboxd/preview', {
      method: 'POST',
      body: form,
    });
  },

  startLetterboxdImport: (file, options) => {
    const form = new FormData();
    form.append('file', file);
    form.append('options', JSON.stringify(options));
    return request<LetterboxdImportJobStatusResponse>('/api/users/me/import/letterboxd', {
      method: 'POST',
      body: form,
    });
  },

  getActiveLetterboxdImportJob: async (signal) => {
    const res = await fetch(`${BASE}/api/users/me/import/letterboxd/jobs/active`, {
      credentials: 'include',
      signal,
    });
    if (!res.ok) {
      throw await parseError(res);
    }
    if (res.status === 204) {
      return null;
    }
    return res.json() as Promise<LetterboxdImportJobStatusResponse>;
  },

  getLetterboxdImportJob: (jobId, signal) =>
    request<LetterboxdImportJobStatusResponse>(
      `/api/users/me/import/letterboxd/jobs/${encodeURIComponent(jobId)}`,
      { signal },
    ),

  markSeen: (mediaId) =>
    request<UserResponse>(`/api/users/me/seen/${encodeURIComponent(mediaId)}`, { method: 'POST' }),

  unmarkSeen: (mediaId) =>
    request<UserResponse>(`/api/users/me/seen/${encodeURIComponent(mediaId)}`, { method: 'DELETE' }),

  startProgress: (mediaId) =>
    request<void>(`/api/users/me/progress/${encodeURIComponent(mediaId)}`, { method: 'PUT' }),

  clearProgress: (mediaId) =>
    request<void>(`/api/users/me/progress/${encodeURIComponent(mediaId)}`, { method: 'DELETE' }),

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

  createEmptyWatchlist: (name) =>
    request<WatchlistResponse>('/api/watchlists/empty', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name }),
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

  getMediaReviews: (mediaId, signal) =>
    request<MediaReviewsResponse>(`/api/users/me/media/${encodeURIComponent(mediaId)}/reviews`, { signal }),

  createReview: (mediaId, payload) =>
    request<ReviewResponse>(`/api/users/me/media/${encodeURIComponent(mediaId)}/reviews`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  updateReview: (reviewId, payload) =>
    request<ReviewResponse>(`/api/users/me/reviews/${encodeURIComponent(reviewId)}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  deleteReview: (reviewId) =>
    request<void>(`/api/users/me/reviews/${encodeURIComponent(reviewId)}`, { method: 'DELETE' }),

  deleteUserRating: (mediaId) =>
    request<void>(`/api/users/me/ratings/${encodeURIComponent(mediaId)}`, { method: 'DELETE' }),

  listWatchlists: (signal) => request<WatchlistResponse[]>('/api/watchlists', { signal }),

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
    return request<WatchlistResponse>('/api/watchlists', { method: 'POST', body: form });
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

  changeVisibility: (watchlistId, visibility) =>
    request<WatchlistResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/visibility`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ visibility }),
    }),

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

  searchPublicWatchlists: (q, tag, limit = 20, offset = 0, signal) => {
    const params = new URLSearchParams();
    if (q.trim()) params.set('q', q.trim());
    if (tag && tag.trim()) params.set('tag', tag.trim());
    params.set('limit', String(limit));
    params.set('offset', String(offset));
    return request<PublicWatchlistSearchResponse>(`/api/watchlists/public/search?${params.toString()}`, {
      signal,
    });
  },

  searchWatchlistTags: (query, limit = 10, signal) => {
    const params = new URLSearchParams();
    if (query.trim()) params.set('query', query.trim());
    params.set('limit', String(limit));
    return request<WatchlistTagResponse[]>(`/api/tags/watchlist?${params.toString()}`, { signal });
  },

  renameWatchlist: (watchlistId, name) =>
    request<WatchlistResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name }),
    }),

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
    request<SetWatchlistTagsResponse>(`/api/watchlists/${encodeURIComponent(watchlistId)}/tags`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ tagSlugs, tagLinks }),
    }),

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

  batchAddWatchlistItems: (watchlistId, mediaIds) =>
    request<BatchWatchlistItemsResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/items/batch-add`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ mediaIds }),
      },
    ),

  batchRemoveWatchlistItems: (watchlistId, mediaIds) =>
    request<BatchWatchlistItemsResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/items/batch-remove`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ mediaIds }),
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
    const res = await fetch(`${BASE}/api/watchlists/${encodedId}/export${qs ? `?${qs}` : ''}`, {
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
      body: JSON.stringify(toFilterSliceRequest(filter)),
    }),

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

  addAdminCuratedTag: (label) =>
    request<WatchlistTagResponse>('/api/admin/tags/curated', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ label }),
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
};
