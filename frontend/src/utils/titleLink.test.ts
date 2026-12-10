import { describe, expect, it } from 'vitest';
import { buildTitleDetailsUrl } from './titleLink';

describe('titleLink', () => {
  const sampleId = '123e4567-e89b-42d3-a456-556642440000';

  it('builds clean localized /title/ URLs for local media items', () => {
    window.history.replaceState(null, '', '/');
    expect(
      buildTitleDetailsUrl({
        mediaId: sampleId,
        title: 'The Matrix',
        releaseYear: 1999,
      }),
    ).toBe(`/title/the-matrix-1999-${sampleId}`);

    window.history.replaceState(null, '', '/ca/');
    expect(
      buildTitleDetailsUrl({
        mediaId: sampleId,
        title: 'The Matrix',
        releaseYear: 1999,
      }, true),
    ).toBe(`/ca/title/the-matrix-1999-${sampleId}`);
  });

  it('falls back to tmdbId query link only for signed-in unresolved search hits', () => {
    window.history.replaceState(null, '', '/');
    expect(
      buildTitleDetailsUrl({ tmdbId: 603, mediaType: 'MOVIE' }, false),
    ).toBe('/?tmdbId=603&tmdbType=MOVIE');
    expect(
      buildTitleDetailsUrl({ tmdbId: 603, mediaType: 'MOVIE' }, true),
    ).toBeNull();
  });
});
