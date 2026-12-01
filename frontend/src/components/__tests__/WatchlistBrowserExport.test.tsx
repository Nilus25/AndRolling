import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import type { MediaItemResponse } from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';
import { WatchlistBrowser } from '../WatchlistBrowser';

function makeMediaItem(imdbId = 'tt0111161', title = 'The Shawshank Redemption'): MediaItemResponse {
  return {
    id: `media-${imdbId}`,
    imdbId,
    title,
    originalTitle: null,
    director: 'Frank Darabont',
    releaseYear: 1994,
    rating: 9.3,
    runtimeMinutes: 142,
    numVotes: 2900000,
    mediaType: 'Movie',
    imdbUrl: `https://www.imdb.com/title/${imdbId}/`,
    genres: ['Drama'],
  };
}

describe('WatchlistBrowser CSV Export', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('hides the Export button when isGuest is true', () => {
    render(
      <WatchlistBrowser
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={1}
        hasMore={false}
        loading={false}
        loadingMore={false}
        sortBy="DEFAULT"
        sortDir="DESC"
        quickSearch=""
        listResetKey="k"
        isGuest
        onExportCsv={vi.fn()}
        onQuickSearchChange={vi.fn()}
        onChangeSort={vi.fn()}
        onLoadMore={vi.fn()}
        onToggleSeen={vi.fn()}
      />,
    );

    expect(
      screen.queryByRole('button', { name: 'Export filtered watchlist as IMDb CSV' }),
    ).not.toBeInTheDocument();
  });

  it('renders Export button when authenticated with handler, disables on empty/loading/exporting, and triggers onExportCsv on click', () => {
    const onExportCsv = vi.fn();
    const baseProps = {
      hasMore: false,
      loadingMore: false,
      sortBy: 'DEFAULT' as const,
      sortDir: 'DESC' as const,
      quickSearch: '',
      listResetKey: 'k',
      isGuest: false,
      onExportCsv,
      onQuickSearchChange: vi.fn(),
      onChangeSort: vi.fn(),
      onLoadMore: vi.fn(),
      onToggleSeen: vi.fn(),
    };

    const { rerender } = render(
      <WatchlistBrowser {...baseProps} items={[]} totalItems={0} loading={false} exporting={false} />,
    );

    const exportBtn = screen.getByRole('button', {
      name: 'Export filtered watchlist as IMDb CSV',
    });
    expect(exportBtn).toBeDisabled();
    expect(exportBtn).toHaveTextContent('Export');

    rerender(
      <WatchlistBrowser
        {...baseProps}
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={1}
        loading
        exporting={false}
      />,
    );
    expect(exportBtn).toBeDisabled();

    rerender(
      <WatchlistBrowser
        {...baseProps}
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={1}
        loading={false}
        exporting
      />,
    );
    expect(exportBtn).toBeDisabled();
    expect(exportBtn).toHaveTextContent('Export');

    rerender(
      <WatchlistBrowser
        {...baseProps}
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={1}
        loading={false}
        exporting={false}
      />,
    );
    expect(exportBtn).toBeEnabled();
    fireEvent.click(exportBtn);
    expect(onExportCsv).toHaveBeenCalledTimes(1);
  });

  it('api.exportWatchlistCsv requests /export without pagination params and parses Content-Disposition filename', async () => {
    const csvText = 'Const,Title\ntt0111161,The Shawshank Redemption\n';
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(csvText, {
        status: 200,
        headers: {
          'Content-Type': 'text/csv',
          'Content-Disposition': 'attachment; filename="my-watchlist-export.csv"',
        },
      }),
    );

    const result = await api.exportWatchlistCsv(
      'wl/1',
      { ...EMPTY_FILTER, minRating: '8.0', genres: ['Drama'], excludeSeen: true },
      'RATING',
      'DESC',
      'shawshank',
    );

    expect(fetchSpy).toHaveBeenCalledTimes(1);
    const [url, init] = fetchSpy.mock.calls[0];
    expect(String(url)).toContain('/api/watchlists/wl%2F1/export?');
    expect(String(url)).toContain('minRating=8.0');
    expect(String(url)).toContain('genres=Drama');
    expect(String(url)).toContain('excludeSeen=true');
    expect(String(url)).toContain('sortBy=RATING');
    expect(String(url)).toContain('sortDir=DESC');
    expect(String(url)).toContain('quickSearch=shawshank');
    expect(String(url)).not.toContain('page=');
    expect(String(url)).not.toContain('size=');
    expect(init?.credentials).toBe('include');
    expect(result.filename).toBe('my-watchlist-export.csv');
    expect(result.blob.size).toBe(csvText.length);

    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(csvText, { status: 200 }),
    );
    const fallbackResult = await api.exportWatchlistCsv('wl-2', EMPTY_FILTER);
    expect(fallbackResult.filename).toBe('watchlist-export.csv');
  });
});
