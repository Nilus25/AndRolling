import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { CatalogSearchBar } from '../CatalogSearchBar';
import { I18nProvider } from '../../i18n';
import type { ApiClient } from '../../api/client';
import type { CatalogSearchItemResponse, WatchlistResponse } from '../../types/api';

const ownedWatchlist: WatchlistResponse = {
  id: 'wl-1',
  name: 'My List',
  itemCount: 1,
  updatedAt: '2026-01-01T00:00:00Z',
  owned: true,
  ownerName: 'Tester',
  visibility: 'PRIVATE',
  shareCode: null,
  official: false,
};

const sampleItems: CatalogSearchItemResponse[] = [
  {
    mediaId: 'm-1',
    tmdbId: 766507,
    mediaType: 'Movie',
    title: 'Prey',
    originalTitle: 'Prey',
    director: 'Dan Trachtenberg',
    releaseYear: 2022,
    posterPath: '/prey.jpg',
    rating: 7.1,
    tmdbRating: 7.7,
    imdbRating: 7.1,
    appRating: null,
    appRatingCount: 0,
    popularity: 95,
    overview: 'Comanche warrior.',
    genres: ['Action'],
    inLocalCatalog: true,
    inOwnedWatchlistIds: ['wl-1'],
  },
  {
    mediaId: 'm-2',
    tmdbId: 106,
    mediaType: 'Movie',
    title: 'Predator',
    originalTitle: 'Predator',
    releaseYear: 1987,
    posterPath: '/predator.jpg',
    rating: 7.8,
    tmdbRating: 7.5,
    imdbRating: 7.8,
    appRating: null,
    appRatingCount: 0,
    popularity: 85,
    overview: 'Jungle commando.',
    genres: ['Action'],
    inLocalCatalog: true,
    inOwnedWatchlistIds: [],
  },
];

function createStubApi(): ApiClient {
  return {
    browseCatalog: vi.fn().mockResolvedValue({ items: [], hasMore: false, nextOffset: null }),
    searchCatalog: vi.fn().mockResolvedValue({ items: sampleItems, tmdbIncluded: false }),
  } as unknown as ApiClient;
}

describe('CatalogSearchBar quick search actions', () => {
  it('renders + / - and seen buttons instead of the in-lists badge', async () => {
    const apiClient = createStubApi();
    const onSelectResult = vi.fn();
    const onToggleInActiveWatchlist = vi.fn().mockResolvedValue(sampleItems[0]);
    const onToggleSeen = vi.fn().mockResolvedValue(sampleItems[1]);

    render(
      <I18nProvider>
        <CatalogSearchBar
          isGuest={false}
          resolvingKey={null}
          selectedOwnedWatchlist={ownedWatchlist}
          seenSet={new Set(['m-1'])}
          onToggleInActiveWatchlist={onToggleInActiveWatchlist}
          onToggleSeen={onToggleSeen}
          onSelectResult={onSelectResult}
          onOpenModal={vi.fn()}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    const input = screen.getByRole('searchbox');
    expect(screen.getByRole('button', { name: 'Browse' })).toBeInTheDocument();
    fireEvent.focus(input);
    fireEvent.change(input, { target: { value: 'predator' } });

    await waitFor(
      () => {
        expect(screen.getByText('Prey')).toBeInTheDocument();
        expect(screen.getByText('Predator')).toBeInTheDocument();
      },
      { timeout: 2000 },
    );

    expect(screen.queryByText(/In lists/i)).not.toBeInTheDocument();

    const removeBtns = screen.getAllByRole('button', { name: /Remove from My List/i });
    const addBtns = screen.getAllByRole('button', { name: /Add to My List/i });
    expect(removeBtns).toHaveLength(1);
    expect(addBtns).toHaveLength(1);
    expect(removeBtns[0]).toHaveClass('border-[#FF7A00]', 'bg-[#FF7A00]', 'text-[#090118]');
    expect(screen.getByText('Dan Trachtenberg')).toBeInTheDocument();

    const seenButtons = screen.getAllByRole('button', { name: /Seen|Mark as seen/i });
    expect(seenButtons).toHaveLength(2);
    expect(seenButtons[0]).toHaveAttribute('aria-pressed', 'true');
    expect(seenButtons[1]).toHaveAttribute('aria-pressed', 'false');

    await act(async () => {
      fireEvent.click(removeBtns[0]);
    });
    expect(onToggleInActiveWatchlist).toHaveBeenCalledWith(sampleItems[0]);
    expect(onSelectResult).not.toHaveBeenCalled();

    await act(async () => {
      fireEvent.click(seenButtons[1]);
    });
    expect(onToggleSeen).toHaveBeenCalledWith(sampleItems[1], false);
    expect(onSelectResult).not.toHaveBeenCalled();

    fireEvent.change(input, { target: { value: 'prey' } });
    expect(screen.getByText(/Loading/i)).toBeInTheDocument();
  });
});
