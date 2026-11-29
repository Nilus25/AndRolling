import { beforeEach, describe, expect, it } from 'vitest';
import { EMPTY_FILTER, STORAGE_FILTER_PREFIX } from '../constants';
import {
  loadStoredFilter,
  loadStoredWatchlistId,
  saveStoredFilter,
  saveStoredWatchlistId,
} from '../storage';

describe('storage helpers', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('round-trips valid user filters and selected watchlist ids', () => {
    const customFilter = {
      ...EMPTY_FILTER,
      minRating: '7.5',
      genres: ['Sci-Fi', 'Drama'],
      excludeSeen: true,
    };
    saveStoredFilter('user-1', customFilter);
    saveStoredWatchlistId('user-1', 'wl-42');

    expect(loadStoredFilter('user-1')).toEqual(customFilter);
    expect(loadStoredWatchlistId('user-1')).toBe('wl-42');
  });

  it('falls back safely when stored filter JSON is malformed or wrong shape', () => {
    localStorage.setItem(`${STORAGE_FILTER_PREFIX}user-bad`, '{not valid json');
    expect(loadStoredFilter('user-bad')).toEqual(EMPTY_FILTER);

    localStorage.setItem(`${STORAGE_FILTER_PREFIX}user-array`, '["Action"]');
    expect(loadStoredFilter('user-array')).toEqual(EMPTY_FILTER);

    localStorage.setItem(
      `${STORAGE_FILTER_PREFIX}user-partial`,
      JSON.stringify({ minRating: 8, genres: 'Sci-Fi', excludeSeen: 'yes', query: 'Drama' }),
    );
    expect(loadStoredFilter('user-partial')).toEqual({
      ...EMPTY_FILTER,
      query: 'Drama',
    });
  });
});
