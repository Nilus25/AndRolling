import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { CatalogSearchBar } from '../CatalogSearchBar';
import { CatalogSearchModal } from '../CatalogSearchModal';
import { PickCard } from '../PickCard';
import { ProfileBar } from '../ProfileBar';
import { WatchlistMembershipModal } from '../WatchlistMembershipPicker';
import { WatchlistRow } from '../WatchlistRow';
import { I18nProvider } from '../../i18n';
import type { ApiClient } from '../../api/client';
import { clearCatalogBrowseCache } from '../../hooks/useCatalogSearch';
import type { CatalogSearchItemResponse, MediaItemResponse, WatchlistResponse } from '../../types/api';

const ownedWatchlist: WatchlistResponse = {
  id: 'wl-1',
  name: 'Weekend Picks',
  itemCount: 3,
  updatedAt: '2026-01-01T00:00:00Z',
  owned: true,
  ownerName: 'nil',
  visibility: 'PRIVATE',
  shareCode: null,
  official: false,
};

const catalogItem: CatalogSearchItemResponse = {
  mediaId: 'media-1',
  tmdbId: 603,
  mediaType: 'Movie',
  title: 'The Matrix',
  originalTitle: 'The Matrix',
  releaseYear: 1999,
  runtimeMinutes: 136,
  posterPath: '/matrix.jpg',
  rating: 8.7,
  tmdbRating: 8.2,
  imdbRating: 8.7,
  appRating: 9.0,
  appRatingCount: 4,
  userRating: 9.5,
  popularity: 95,
  overview: 'A computer hacker learns the true nature of reality.',
  genres: ['Action', 'Sci-Fi'],
  inLocalCatalog: true,
  inOwnedWatchlistIds: [],
};

const mediaItem: MediaItemResponse = {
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
  posterPath: '/matrix.jpg',
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt0133093/',
  genres: ['Action', 'Sci-Fi'],
  userRating: 9.5,
};

const lastSessionItem: MediaItemResponse = {
  ...mediaItem,
  id: 'media-2',
  imdbId: 'tt0137523',
  title: 'Fight Club',
  originalTitle: 'Fight Club',
};

describe('QoL improvements', () => {
  beforeEach(() => {
    clearCatalogBrowseCache();
    window.history.replaceState(null, '', '/');
  });

  it('shows userRating and neutral runtime on CatalogSearchModal cards, omits visible loading strip, and supports middle-click and right-click +', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      type: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [catalogItem],
    });
    const searchCatalog = vi.fn().mockImplementation(
      () =>
        new Promise((resolve) => {
          setTimeout(
            () =>
              resolve({
                query: 'matrix',
                tmdbIncluded: false,
                hasMore: false,
                nextOffset: null,
                items: [catalogItem],
              }),
            300,
          );
        }),
    );
    const mockApi = { browseCatalog, searchCatalog } as unknown as ApiClient;
    const onOpenWatchlistPicker = vi.fn();
    const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null);

    try {
      render(
        <I18nProvider>
          <CatalogSearchModal
            isGuest={false}
            resolvingKey={null}
            selectedOwnedWatchlist={ownedWatchlist}
            onToggleInActiveWatchlist={vi.fn()}
            onOpenWatchlistPicker={onOpenWatchlistPicker}
            onSelectResult={vi.fn()}
            onClose={vi.fn()}
            apiClient={mockApi}
          />
        </I18nProvider>,
      );

      expect(await screen.findByText('The Matrix')).toBeInTheDocument();

      const runtimeEl = screen.getByText('2h 16m');
      expect(runtimeEl).toHaveClass('text-purple-200/80');
      expect(runtimeEl).not.toHaveClass('text-[#00E5FF]');

      const userRatingEl = screen.getByTitle('Your rating: 9.5');
      expect(userRatingEl).toHaveTextContent('9.5');
      expect(userRatingEl).toHaveClass('bg-[#9B6BFF]');

      const cardButton = screen.getByText('The Matrix').closest('button')!;
      fireEvent(cardButton, new MouseEvent('auxclick', { bubbles: true, cancelable: true, button: 1 }));
      expect(openSpy).toHaveBeenCalledWith('/title/the-matrix-1999-media-1', '_blank', 'noopener,noreferrer');

      const addButton = screen.getByRole('button', { name: 'Add to Weekend Picks' });
      expect(addButton.querySelector('svg')).toHaveClass('lucide-bookmark-plus');
      fireEvent.contextMenu(addButton);
      expect(onOpenWatchlistPicker).toHaveBeenCalledWith(catalogItem);

      fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'matrix' } });
      await waitFor(() => expect(searchCatalog).toHaveBeenCalled());
      expect(document.querySelector('.animate-spin')).toBeInTheDocument();
      expect(screen.getByRole('status')).toHaveClass('sr-only');
    } finally {
      openSpy.mockRestore();
    }
  });

  it('supports middle-click new tab and right-click + in CatalogSearchBar', async () => {
    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'matrix',
      tmdbIncluded: false,
      items: [catalogItem],
    });
    const mockApi = {
      browseCatalog: vi.fn().mockResolvedValue({ items: [], hasMore: false, nextOffset: null }),
      searchCatalog,
    } as unknown as ApiClient;
    const onOpenWatchlistPicker = vi.fn();
    const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null);

    try {
      render(
        <I18nProvider>
          <CatalogSearchBar
            isGuest={false}
            resolvingKey={null}
            selectedOwnedWatchlist={ownedWatchlist}
            onToggleInActiveWatchlist={vi.fn()}
            onOpenWatchlistPicker={onOpenWatchlistPicker}
            onSelectResult={vi.fn()}
            onOpenModal={vi.fn()}
            apiClient={mockApi}
          />
        </I18nProvider>,
      );

      const input = screen.getByRole('searchbox');
      fireEvent.focus(input);
      fireEvent.change(input, { target: { value: 'matrix' } });

      expect(await screen.findByText('The Matrix')).toBeInTheDocument();
      expect(screen.getByText('2h 16m')).toBeInTheDocument();
      expect(screen.getByTitle('Your rating: 9.5')).toHaveTextContent('9.5');

      const optionBtn = screen.getByRole('option');
      fireEvent(optionBtn, new MouseEvent('auxclick', { bubbles: true, cancelable: true, button: 1 }));
      expect(openSpy).toHaveBeenCalledWith('/title/the-matrix-1999-media-1', '_blank', 'noopener,noreferrer');

      fireEvent.contextMenu(screen.getByRole('button', { name: 'Add to Weekend Picks' }));
      expect(onOpenWatchlistPicker).toHaveBeenCalledWith(catalogItem);
    } finally {
      openSpy.mockRestore();
    }
  });

  it('opens new browser tab on middle-click for WatchlistRow, ProfileBar, and PickCard', () => {
    const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null);

    try {
      render(
        <I18nProvider>
          <WatchlistRow
            item={mediaItem}
            seen={false}
            onToggleSeen={vi.fn()}
            onOpenDetails={vi.fn()}
          />
          <ProfileBar
            username="nil"
            onOpenAccount={vi.fn()}
            onLogout={vi.fn()}
            lastGeneratedPrompt={lastSessionItem}
            recentSeen={[mediaItem]}
            onMarkLastSeen={vi.fn()}
            onDismissPrompt={vi.fn()}
            onOpenDetails={vi.fn()}
            stats={{ totalSeen: 1, seenInWatchlist: 1, watchlistTotal: 10, topGenre: 'Action' }}
          />
          <PickCard
            hasWatchlist={true}
            queryValid={true}
            candidates={[mediaItem]}
            candidateCount={1}
            loading={false}
            spinning={false}
            spinKey={0}
            reelWinner={null}
            picked={mediaItem}
            pickedIsSeen={false}
            spinHistory={[]}
            onPick={vi.fn()}
            onSpinComplete={vi.fn()}
            onSelectFromHistory={vi.fn()}
            onToggleSeen={vi.fn()}
            onOpenDetails={vi.fn()}
          />
        </I18nProvider>,
      );

      const matrixTitleBtns = screen.getAllByRole('button', { name: /The Matrix/i });
      fireEvent(matrixTitleBtns[0], new MouseEvent('auxclick', { bubbles: true, cancelable: true, button: 1 }));
      expect(openSpy).toHaveBeenNthCalledWith(1, '/title/the-matrix-1999-media-1', '_blank', 'noopener,noreferrer');

      const fightClubBtn = screen.getByRole('button', { name: /Fight Club/i });
      fireEvent(fightClubBtn, new MouseEvent('auxclick', { bubbles: true, cancelable: true, button: 1 }));
      expect(openSpy).toHaveBeenNthCalledWith(2, '/title/fight-club-1999-media-2', '_blank', 'noopener,noreferrer');

      const detailsBtn = screen.getByRole('button', { name: 'Details' });
      fireEvent(detailsBtn, new MouseEvent('auxclick', { bubbles: true, cancelable: true, button: 1 }));
      expect(openSpy).toHaveBeenNthCalledWith(3, '/title/the-matrix-1999-media-1', '_blank', 'noopener,noreferrer');
    } finally {
      openSpy.mockRestore();
    }
  });

  it('saves updated watchlists via WatchlistMembershipModal', async () => {
    const onSave = vi.fn().mockResolvedValue(['wl-1', 'wl-2']);
    const onClose = vi.fn();
    const secondList: WatchlistResponse = { ...ownedWatchlist, id: 'wl-2', name: 'Sci-Fi Vault' };

    render(
      <I18nProvider>
        <WatchlistMembershipModal
          title="The Matrix"
          mediaId="media-1"
          ownedWatchlists={[ownedWatchlist, secondList]}
          containingWatchlistIds={['wl-1']}
          onSave={onSave}
          onClose={onClose}
        />
      </I18nProvider>,
    );

    const sciFiCheckbox = screen.getByLabelText(/Sci-Fi Vault/i);
    expect(sciFiCheckbox).not.toBeChecked();
    fireEvent.click(sciFiCheckbox);
    expect(sciFiCheckbox).toBeChecked();

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Save lists' }));
    });

    expect(onSave).toHaveBeenCalledWith('media-1', 'The Matrix', ['wl-1'], ['wl-1', 'wl-2']);
    expect(onClose).toHaveBeenCalled();
  });

  it('calls onClearCatalogQuery when clearing Browse search and clears CatalogSearchBar via clearQueryNonce', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      type: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [catalogItem],
    });
    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'matrix',
      tmdbIncluded: false,
      hasMore: false,
      nextOffset: null,
      items: [catalogItem],
    });
    const mockApi = { browseCatalog, searchCatalog } as unknown as ApiClient;
    const onClearCatalogQuery = vi.fn();

    render(
      <I18nProvider>
        <CatalogSearchModal
          initialQuery="matrix"
          isGuest={false}
          resolvingKey={null}
          onClearCatalogQuery={onClearCatalogQuery}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const modalInput = screen.getByRole('searchbox');
    expect(modalInput).toHaveValue('matrix');
    fireEvent.click(screen.getByRole('button', { name: 'Clear search' }));
    expect(modalInput).toHaveValue('');
    expect(onClearCatalogQuery).toHaveBeenCalledTimes(1);

    fireEvent.change(modalInput, { target: { value: 'inception' } });
    fireEvent.change(modalInput, { target: { value: '' } });
    expect(onClearCatalogQuery).toHaveBeenCalledTimes(2);

    const { rerender } = render(
      <I18nProvider>
        <CatalogSearchBar
          isGuest={false}
          resolvingKey={null}
          onSelectResult={vi.fn()}
          onOpenModal={vi.fn()}
          clearQueryNonce={0}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const barSearchboxes = screen.getAllByRole('searchbox');
    const barInput = barSearchboxes[barSearchboxes.length - 1];
    fireEvent.change(barInput, { target: { value: 'matrix' } });
    expect(barInput).toHaveValue('matrix');

    rerender(
      <I18nProvider>
        <CatalogSearchBar
          isGuest={false}
          resolvingKey={null}
          onSelectResult={vi.fn()}
          onOpenModal={vi.fn()}
          clearQueryNonce={1}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );
    expect(barInput).toHaveValue('');
  });
});
