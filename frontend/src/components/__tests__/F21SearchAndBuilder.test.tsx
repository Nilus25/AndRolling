import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import { CatalogSearchBar } from '../CatalogSearchBar';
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
      expect(searchCatalog).toHaveBeenCalledWith('matrix', 10, expect.any(AbortSignal));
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
});
