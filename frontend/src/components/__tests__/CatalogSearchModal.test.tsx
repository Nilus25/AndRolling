import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { CatalogSearchModal } from '../CatalogSearchModal';
import { I18nProvider } from '../../i18n';
import { api, type ApiClient } from '../../api/client';
import { clearCatalogBrowseCache, prefetchCatalogBrowse } from '../../hooks/useCatalogSearch';
import type {
  CatalogSearchItemResponse,
  FilterState,
  VirtualWatchlistResponse,
  WatchlistResponse,
} from '../../types/api';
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
    vi.restoreAllMocks();
    clearCatalogBrowseCache();
  });

  it('toggles Apply current filters, opens FilterPanel modal, and labels TMDB hits as unfiltered', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      typeFilter: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [
        {
          mediaId: 'media-0',
          tmdbId: 335984,
          mediaType: 'Movie',
          title: 'Blade Runner 2049',
          originalTitle: 'Blade Runner 2049',
          director: 'Denis Villeneuve',
          releaseYear: 2017,
          runtimeMinutes: 164,
          posterPath: '/br2049.jpg',
          rating: 8.0,
          tmdbRating: 7.6,
          imdbRating: 8.0,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'A young blade runner.',
          genres: ['Sci-Fi'],
          inLocalCatalog: true,
          inOwnedWatchlistIds: [],
        },
      ],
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
      items: [
        {
          mediaId: 'media-0',
          tmdbId: 335984,
          mediaType: 'Movie',
          title: 'Blade Runner 2049',
          originalTitle: 'Blade Runner 2049',
          director: 'Denis Villeneuve',
          releaseYear: 2017,
          runtimeMinutes: 164,
          posterPath: '/br2049.jpg',
          rating: 8.0,
          tmdbRating: 7.6,
          imdbRating: 8.0,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'A young blade runner.',
          genres: ['Sci-Fi'],
          inLocalCatalog: true,
          inOwnedWatchlistIds: [],
        },
      ],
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

  it('switches to Watchlist tab, groups watchlists, supports sort/type/filters, and selects a title', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      typeFilter: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [
        {
          mediaId: 'media-0',
          tmdbId: 335984,
          mediaType: 'Movie',
          title: 'Blade Runner 2049',
          originalTitle: 'Blade Runner 2049',
          director: 'Denis Villeneuve',
          releaseYear: 2017,
          runtimeMinutes: 164,
          posterPath: '/br2049.jpg',
          rating: 8.0,
          tmdbRating: 7.6,
          imdbRating: 8.0,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'A young blade runner.',
          genres: ['Sci-Fi'],
          inLocalCatalog: true,
          inOwnedWatchlistIds: [],
        },
      ],
    });
    const getWatchlistItems = vi.fn().mockResolvedValue({
      items: [
        {
          item: {
            id: 'media-1',
            imdbId: 'tt0133093',
            tmdbId: 603,
            title: 'The Matrix',
            originalTitle: 'The Matrix',
            director: 'Lana Wachowski',
            releaseYear: 1999,
            rating: 8.7,
            runtimeMinutes: 136,
            numVotes: 2000000,
            imdbRating: 8.7,
            tmdbRating: 8.2,
            appRating: 9.0,
            appRatingCount: 4,
            posterPath: '/matrix.jpg',
            overview: 'A hacker discovers reality is a simulation.',
            mediaType: 'Movie',
            imdbUrl: 'https://www.imdb.com/title/tt0133093/',
            genres: ['Action', 'Sci-Fi'],
          },
          seen: false,
        },
      ],
      page: 0,
      size: 24,
      totalItems: 1,
      totalPages: 1,
      hasMore: false,
      unseenCount: 1,
      avgRating: 8.7,
      topGenre: 'Action',
    });
    const mockApi = { browseCatalog, getWatchlistItems } as unknown as ApiClient;

    const watchlists: WatchlistResponse[] = [
      {
        id: 'wl-mine',
        name: 'My Sci-Fi',
        itemCount: 1,
        updatedAt: '2026-01-01T00:00:00Z',
        owned: true,
        ownerName: 'nil',
        visibility: 'PRIVATE',
        shareCode: null,
        official: false,
        pinned: true,
        tags: [
          { slug: 'scifi', label: 'scifi', curated: true },
          { slug: 'cyberpunk', label: 'cyberpunk', curated: false },
        ],
        tagLinks: [{ parentSlug: 'scifi', childSlug: 'cyberpunk' }],
      },
      {
        id: 'wl-follow',
        name: 'Friend Picks',
        itemCount: 12,
        updatedAt: '2026-01-01T00:00:00Z',
        owned: false,
        ownerName: 'alex',
        visibility: 'SHARED',
        shareCode: null,
        official: false,
        pinned: false,
        tags: [],
      },
    ];
    const publicWatchlists: WatchlistResponse[] = [
      {
        id: 'wl-official',
        name: 'IMDB Top 250',
        itemCount: 250,
        updatedAt: '2026-01-01T00:00:00Z',
        owned: false,
        ownerName: 'androlling',
        visibility: 'PUBLIC',
        shareCode: null,
        official: true,
        pinned: false,
        tags: [],
      },
    ];
    const virtualLists: VirtualWatchlistResponse[] = [
      {
        id: 'virtual:seen',
        kind: 'SEEN',
        itemCount: 42,
      },
    ];

    const onSelectResult = vi.fn();
    const onItemsChange = vi.fn();
    const activeFilter: FilterState = { ...EMPTY_FILTER, minRating: '8.0' };

    render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          watchlists={watchlists}
          publicWatchlists={publicWatchlists}
          virtualLists={virtualLists}
          selectedWatchlistId="wl-mine"
          selectedOwnedWatchlist={watchlists[0]}
          filter={activeFilter}
          onFilterChange={vi.fn()}
          onFilterReset={vi.fn()}
          onItemsChange={onItemsChange}
          onSelectResult={onSelectResult}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const typeAllInitial = screen.getByRole('button', { name: /^all$/i });
    const searchboxInitial = screen.getByRole('searchbox');
    const tablistRowInitial = screen.getByRole('tablist').parentElement;
    expect(tablistRowInitial).toHaveClass('border-[#00E5FF]/60');
    expect(typeAllInitial).toHaveClass('bg-[#00E5FF]');
    expect(searchboxInitial).toHaveClass('border-[#00E5FF]/50');

    expect(await screen.findByText('Directed by Denis Villeneuve')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('tab', { name: /browse watchlist/i }));
    const hiddenHeading = screen.getByRole('heading', { name: /^browse$/i });
    expect(hiddenHeading).toHaveClass('sr-only');
    expect(screen.getByRole('tab', { name: /catalog search/i })).toBeInTheDocument();

    const typeAllBtn = screen.getByRole('button', { name: /^all$/i });
    const searchbox = screen.getByRole('searchbox');
    const applySwitch = screen.getByRole('switch', { name: /apply current filters/i });
    const selectorBeforeLoad = screen.getByRole('button', { name: /^watchlist$/i });
    expect(tablistRowInitial).toHaveClass('border-[#FF7A00]/65');
    expect(typeAllBtn).toHaveClass('bg-[#FF7A00]');
    expect(searchbox).toHaveClass('border-[#FF7A00]/55');
    expect(
      typeAllBtn.compareDocumentPosition(searchbox) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(
      searchbox.compareDocumentPosition(applySwitch) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(
      applySwitch.compareDocumentPosition(selectorBeforeLoad) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();

    const unfilteredWatchlistFilter: FilterState = {
      ...EMPTY_FILTER,
      excludeSequels: false,
    };

    await waitFor(() => {
      expect(getWatchlistItems).toHaveBeenCalledWith(
        'wl-mine',
        unfilteredWatchlistFilter,
        'ADDED_AT',
        'DESC',
        0,
        24,
        undefined,
        expect.any(AbortSignal),
      );
    });

    expect(await screen.findByText('The Matrix')).toBeInTheDocument();
    expect(screen.getByText('Directed by Lana Wachowski')).toBeInTheDocument();

    const selectorButton = screen.getByRole('button', { name: /^watchlist$/i });
    expect(selectorButton).toHaveTextContent('My Sci-Fi (1)');
    fireEvent.click(selectorButton);

    expect(screen.getByRole('button', { name: /pinned/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /mine/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /followed/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /official/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /virtual/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /scifi/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /cyberpunk/i })).toBeInTheDocument();
    expect(screen.getAllByRole('option', { name: 'My Sci-Fi (1)' }).length).toBeGreaterThan(0);

    fireEvent.click(selectorButton);

    fireEvent.click(screen.getByText('The Matrix'));
    expect(onSelectResult).toHaveBeenCalledWith(
      expect.objectContaining({
        mediaId: 'media-1',
        title: 'The Matrix',
        inOwnedWatchlistIds: ['wl-mine'],
      }),
    );

    fireEvent.click(screen.getByRole('button', { name: /sort:/i }));
    fireEvent.click(screen.getByRole('option', { name: /^rating$/i }));
    await waitFor(() => {
      expect(getWatchlistItems).toHaveBeenLastCalledWith(
        'wl-mine',
        unfilteredWatchlistFilter,
        'RATING',
        'DESC',
        0,
        24,
        undefined,
        expect.any(AbortSignal),
      );
    });

    fireEvent.click(screen.getByRole('switch', { name: /apply current filters/i }));
    await waitFor(() => {
      expect(getWatchlistItems).toHaveBeenLastCalledWith(
        'wl-mine',
        activeFilter,
        'RATING',
        'DESC',
        0,
        24,
        undefined,
        expect.any(AbortSignal),
      );
    });

    fireEvent.click(selectorButton);
    fireEvent.click(screen.getByRole('button', { name: /followed/i }));
    fireEvent.click(screen.getByRole('button', { name: /general/i }));
    fireEvent.click(screen.getByRole('option', { name: /Friend Picks/i }));
    await waitFor(() => {
      expect(getWatchlistItems).toHaveBeenLastCalledWith(
        'wl-follow',
        activeFilter,
        'RATING',
        'DESC',
        0,
        24,
        undefined,
        expect.any(AbortSignal),
      );
    });
  });

  it('renders mobile Back button and desktop Close button cleanly', async () => {
    const onClose = vi.fn();
    const browseCatalog = vi.fn().mockResolvedValue({
      typeFilter: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [
        {
          mediaId: 'media-0',
          tmdbId: 335984,
          mediaType: 'Movie',
          title: 'Blade Runner 2049',
          originalTitle: 'Blade Runner 2049',
          director: 'Denis Villeneuve',
          releaseYear: 2017,
          runtimeMinutes: 164,
          posterPath: '/br2049.jpg',
          rating: 8.0,
          tmdbRating: 7.6,
          imdbRating: 8.0,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'A young blade runner.',
          genres: ['Sci-Fi'],
          inLocalCatalog: true,
          inOwnedWatchlistIds: [],
        },
      ],
    });
    const mockApi = { browseCatalog, searchCatalog: vi.fn() } as unknown as ApiClient;

    render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={true}
          resolvingKey={null}
          filter={EMPTY_FILTER}
          onFilterChange={vi.fn()}
          onFilterReset={vi.fn()}
          onSelectResult={vi.fn()}
          onClose={onClose}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(browseCatalog).toHaveBeenCalledTimes(1);
    });

    const backBtn = screen.getByRole('button', { name: 'Back' });
    expect(backBtn).toHaveClass('sm:hidden');
    const desktopCloseBtn = screen.getByRole('button', { name: 'Close' });
    expect(desktopCloseBtn).toHaveClass('hidden', 'sm:inline-flex');

    fireEvent.click(backBtn);
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('hydrates immediately on first open when catalog browse was already prefetched', async () => {
    const browseSpy = vi.spyOn(api, 'browseCatalog').mockResolvedValue({
      type: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [
        {
          mediaId: 'media-prefetched',
          tmdbId: 335984,
          mediaType: 'Movie',
          title: 'Prefetched Blade Runner',
          originalTitle: 'Prefetched Blade Runner',
          director: 'Denis Villeneuve',
          releaseYear: 2017,
          runtimeMinutes: 164,
          posterPath: '/br2049.jpg',
          rating: 8.0,
          tmdbRating: 7.6,
          imdbRating: 8.0,
          appRating: null,
          appRatingCount: 0,
          popularity: 95,
          overview: 'Already in browseCache before modal mount.',
          genres: ['Sci-Fi'],
          inLocalCatalog: true,
          inOwnedWatchlistIds: [],
        },
      ],
    });

    await prefetchCatalogBrowse('all', 24);
    expect(browseSpy).toHaveBeenCalledTimes(1);

    render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={true}
          resolvingKey={null}
          filter={EMPTY_FILTER}
          onFilterChange={vi.fn()}
          onFilterReset={vi.fn()}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(await screen.findByText('Prefetched Blade Runner')).toBeInTheDocument();
    expect(browseSpy).toHaveBeenCalledTimes(1);
  });
});
