import type { FilterState } from '../types/api';
import { EMPTY_FILTER, STORAGE_FILTER_PREFIX, STORAGE_WATCHLIST_PREFIX } from './constants';

function asString(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function asStringArray(value: unknown): string[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter((item): item is string => typeof item === 'string');
}

export function loadStoredFilter(userId: string): FilterState {
  try {
    const raw = localStorage.getItem(`${STORAGE_FILTER_PREFIX}${userId}`);
    if (!raw) {
      return EMPTY_FILTER;
    }
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return EMPTY_FILTER;
    }
    const obj = parsed as Record<string, unknown>;
    return {
      minRating: asString(obj.minRating),
      maxRating: asString(obj.maxRating),
      minYear: asString(obj.minYear),
      maxYear: asString(obj.maxYear),
      minRuntime: asString(obj.minRuntime),
      maxRuntime: asString(obj.maxRuntime),
      minVotes: asString(obj.minVotes),
      maxVotes: asString(obj.maxVotes),
      genres: asStringArray(obj.genres),
      mediaTypes: asStringArray(obj.mediaTypes),
      keywords: asString(obj.keywords),
      excludeSeen: typeof obj.excludeSeen === 'boolean' ? obj.excludeSeen : false,
      query: asString(obj.query),
    };
  } catch {
    return EMPTY_FILTER;
  }
}

export function saveStoredFilter(userId: string, filter: FilterState): void {
  try {
    localStorage.setItem(`${STORAGE_FILTER_PREFIX}${userId}`, JSON.stringify(filter));
  } catch {
    // Ignore storage quota or private-mode restrictions
  }
}

export function loadStoredWatchlistId(userId: string): string | null {
  try {
    return localStorage.getItem(`${STORAGE_WATCHLIST_PREFIX}${userId}`);
  } catch {
    return null;
  }
}

export function saveStoredWatchlistId(userId: string, watchlistId: string): void {
  try {
    localStorage.setItem(`${STORAGE_WATCHLIST_PREFIX}${userId}`, watchlistId);
  } catch {
    // Ignore storage quota or private-mode restrictions
  }
}
