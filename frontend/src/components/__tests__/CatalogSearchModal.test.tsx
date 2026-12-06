import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { CatalogSearchModal } from '../CatalogSearchModal';
import { I18nProvider } from '../../i18n';
import type { ApiClient } from '../../api/client';
import { clearCatalogBrowseCache } from '../../hooks/useCatalogSearch';
import type { CatalogSearchItemResponse, FilterState } from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';

const tmdbOnlyHit: CatalogSearchItemResponse = {
  mediaId: null,
  tmdbId: 999001,
  mediaType: 'Movie',
  title: 'Fresh TMDB Hit',
  originalTitle: 'Fresh TMDB Hit',
  releaseYear: 2025,
  posterPath: '/tmdb.jpg',
  rating: 7.4,
  tmdbRating: 7.4,
  imdbRating: null,
  appRating: null,
  appRatingCount: 0,
  popularity: 80,
  overview: 'Only on TMDB.',
  genres: ['Action'],
  inLocalCatalog: false,
  inOwnedWatchlistIds: [],
};

describe('CatalogSearchModal', () => {
  beforeEach(() => {
    clearCatalogBrowseCache();
  });

  it('toggles Apply current filters, opens FilterPanel modal, and labels TMDB hits as unfiltered', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      typeFilter: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [],
    });
    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'fresh',
      tmdbIncluded: true,
      hasMore: false,
      nextOffset: null,
      items: [tmdbOnlyHit],
    });
    const mockApi = { browseCatalog, searchCatalog } as unknown as ApiClient;
    const activeFilter: FilterState = {
      ...EMPTY_FILTER,
      minRating: '7.5',
    };
    const onFilterChange = vi.fn();
    const onFilterReset = vi.fn();

    render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          filter={activeFilter}
          onFilterChange={onFilterChange}
          onFilterReset={onFilterReset}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(browseCatalog).toHaveBeenCalledTimes(1);
    });
    expect(browseCatalog.mock.calls[0]?.[0]).toEqual({
      type: 'all',
      offset: 0,
      limit: 24,
      filter: undefined,
    });

    const toggle = screen.getByRole('switch', { name: /apply current filters/i });
    expect(toggle).toHaveAttribute('aria-checked', 'false');
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-checked', 'true');

    await waitFor(() => {
      expect(browseCatalog).toHaveBeenCalledTimes(2);
    });
    expect(browseCatalog.mock.calls[1]?.[0]).toEqual({
      type: 'all',
      offset: 0,
      limit: 24,
      filter: activeFilter,
    });

    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'fresh' } });
    await waitFor(() => {
      expect(searchCatalog).toHaveBeenCalled();
    });
    expect(searchCatalog.mock.calls[0]?.[3]).toEqual({
      type: 'all',
      includeTmdb: false,
      filter: activeFilter,
    });
    expect(await screen.findByText('TMDB (filters not applied)')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /edit filters/i }));
    expect(await screen.findByRole('heading', { name: /catalog filters/i })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /unseen only/i }));
    expect(onFilterChange).toHaveBeenCalledWith(
      expect.objectContaining({ excludeSeen: true }),
    );
  });

  it('switches off Apply current filters and sets query when searchRequest has disableFilters', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      typeFilter: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [],
    });
    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'director:"Dan Trachtenberg"',
      tmdbIncluded: false,
      hasMore: false,
      nextOffset: null,
      items: [],
    });
    const mockApi = { browseCatalog, searchCatalog } as unknown as ApiClient;

    const { rerender } = render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          filter={EMPTY_FILTER}
          onFilterChange={vi.fn()}
          onFilterReset={vi.fn()}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const toggle = screen.getByRole('switch', { name: /apply current filters/i });
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-checked', 'true');

    rerender(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          searchRequest={{
            query: 'director:"Dan Trachtenberg"',
            disableFilters: true,
            nonce: 123,
          }}
          filter={EMPTY_FILTER}
          onFilterChange={vi.fn()}
          onFilterReset={vi.fn()}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    expect(toggle).toHaveAttribute('aria-checked', 'false');
    expect(screen.getByRole('searchbox')).toHaveValue('director:"Dan Trachtenberg"');
    await waitFor(() => {
      expect(searchCatalog).toHaveBeenCalledWith(
        'director:"Dan Trachtenberg"',
        24,
        expect.any(AbortSignal),
        { type: 'all', includeTmdb: false, filter: undefined },
      );
    });
  });
});
