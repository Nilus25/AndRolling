import type { FilterCriteriaRequest, FilterState, SortBy, SortDirection } from '../types/api';
import { ApiError } from '../utils/errors';
import { apiUrl } from './config';

interface ProblemPayload {
  detail?: string;
  message?: string;
  code?: string;
  traceId?: string;
}

export async function parseError(res: Response): Promise<ApiError> {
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
    // Ignore non-JSON error payloads and fall back to HTTP status.
  }
  return new ApiError(message, res.status, code, traceId);
}

export async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(apiUrl(path), {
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

export function buildFilterParams(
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
  if (filter.includeLists && filter.includeLists.length > 0) {
    for (const ref of filter.includeLists) {
      if (ref.trim()) params.append('includeLists', ref.trim());
    }
  }
  if (filter.excludeLists && filter.excludeLists.length > 0) {
    for (const ref of filter.excludeLists) {
      if (ref.trim()) params.append('excludeLists', ref.trim());
    }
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

export function toFilterCriteriaRequest(filter: FilterState, quickSearch?: string): FilterCriteriaRequest {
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
    includeLists: filter.includeLists ?? [],
    excludeLists: filter.excludeLists ?? [],
  };
}

export const toFilterSliceRequest = toFilterCriteriaRequest;
