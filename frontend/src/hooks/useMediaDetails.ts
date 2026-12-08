import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { MediaDetailsResponse } from '../types/api';
import { buildTmdbImageUrl } from '../utils/tmdb';

const detailsCache = new Map<string, MediaDetailsResponse>();
const inflightRequests = new Map<string, Promise<MediaDetailsResponse | null>>();
const cacheListeners = new Set<(mediaId: string, updated: MediaDetailsResponse) => void>();

function cacheKey(mediaId: string, region?: string): string {
  return `${mediaId}:${region ?? ''}`;
}

export function seedMediaDetailsCache(data: MediaDetailsResponse, region?: string): void {
  detailsCache.set(cacheKey(data.item.id, region), data);
}

function patchCachedUserState(
  mediaId: string,
  updater: (prev: NonNullable<MediaDetailsResponse['userState']>) => NonNullable<MediaDetailsResponse['userState']>,
): void {
  for (const [k, existing] of detailsCache.entries()) {
    if (!k.startsWith(`${mediaId}:`) || !existing.userState) {
      continue;
    }
    const updated: MediaDetailsResponse = {
      ...existing,
      userState: updater(existing.userState),
    };
    detailsCache.set(k, updated);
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

export function getCachedMediaDetails(
  mediaId: string,
  region?: string,
): MediaDetailsResponse | null {
  return detailsCache.get(cacheKey(mediaId, region)) ?? null;
}

export function clearMediaDetailsCache(): void {
  detailsCache.clear();
  inflightRequests.clear();
}

export async function prefetchMediaDetails(
  mediaId: string,
  region?: string,
): Promise<MediaDetailsResponse | null> {
  const key = cacheKey(mediaId, region);
  const cached = detailsCache.get(key);
  if (cached) {
    return cached;
  }
  const existing = inflightRequests.get(key);
  if (existing) {
    return existing;
  }
  const promise = api
    .getMediaDetails(mediaId, region)
    .then((data) => {
      detailsCache.set(key, data);
      if (typeof Image !== 'undefined') {
        const urls = [
          buildTmdbImageUrl(data.item.posterPath, 'w342'),
          buildTmdbImageUrl(data.item.backdropPath, 'w780'),
          ...data.cast.map((c) => buildTmdbImageUrl(c.profilePath, 'w45')),
          ...(data.availability?.offers ?? []).map((o) => buildTmdbImageUrl(o.logoPath, 'w92')),
        ];
        for (const url of urls) {
          if (url) {
            const img = new Image();
            img.src = url;
          }
        }
      }
      return data;
    })
    .catch(() => null)
    .finally(() => {
      inflightRequests.delete(key);
    });
  inflightRequests.set(key, promise);
  return promise;
}

export function useMediaDetails(mediaId: string | null, region?: string) {
  const key = mediaId ? cacheKey(mediaId, region) : '';
  const cached = mediaId ? detailsCache.get(key) ?? null : null;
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
    const existing = detailsCache.get(key);
    if (existing) {
      setState({ key, data: existing, error: false });
      return;
    }

    const controller = new AbortController();
    let cancelled = false;

    setState({ key, data: null, error: false });

    const inflight = inflightRequests.get(key);
    const requestPromise = inflight
      ? inflight.then((data) => {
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
        detailsCache.set(key, data);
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
