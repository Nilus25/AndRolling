import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import { CatalogSearchBar } from '../CatalogSearchBar';
import { CatalogSearchModal } from '../CatalogSearchModal';
import { WatchlistRow } from '../WatchlistRow';
import type { ApiClient } from '../../api/client';
import type { MediaItemResponse } from '../../types/api';

const SAMPLE_ITEM: MediaItemResponse = {
  id: 'media-1',
  imdbId: 'tt0133093',
  tmdbId: 603,
  title: 'The Matrix',
  originalTitle: null,
  director: 'Lana Wachowski',
  releaseYear: 1999,
  rating: 8.7,
  runtimeMinutes: 136,
  numVotes: 2000000,
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt0133093/',
  genres: ['Sci-Fi'],
};

describe('F-21 Catalog Search & Watchlist Builder UI', () => {
  it('shows local-only placeholder in Guest Mode and debounces catalog search', async () => {
    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'matrix',
      tmdbIncluded: false,
      items: [
        {
          mediaId: 'media-1',
          tmdbId: 603,
          mediaType: 'Movie',
          title: 'The Matrix',
          originalTitle: null,
          releaseYear: 1999,
          posterPath: '/matrix.jpg',
          rating: 8.7,
          tmdbRating: 8.2,
          imdbRating: 8.7,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'Neo awakens.',
          inLocalCatalog: true,
          inOwnedWatchlistIds: [],
        },
      ],
    });
    const mockApi = { searchCatalog } as unknown as ApiClient;
    const onSelectResult = vi.fn();

    render(
      <I18nProvider>
        <CatalogSearchBar
          isGuest
          resolvingKey={null}
          onSelectResult={onSelectResult}
          onOpenModal={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const input = screen.getByPlaceholderText(/Search local catalog/i);
    fireEvent.change(input, { target: { value: 'matrix' } });

    await waitFor(() => {
      expect(searchCatalog).toHaveBeenCalledWith('matrix', 10, expect.any(AbortSignal), {
        type: 'all',
        includeTmdb: false,
      });
    });

    const option = await screen.findByRole('option', { name: /The Matrix/i });
    fireEvent.click(option);
    expect(onSelectResult).toHaveBeenCalledWith(expect.objectContaining({ mediaId: 'media-1' }));
  });

  it('renders remove button on WatchlistRow only when onRemoveItem is provided', () => {
    const onRemoveItem = vi.fn();
    const { rerender } = render(
      <I18nProvider>
        <WatchlistRow
          item={SAMPLE_ITEM}
          seen={false}
          onToggleSeen={vi.fn()}
          onRemoveItem={onRemoveItem}
        />
      </I18nProvider>,
    );

    const removeBtn = screen.getByRole('button', { name: /Remove from watchlist: The Matrix/i });
    fireEvent.click(removeBtn);
    expect(onRemoveItem).toHaveBeenCalledWith(SAMPLE_ITEM);

    rerender(
      <I18nProvider>
        <WatchlistRow item={SAMPLE_ITEM} seen={false} onToggleSeen={vi.fn()} />
      </I18nProvider>,
    );
    expect(
      screen.queryByRole('button', { name: /Remove from watchlist: The Matrix/i }),
    ).not.toBeInTheDocument();
  });

  it('browses popular catalog immediately with hidden scrollbar, scroll cue, and explicit Search TMDB button', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      type: 'all',
      offset: 0,
      limit: 24,
      hasMore: true,
      nextOffset: 24,
      items: [
        {
          mediaId: 'media-1',
          tmdbId: 603,
          mediaType: 'Movie',
          title: 'The Matrix',
          originalTitle: null,
          releaseYear: 1999,
          posterPath: '/matrix.jpg',
          rating: 8.7,
          tmdbRating: 8.2,
          imdbRating: 8.7,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'Neo awakens.',
          genres: ['Action', 'Sci-Fi'],
          inLocalCatalog: true,
          inOwnedWatchlistIds: ['wl-1'],
        },
      ],
    });
    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'matrix',
      tmdbIncluded: false,
      items: [
        {
          mediaId: 'media-1',
          tmdbId: 603,
          mediaType: 'Movie',
          title: 'The Matrix',
          originalTitle: null,
          releaseYear: 1999,
          posterPath: '/matrix.jpg',
          rating: 8.7,
          tmdbRating: 8.2,
          imdbRating: 8.7,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'Neo awakens.',
          genres: ['Action', 'Sci-Fi'],
          inLocalCatalog: true,
          inOwnedWatchlistIds: [],
        },
      ],
    });
    const mockApi = { browseCatalog, searchCatalog } as unknown as ApiClient;

    const onToggleInActiveWatchlist = vi.fn().mockResolvedValue({
      mediaId: 'media-1',
      tmdbId: 603,
      mediaType: 'Movie',
      title: 'The Matrix',
      originalTitle: null,
      releaseYear: 1999,
      posterPath: '/matrix.jpg',
      rating: 8.7,
      tmdbRating: 8.2,
      imdbRating: 8.7,
      appRating: null,
      appRatingCount: 0,
      popularity: 95,
      overview: 'Neo awakens.',
      genres: ['Action', 'Sci-Fi'],
      inLocalCatalog: true,
      inOwnedWatchlistIds: [],
    });

    const onToggleSeen = vi.fn().mockResolvedValue({
      mediaId: 'media-1',
      tmdbId: 603,
      mediaType: 'Movie',
      title: 'The Matrix',
      originalTitle: null,
      releaseYear: 1999,
      posterPath: '/matrix.jpg',
      rating: 8.7,
      tmdbRating: 8.2,
      imdbRating: 8.7,
      appRating: null,
      appRatingCount: 0,
      popularity: 95,
      overview: 'Neo awakens.',
      genres: ['Action', 'Sci-Fi'],
      inLocalCatalog: true,
      inOwnedWatchlistIds: [],
    });

    render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          selectedOwnedWatchlist={{
            id: 'wl-1',
            name: 'Nil',
            itemCount: 1,
            updatedAt: '2026-01-01T00:00:00Z',
            owned: true,
            ownerName: 'nil',
            visibility: 'PRIVATE',
            shareCode: null,
            official: false,
          }}
          seenSet={new Set()}
          onToggleInActiveWatchlist={onToggleInActiveWatchlist}
          onToggleSeen={onToggleSeen}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    expect(await screen.findByText('The Matrix')).toBeInTheDocument();
    expect(screen.getByText('Action')).toBeInTheDocument();
    expect(screen.getByText('Sci-Fi')).toBeInTheDocument();
    expect(screen.queryByText('In list')).not.toBeInTheDocument();
    expect(browseCatalog).toHaveBeenCalledWith(
      { type: 'all', offset: 0, limit: 24 },
      expect.any(AbortSignal),
    );
    expect(screen.getByLabelText('Scroll down for more titles')).toBeInTheDocument();
    expect(screen.queryByText('Scroll down for more titles')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Remove from Nil' }));
    await waitFor(() => {
      expect(onToggleInActiveWatchlist).toHaveBeenCalledTimes(1);
    });
    expect(screen.getByRole('button', { name: 'Add to Nil' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Mark as Seen' }));
    await waitFor(() => {
      expect(onToggleSeen).toHaveBeenCalledTimes(1);
    });

    const scrollContainer = screen.getByText('The Matrix').closest('.scrollbar-none');
    expect(scrollContainer).not.toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'Movies' }));
    await waitFor(() => {
      expect(browseCatalog).toHaveBeenCalledWith(
        { type: 'movie', offset: 0, limit: 24 },
        expect.any(AbortSignal),
      );
    });

    const searchInput = screen.getByRole('searchbox');
    fireEvent.change(searchInput, { target: { value: 'matrix' } });

    await waitFor(() => {
      expect(searchCatalog).toHaveBeenCalledWith('matrix', 24, expect.any(AbortSignal), {
        type: 'movie',
        includeTmdb: false,
      });
    });

    const tmdbBtn = await screen.findByRole('button', { name: 'Search TMDB' });
    fireEvent.click(tmdbBtn);
    await waitFor(() => {
      expect(searchCatalog).toHaveBeenCalledWith('matrix', 24, expect.any(AbortSignal), {
        type: 'movie',
        includeTmdb: true,
      });
    });
  });
});
