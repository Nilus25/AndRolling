import { describe, expect, it } from 'vitest';
import {
  buildBrowsePath,
  buildTitlePath,
  buildWatchlistPath,
  extractUuidSuffix,
  parseAppRoute,
  slugifyTitle,
  slugifyWatchlist,
} from './slug';

describe('slug utilities', () => {
  const sampleMediaId = '123e4567-e89b-42d3-a456-556642440000';
  const sampleWatchlistId = 'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee';

  it('builds ASCII title slugs with release year and strips diacritics', () => {
    expect(slugifyTitle('The Matrix', 1999)).toBe('the-matrix-1999');
    expect(slugifyTitle('Amélie: Le Fabuleux Destin!', 2001)).toBe('amelie-le-fabuleux-destin-2001');
    expect(slugifyTitle('Blade Runner 2049', 2049)).toBe('blade-runner-2049');
    expect(slugifyWatchlist('IMDb Top 250 / Must-Watch!')).toBe('imdb-top-250-must-watch');
  });

  it('extracts UUID suffixes cleanly and rejects invalid shapes', () => {
    expect(extractUuidSuffix(`the-matrix-1999-${sampleMediaId}`)).toBe(sampleMediaId);
    expect(extractUuidSuffix(sampleMediaId.toUpperCase())).toBe(sampleMediaId);
    expect(extractUuidSuffix(`the-matrix${sampleMediaId}`)).toBeNull();
    expect(extractUuidSuffix('not-a-uuid')).toBeNull();
  });

  it('builds and parses localized EN and CA routes for titles, watchlists, and browse', () => {
    const enTitle = buildTitlePath({ mediaId: sampleMediaId, title: 'The Matrix', releaseYear: 1999 });
    expect(enTitle).toBe(`/title/the-matrix-1999-${sampleMediaId}`);
    expect(parseAppRoute(enTitle)).toEqual({
      kind: 'title',
      lang: 'en',
      mediaId: sampleMediaId,
    });

    const caWatchlist = buildWatchlistPath({
      watchlistId: sampleWatchlistId,
      name: 'Sci-Fi Classics',
      lang: 'ca',
    });
    expect(caWatchlist).toBe(`/ca/watchlist/sci-fi-classics-${sampleWatchlistId}`);
    expect(parseAppRoute(caWatchlist)).toEqual({
      kind: 'watchlist',
      lang: 'ca',
      watchlistId: sampleWatchlistId,
    });

    const virtualPath = buildWatchlistPath({ watchlistId: 'virtual:movies', lang: 'en' });
    expect(parseAppRoute(virtualPath)).toEqual({
      kind: 'watchlist',
      lang: 'en',
      watchlistId: 'virtual:movies',
    });

    const browsePath = buildBrowsePath({ query: 'matrix', type: 'movie', filtersOpen: true, lang: 'ca' });
    expect(browsePath).toBe('/ca/browse?q=matrix&type=movie&filters=1');
    expect(parseAppRoute('/ca/browse', '?q=matrix&type=movie&filters=1')).toEqual({
      kind: 'browse',
      lang: 'ca',
      query: 'matrix',
      type: 'movie',
      filtersOpen: true,
    });
  });
});
