import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { MediaDetailsResponse, TitleTagResponse } from '../types/api';
import { buildTmdbImageUrl } from '../utils/tmdb';

export const MAX_DETAILS_CACHE_ENTRIES = 60;
export const DETAILS_CACHE_TTL_MS = 10 * 60 * 1000;

interface CacheEntry {
  data: MediaDetailsResponse;
  cachedAt: number;
}

interface InflightEntry {
  promise: Promise<MediaDetailsResponse | null>;
  controller: AbortController;
  waiters: number;
}

const detailsCache = new Map<string, CacheEntry>();
const inflightRequests = new Map<string, InflightEntry>();
const cacheListeners = new Set<(mediaId: string, updated: MediaDetailsResponse) => void>();

function cacheKey(mediaId: string, region?: string): string {
  return `${mediaId}:${region ?? ''}`;
}

function getValidCacheEntry(key: string): MediaDetailsResponse | null {
  const entry = detailsCache.get(key);
  if (!entry) {
    return null;
  }
  if (Date.now() - entry.cachedAt > DETAILS_CACHE_TTL_MS) {
    detailsCache.delete(key);
    return null;
  }
  detailsCache.delete(key);
  detailsCache.set(key, entry);
  return entry.data;
}

function setCacheEntry(key: string, data: MediaDetailsResponse): void {
  if (detailsCache.has(key)) {
    detailsCache.delete(key);
  }
  detailsCache.set(key, { data, cachedAt: Date.now() });
  while (detailsCache.size > MAX_DETAILS_CACHE_ENTRIES) {
    const oldestKey = detailsCache.keys().next().value;
    if (oldestKey === undefined) break;
    detailsCache.delete(oldestKey);
  }
}

export function seedMediaDetailsCache(data: MediaDetailsResponse, region?: string): void {
  setCacheEntry(cacheKey(data.item.id, region), data);
}

function patchCachedUserState(
  mediaId: string,
  updater: (
    prev: NonNullable<MediaDetailsResponse['userState']>,
  ) => NonNullable<MediaDetailsResponse['userState']>,
): void {
  const now = Date.now();
  for (const [k, existing] of detailsCache.entries()) {
    if (!k.startsWith(`${mediaId}:`) || !existing.data.userState) {
      continue;
    }
    if (now - existing.cachedAt > DETAILS_CACHE_TTL_MS) {
      detailsCache.delete(k);
      continue;
    }
    const updated: MediaDetailsResponse = {
      ...existing.data,
      userState: updater(existing.data.userState),
    };
    detailsCache.set(k, { data: updated, cachedAt: existing.cachedAt });
    for (const listener of cacheListeners) {
      listener(mediaId, updated);
    }
  }
}

export function updateCachedContainingWatchlists(
  mediaId: string,
  updater: (prev: string[]) => string[],
): void {
  patchCachedUserState(mediaId, (prev) => ({
    ...prev,
    containingWatchlistIds: updater(prev.containingWatchlistIds ?? []),
  }));
}

export function updateCachedUserState(
  mediaId: string,
  patch: { seen?: boolean; inProgress?: boolean },
): void {
  patchCachedUserState(mediaId, (prev) => ({
    ...prev,
    ...patch,
  }));
}

export function updateCachedMediaTags(mediaId: string, nextTags: TitleTagResponse[]): void {
  const now = Date.now();
  for (const [k, existing] of detailsCache.entries()) {
    if (!k.startsWith(`${mediaId}:`)) {
      continue;
    }
    if (now - existing.cachedAt > DETAILS_CACHE_TTL_MS) {
      detailsCache.delete(k);
      continue;
    }
    const updated: MediaDetailsResponse = {
      ...existing.data,
      tags: nextTags,
    };
    detailsCache.set(k, { data: updated, cachedAt: existing.cachedAt });
    for (const listener of cacheListeners) {
      listener(mediaId, updated);
    }
  }
}

export function getCachedMediaDetails(
  mediaId: string,
  region?: string,
): MediaDetailsResponse | null {
  return getValidCacheEntry(cacheKey(mediaId, region));
}

export function getMediaDetailsCacheSize(): number {
  return detailsCache.size;
}

export function clearMediaDetailsCache(): void {
  detailsCache.clear();
  for (const entry of inflightRequests.values()) {
    entry.controller.abort();
  }
  inflightRequests.clear();
}

function preloadPrimaryMediaImages(data: MediaDetailsResponse): void {
  if (typeof Image === 'undefined') {
    return;
  }
  const urls = [
    buildTmdbImageUrl(data.item.posterPath, 'w342'),
    buildTmdbImageUrl(data.item.backdropPath, 'w780'),
  ];
  for (const url of urls) {
    if (url) {
      const img = new Image();
      img.src = url;
    }
  }
}

export async function prefetchMediaDetails(
  mediaId: string,
  region?: string,
  signal?: AbortSignal,
): Promise<MediaDetailsResponse | null> {
  if (signal?.aborted) {
    return null;
  }
  const key = cacheKey(mediaId, region);
  const cached = getValidCacheEntry(key);
  if (cached) {
    return cached;
  }

  let entry = inflightRequests.get(key);
  if (!entry) {
    const controller = new AbortController();
    const promise = api
      .getMediaDetails(mediaId, region, controller.signal)
      .then((data) => {
        if (!controller.signal.aborted) {
          setCacheEntry(key, data);
          preloadPrimaryMediaImages(data);
        }
        return data;
      })
      .catch(() => null)
      .finally(() => {
        if (inflightRequests.get(key)?.controller === controller) {
          inflightRequests.delete(key);
        }
      });
    entry = { promise, controller, waiters: 0 };
    inflightRequests.set(key, entry);
  }

  entry.waiters += 1;
  const onAbort = () => {
    if (!entry) return;
    entry.waiters = Math.max(0, entry.waiters - 1);
    if (entry.waiters === 0) {
      entry.controller.abort();
      if (inflightRequests.get(key) === entry) {
        inflightRequests.delete(key);
      }
    }
  };

  signal?.addEventListener('abort', onAbort, { once: true });
  try {
    return await entry.promise;
  } finally {
    signal?.removeEventListener('abort', onAbort);
    if (!signal?.aborted && entry.waiters > 0) {
      entry.waiters -= 1;
    }
  }
}

export function useMediaDetails(mediaId: string | null, region?: string) {
  const key = mediaId ? cacheKey(mediaId, region) : '';
  const cached = mediaId ? getValidCacheEntry(key) : null;
  const [state, setState] = useState<{
    key: string;
    data: MediaDetailsResponse | null;
    error: boolean;
  }>(() => ({
    key,
    data: cached,
    error: false,
  }));

  useEffect(() => {
    if (!mediaId) {
      return;
    }
    const existing = getValidCacheEntry(key);
    if (existing) {
      return;
    }

    const controller = new AbortController();
    let cancelled = false;

    const inflight = inflightRequests.get(key);
    if (inflight) {
      inflight.waiters += 1;
    }
    const requestPromise = inflight
      ? inflight.promise.then((data) => {
          if (!data) {
            throw new Error('Failed to load media details');
          }
          return data;
        })
      : api.getMediaDetails(mediaId, region, controller.signal);

    requestPromise
      .then((data) => {
        if (cancelled) {
          return;
        }
        setCacheEntry(key, data);
        setState({ key, data, error: false });
      })
      .catch(() => {
        if (cancelled || controller.signal.aborted) {
          return;
        }
        setState({ key, data: null, error: true });
      });

    return () => {
      cancelled = true;
      if (inflight) {
        inflight.waiters = Math.max(0, inflight.waiters - 1);
      }
      controller.abort();
    };
  }, [key, mediaId, region]);

  useEffect(() => {
    if (!mediaId) {
      return;
    }
    const listener = (updatedMediaId: string, updated: MediaDetailsResponse) => {
      if (updatedMediaId === mediaId) {
        setState({ key, data: updated, error: false });
      }
    };
    cacheListeners.add(listener);
    return () => {
      cacheListeners.delete(listener);
    };
  }, [key, mediaId]);

  const resolvedData = cached ?? (state.key === key ? state.data : null);
  const loading = Boolean(mediaId) && !resolvedData && !(state.key === key && state.error);
  const error = state.key === key && state.error;

  return { details: resolvedData, loading, error };
}
