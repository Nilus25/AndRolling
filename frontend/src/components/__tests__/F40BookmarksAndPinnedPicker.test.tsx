import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import type { ApiClient } from '../../api/client';
import { clearCatalogBrowseCache } from '../../hooks/useCatalogSearch';
import { clearMediaDetailsCache } from '../../hooks/useMediaDetails';
import { I18nProvider } from '../../i18n';
import type {
  CatalogSearchItemResponse,
  MediaDetailsResponse,
  MediaItemResponse,
  WatchlistResponse,
} from '../../types/api';
import { CatalogSearchBar } from '../CatalogSearchBar';
import { CatalogSearchModal } from '../CatalogSearchModal';
import { PickCard } from '../PickCard';
import { TitleViewerModal } from '../TitleViewerModal';
import { WatchlistBrowser } from '../WatchlistBrowser';
import { WatchlistMembershipPicker } from '../WatchlistMembershipPicker';
import { WatchlistRow } from '../WatchlistRow';

const SAMPLE_ITEM: MediaItemResponse = {
  id: '22222222-2222-2222-2222-222222222222',
  imdbId: 'tt1856101',
  tmdbId: 335984,
  title: 'Blade Runner 2049',
  originalTitle: null,
  director: 'Denis Villeneuve',
  releaseYear: 2017,
  rating: 8.0,
  runtimeMinutes: 164,
  numVotes: 680000,
  imdbRating: 8.0,
  imdbVotes: 680000,
  tmdbRating: 7.6,
  tmdbVotes: 13500,
  rtCriticScore: 88,
  metacriticScore: 81,
  appRating: 8.5,
  appRatingCount: 4,
  posterPath: '/gajva2L0rPYkEWjzgFlBXCAVBE5.jpg',
  backdropPath: '/ilRyazdMJwN05exqhwK4tMKBYZs.jpg',
  originCountry: 'US',
  rated: 'R',
  overview: 'A young blade runner discovers a long-buried secret.',
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt1856101/',
  genres: ['Sci-Fi', 'Drama'],
};

const SAMPLE_DETAILS: MediaDetailsResponse = {
  item: SAMPLE_ITEM,
  tagline: 'More human than human.',
  trailerYoutubeKey: 'gCcx85zbxz4',
  popularity: 95.4,
  awardsText: 'Won 2 Oscars.',
  seriesRun: null,
  franchise: null,
  cast: [],
  crew: [],
  studios: [],
  availability: null,
  userState: {
    seen: false,
    inProgress: false,
    userRating: null,
    lastWatchedAt: null,
    containingWatchlistIds: [],
  },
};

const SAMPLE_SEARCH_ITEM: CatalogSearchItemResponse = {
  mediaId: SAMPLE_ITEM.id,
  tmdbId: 335984,
  mediaType: 'Movie',
  title: 'Blade Runner 2049',
  originalTitle: null,
  releaseYear: 2017,
  runtimeMinutes: 164,
  posterPath: '/gajva2L0rPYkEWjzgFlBXCAVBE5.jpg',
  rating: 8.0,
  tmdbRating: 7.6,
  imdbRating: 8.0,
  appRating: 8.5,
  appRatingCount: 4,
  popularity: 95.4,
  overview: 'A young blade runner discovers a long-buried secret.',
  genres: ['Sci-Fi'],
  inLocalCatalog: true,
  inOwnedWatchlistIds: [],
};

function makeWatchlist(
  id: string,
  name: string,
  overrides: Partial<WatchlistResponse> = {},
): WatchlistResponse {
  return {
    id,
    name,
    itemCount: 5,
    updatedAt: '2026-01-01T00:00:00Z',
    owned: true,
    ownerName: 'nil',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
    pinned: false,
    ...overrides,
  };
}

describe('F-40: Always-Visible Bookmark ("Save to watchlists") & Pinned-First Picker', () => {
  beforeEach(() => {
    clearMediaDetailsCache();
    clearCatalogBrowseCache();
    vi.restoreAllMocks();
  });

  it('orders pinned watchlists first while preserving relative order and marks pinned rows', () => {
    const ownedWatchlists: WatchlistResponse[] = [
      makeWatchlist('wl-u1', 'Unpinned Alpha', { pinned: false }),
      makeWatchlist('wl-p1', 'Pinned First', { pinned: true }),
      makeWatchlist('wl-u2', 'Unpinned Beta', { pinned: false }),
      makeWatchlist('wl-p2', 'Pinned Second', { pinned: true }),
    ];

    render(
      <I18nProvider>
        <WatchlistMembershipPicker
          title="Blade Runner 2049"
          mediaId={SAMPLE_ITEM.id}
          ownedWatchlists={ownedWatchlists}
          containingWatchlistIds={['wl-p2']}
          draftWatchlistIds={['wl-p2']}
          onDraftChange={vi.fn()}
          onSave={vi.fn().mockResolvedValue(['wl-p2'])}
          onClose={vi.fn()}
        />
      </I18nProvider>,
    );

    const checkboxes = screen.getAllByRole('checkbox');
    const labels = checkboxes.map((cb) => cb.closest('label')?.textContent ?? '');
    expect(labels[0]).toContain('Pinned First');
    expect(labels[1]).toContain('Pinned Second');
    expect(labels[2]).toContain('Unpinned Alpha');
    expect(labels[3]).toContain('Unpinned Beta');

    expect(screen.getAllByTitle('Pinned')).toHaveLength(2);
    expect(screen.getAllByText('In list')).toHaveLength(1);
    const savedRowLabel = checkboxes[1].closest('label');
    expect(savedRowLabel).toHaveClass('bg-[#00E5FF]/10');
    expect(savedRowLabel?.textContent).toContain('In list');
    expect(checkboxes[1]).toBeChecked();
    expect(checkboxes[1]).toBeDisabled();
    expect(checkboxes[0]).not.toBeDisabled();
  });

  it('keeps TitleViewerModal top-right hero bookmark visible when selectedOwnedWatchlist is null and hides it for guests', async () => {
    const getDetailsSpy = vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...SAMPLE_DETAILS,
      userState: {
        seen: false,
        inProgress: false,
        userRating: null,
        lastWatchedAt: null,
        containingWatchlistIds: [],
      },
    });

    const onSaveWatchlistMembership = vi.fn().mockResolvedValue(['wl-1']);

    const { rerender } = render(
      <I18nProvider>
        <TitleViewerModal
          item={SAMPLE_ITEM}
          seen={false}
          inProgress={false}
          isGuest={false}
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          ownedWatchlists={[makeWatchlist('wl-1', 'Favorites', { pinned: true })]}
          selectedOwnedWatchlist={null}
          onSaveWatchlistMembership={onSaveWatchlistMembership}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(getDetailsSpy).toHaveBeenCalled();
    });

    const heroBookmarkButtons = screen.getAllByRole('button', { name: 'Save to watchlists' });
    expect(heroBookmarkButtons.length).toBeGreaterThanOrEqual(2);
    const topRightBookmark = heroBookmarkButtons[0];
    expect(topRightBookmark).toHaveClass('top-3', 'right-3', 'bg-[#090118]/90');
    expect(topRightBookmark).not.toHaveClass('bg-[#00E5FF]');

    fireEvent.click(topRightBookmark);
    expect(await screen.findByText('Your watchlists')).toBeInTheDocument();

    clearMediaDetailsCache();
    getDetailsSpy.mockResolvedValueOnce({
      ...SAMPLE_DETAILS,
      userState: {
        seen: false,
        inProgress: false,
        userRating: null,
        lastWatchedAt: null,
        containingWatchlistIds: ['wl-1'],
      },
    });

    rerender(
      <I18nProvider>
        <TitleViewerModal
          item={{ ...SAMPLE_ITEM, id: '33333333-3333-3333-3333-333333333333' }}
          seen={false}
          inProgress={false}
          isGuest={false}
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          ownedWatchlists={[makeWatchlist('wl-1', 'Favorites', { pinned: true })]}
          selectedOwnedWatchlist={null}
          onSaveWatchlistMembership={onSaveWatchlistMembership}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      const updatedTopRight = screen.getAllByRole('button', { name: 'Save to watchlists' })[0];
      expect(updatedTopRight).toHaveClass('border-purple-400/50', 'text-purple-200');
      expect(updatedTopRight).not.toHaveClass('bg-[#00E5FF]', 'border-[#00E5FF]/75');
      expect(updatedTopRight.querySelector('svg.lucide-bookmark-plus')).not.toBeNull();
    });

    rerender(
      <I18nProvider>
        <TitleViewerModal
          item={SAMPLE_ITEM}
          seen={false}
          inProgress={false}
          isGuest
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          ownedWatchlists={[makeWatchlist('wl-1', 'Favorites', { pinned: true })]}
          selectedOwnedWatchlist={null}
          onSaveWatchlistMembership={onSaveWatchlistMembership}
        />
      </I18nProvider>,
    );

    expect(screen.queryByRole('button', { name: 'Save to watchlists' })).not.toBeInTheDocument();
  });

  it('keeps CatalogSearchBar bookmark visible when selectedOwnedWatchlist is null, closes dropdown on click, and hides for guests', async () => {
    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'blade',
      tmdbIncluded: false,
      items: [SAMPLE_SEARCH_ITEM],
    });
    const mockApi = {
      browseCatalog: vi.fn().mockResolvedValue({ items: [], hasMore: false, nextOffset: null }),
      searchCatalog,
    } as unknown as ApiClient;
    const onOpenWatchlistPicker = vi.fn();

    const { rerender } = render(
      <I18nProvider>
        <CatalogSearchBar
          isGuest={false}
          resolvingKey={null}
          selectedOwnedWatchlist={null}
          onOpenWatchlistPicker={onOpenWatchlistPicker}
          onSelectResult={vi.fn()}
          onOpenModal={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const searchInput = screen.getByRole('searchbox');
    fireEvent.focus(searchInput);
    fireEvent.change(searchInput, { target: { value: 'blade' } });

    const saveButton = await screen.findByRole('button', { name: 'Save to watchlists' });
    expect(screen.getByRole('listbox')).toBeInTheDocument();

    fireEvent.click(saveButton);
    expect(onOpenWatchlistPicker).toHaveBeenCalledWith(SAMPLE_SEARCH_ITEM);
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();

    rerender(
      <I18nProvider>
        <CatalogSearchBar
          isGuest
          resolvingKey={null}
          selectedOwnedWatchlist={null}
          onOpenWatchlistPicker={onOpenWatchlistPicker}
          onSelectResult={vi.fn()}
          onOpenModal={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    fireEvent.focus(screen.getByRole('searchbox'));
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'blade' } });
    await screen.findByRole('option', { name: /Blade Runner 2049/i });
    expect(screen.queryByRole('button', { name: 'Save to watchlists' })).not.toBeInTheDocument();
  });

  it('keeps CatalogSearchModal bookmark visible when selectedOwnedWatchlist is null across Catalog and Browse watchlist tabs', async () => {
    const browseCatalog = vi.fn().mockResolvedValue({
      typeFilter: 'all',
      offset: 0,
      limit: 24,
      hasMore: false,
      nextOffset: null,
      items: [SAMPLE_SEARCH_ITEM],
    });
    const getWatchlistItems = vi.fn().mockResolvedValue({
      items: [{ item: SAMPLE_ITEM, seen: false, inProgress: false }],
      totalItems: 1,
      hasMore: false,
    });
    const mockApi = {
      browseCatalog,
      searchCatalog: vi.fn(),
      getWatchlistItems,
    } as unknown as ApiClient;
    const onOpenWatchlistPicker = vi.fn();
    const officialList = makeWatchlist('wl-official', 'Official Picks', {
      owned: false,
      official: true,
      visibility: 'PUBLIC',
    });

    const { rerender } = render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          selectedWatchlistId={officialList.id}
          selectedOwnedWatchlist={null}
          publicWatchlists={[officialList]}
          onOpenWatchlistPicker={onOpenWatchlistPicker}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const catalogSaveBtn = await screen.findByRole('button', { name: 'Save to watchlists' });
    fireEvent.click(catalogSaveBtn);
    expect(onOpenWatchlistPicker).toHaveBeenCalledWith(SAMPLE_SEARCH_ITEM);

    fireEvent.click(screen.getByRole('tab', { name: /Browse watchlist/i }));
    await waitFor(() => {
      expect(getWatchlistItems).toHaveBeenCalled();
    });

    const watchlistSaveBtn = await screen.findByRole('button', { name: 'Save to watchlists' });
    fireEvent.click(watchlistSaveBtn);
    expect(onOpenWatchlistPicker).toHaveBeenLastCalledWith(
      expect.objectContaining({ mediaId: SAMPLE_ITEM.id }),
      { resolveMembership: true },
    );

    rerender(
      <I18nProvider>
        <CatalogSearchModal
          isGuest
          resolvingKey={null}
          selectedWatchlistId={officialList.id}
          selectedOwnedWatchlist={null}
          publicWatchlists={[officialList]}
          onOpenWatchlistPicker={onOpenWatchlistPicker}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(screen.queryByRole('button', { name: 'Save to watchlists' })).not.toBeInTheDocument();
    });
  });

  it('renders neutral BookmarkPlus on read-only WatchlistRow / WatchlistBrowser with stopPropagation and hides it in Guest Mode', () => {
    const onBookmarkItem = vi.fn();
    const onOpenDetails = vi.fn();

    const { rerender } = render(
      <I18nProvider>
        <WatchlistRow
          item={SAMPLE_ITEM}
          seen={false}
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
          onBookmarkItem={onBookmarkItem}
        />
      </I18nProvider>,
    );

    const bookmarkBtn = screen.getByRole('button', {
      name: 'Save to watchlists: Blade Runner 2049',
    });
    fireEvent.click(bookmarkBtn);
    expect(onBookmarkItem).toHaveBeenCalledWith(SAMPLE_ITEM);
    expect(onOpenDetails).not.toHaveBeenCalled();

    rerender(
      <I18nProvider>
        <WatchlistBrowser
          listTitle="Official Picks"
          items={[{ item: SAMPLE_ITEM, seen: false }]}
          totalItems={1}
          hasMore={false}
          loading={false}
          loadingMore={false}
          sortBy="ADDED_AT"
          sortDir="DESC"
          quickSearch=""
          listResetKey="official"
          isGuest={false}
          onQuickSearchChange={vi.fn()}
          onChangeSort={vi.fn()}
          onLoadMore={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
          onBookmarkItem={onBookmarkItem}
        />
      </I18nProvider>,
    );

    expect(
      screen.getByRole('button', { name: 'Save to watchlists: Blade Runner 2049' }),
    ).toBeInTheDocument();

    rerender(
      <I18nProvider>
        <WatchlistBrowser
          listTitle="Official Picks"
          items={[{ item: SAMPLE_ITEM, seen: false, inOwnedWatchlistIds: ['wl-1'] }]}
          totalItems={1}
          hasMore={false}
          loading={false}
          loadingMore={false}
          sortBy="ADDED_AT"
          sortDir="DESC"
          quickSearch=""
          listResetKey="official"
          isGuest={false}
          onQuickSearchChange={vi.fn()}
          onChangeSort={vi.fn()}
          onLoadMore={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
          onBookmarkItem={onBookmarkItem}
        />
      </I18nProvider>,
    );

    const savedRowBtn = screen.getByRole('button', {
      name: 'Save to watchlists: Blade Runner 2049',
    });
    expect(savedRowBtn).toHaveClass('border-[#FF7A00]/40', 'bg-[#090118]');
    expect(savedRowBtn).not.toHaveClass('bg-[#00E5FF]', 'border-[#00E5FF]/65');
    expect(savedRowBtn.querySelector('svg.lucide-bookmark-plus')).not.toBeNull();

    rerender(
      <I18nProvider>
        <WatchlistRow
          item={SAMPLE_ITEM}
          seen={false}
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
          onRemoveItem={vi.fn()}
        />
      </I18nProvider>,
    );

    const removeBtn = screen.getByRole('button', {
      name: 'Remove from watchlist: Blade Runner 2049',
    });
    expect(removeBtn.querySelector('svg.lucide-bookmark-minus')).not.toBeNull();

    rerender(
      <I18nProvider>
        <WatchlistRow
          item={SAMPLE_ITEM}
          seen={false}
          isGuest
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
          onBookmarkItem={onBookmarkItem}
        />
      </I18nProvider>,
    );

    expect(
      screen.queryByRole('button', { name: 'Save to watchlists: Blade Runner 2049' }),
    ).not.toBeInTheDocument();
  });

  it('highlights PickCard BookmarkPlus mark in cyan when winner is already in an owned watchlist', async () => {
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...SAMPLE_DETAILS,
      userState: {
        seen: false,
        inProgress: false,
        userRating: null,
        lastWatchedAt: null,
        containingWatchlistIds: ['wl-1'],
      },
    });
    const onSaveToWatchlists = vi.fn();

    render(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          isGuest={false}
          candidates={[SAMPLE_ITEM]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={1}
          reelWinner={null}
          picked={SAMPLE_ITEM}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenDetails={vi.fn()}
          onSaveToWatchlists={onSaveToWatchlists}
        />
      </I18nProvider>,
    );

    const saveBtn = await screen.findByRole('button', { name: 'Save to watchlists' });
    await waitFor(() => {
      expect(saveBtn).toHaveClass('border-purple-400/60', 'bg-[#14062B]', 'text-purple-100');
      expect(saveBtn).not.toHaveClass('bg-[#00E5FF]', 'border-[#00E5FF]/75');
      expect(saveBtn.querySelector('svg.lucide-bookmark-plus')).not.toBeNull();
    });
  });

  it('shows BookmarkCheck at rest and BookmarkMinus on hover/focus when active owned watchlist contains the title', async () => {
    const ownedList = makeWatchlist('wl-1', 'My Sci-Fi');
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...SAMPLE_DETAILS,
      userState: {
        seen: false,
        inProgress: false,
        userRating: null,
        lastWatchedAt: null,
        containingWatchlistIds: ['wl-1'],
      },
    });

    render(
      <I18nProvider>
        <TitleViewerModal
          item={SAMPLE_ITEM}
          seen={false}
          inProgress={false}
          isGuest={false}
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          ownedWatchlists={[ownedList]}
          selectedOwnedWatchlist={ownedList}
          onToggleInActiveWatchlist={vi.fn().mockResolvedValue(true)}
          onSaveWatchlistMembership={vi.fn().mockResolvedValue([])}
        />
      </I18nProvider>,
    );

    const activeBtn = await screen.findByRole('button', { name: 'Remove from My Sci-Fi' });
    expect(activeBtn.querySelector('svg.lucide-bookmark-check')).not.toBeNull();
    expect(activeBtn.querySelector('svg.lucide-bookmark-minus')).not.toBeNull();

    const searchCatalog = vi.fn().mockResolvedValue({
      query: 'blade',
      tmdbIncluded: false,
      items: [{ ...SAMPLE_SEARCH_ITEM, inOwnedWatchlistIds: ['wl-1'] }],
    });
    const mockApi = {
      browseCatalog: vi.fn().mockResolvedValue({ items: [], hasMore: false, nextOffset: null }),
      searchCatalog,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <CatalogSearchBar
          isGuest={false}
          resolvingKey={null}
          selectedOwnedWatchlist={ownedList}
          onToggleInActiveWatchlist={vi.fn().mockResolvedValue(SAMPLE_SEARCH_ITEM)}
          onSelectResult={vi.fn()}
          onOpenModal={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    const searchInput = screen.getByRole('searchbox');
    fireEvent.focus(searchInput);
    fireEvent.change(searchInput, { target: { value: 'blade' } });
    const barActiveBtn = await screen.findByRole('button', { name: 'Remove from My Sci-Fi' });
    expect(barActiveBtn).toHaveClass('border-[#FF7A00]', 'bg-[#FF7A00]', 'text-[#090118]');
    expect(barActiveBtn).not.toHaveClass('border-[#00E5FF]/75', 'text-[#00E5FF]');
    expect(barActiveBtn.querySelector('svg.lucide-bookmark-check')).not.toBeNull();
    expect(barActiveBtn.querySelector('svg.lucide-bookmark-minus')).not.toBeNull();

    const browseModalApi = {
      browseCatalog: vi.fn().mockResolvedValue({
        typeFilter: 'all',
        offset: 0,
        limit: 24,
        hasMore: false,
        nextOffset: null,
        items: [{ ...SAMPLE_SEARCH_ITEM, director: 'Denis Villeneuve', inOwnedWatchlistIds: ['wl-1'] }],
      }),
      searchCatalog: vi.fn(),
      getWatchlistItems: vi.fn().mockResolvedValue({
        items: [{ item: SAMPLE_ITEM, seen: false, inProgress: false, inOwnedWatchlistIds: ['wl-1'] }],
        totalItems: 1,
        hasMore: false,
      }),
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          watchlists={[ownedList]}
          selectedWatchlistId={ownedList.id}
          selectedOwnedWatchlist={ownedList}
          onToggleInActiveWatchlist={vi.fn().mockResolvedValue(SAMPLE_SEARCH_ITEM)}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={browseModalApi}
        />
      </I18nProvider>,
    );

    const catalogActiveBtns = await screen.findAllByRole('button', { name: 'Remove from My Sci-Fi' });
    const modalCatalogActiveBtn = catalogActiveBtns[catalogActiveBtns.length - 1];
    expect(modalCatalogActiveBtn).toHaveClass('border-[#FF7A00]', 'bg-[#FF7A00]', 'text-[#090118]');
    expect(modalCatalogActiveBtn).not.toHaveClass('border-[#00E5FF]/75', 'text-[#00E5FF]');
  });

  it('uses batch inOwnedWatchlistIds in CatalogSearchModal Browse watchlist tab without extra membership lookup', async () => {
    const getWatchlistItems = vi.fn().mockResolvedValue({
      items: [{ item: SAMPLE_ITEM, seen: false, inProgress: false, inOwnedWatchlistIds: ['wl-owned'] }],
      totalItems: 1,
      hasMore: false,
    });
    const mockApi = {
      browseCatalog: vi.fn().mockResolvedValue({ items: [], hasMore: false, nextOffset: null }),
      searchCatalog: vi.fn(),
      getWatchlistItems,
    } as unknown as ApiClient;
    const onOpenWatchlistPicker = vi.fn();
    const officialList = makeWatchlist('wl-official', 'Official Picks', {
      owned: false,
      official: true,
      visibility: 'PUBLIC',
    });

    render(
      <I18nProvider>
        <CatalogSearchModal
          isGuest={false}
          resolvingKey={null}
          selectedWatchlistId={officialList.id}
          selectedOwnedWatchlist={null}
          publicWatchlists={[officialList]}
          onOpenWatchlistPicker={onOpenWatchlistPicker}
          onSelectResult={vi.fn()}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('tab', { name: /Browse watchlist/i }));
    const saveBtn = await screen.findByRole('button', { name: 'Save to watchlists' });
    expect(saveBtn).toHaveClass('border-purple-400/45', 'bg-[#14062B]', 'text-purple-200');
    expect(saveBtn).not.toHaveClass('bg-[#FF7A00]', 'bg-[#00E5FF]', 'border-[#00E5FF]/70');
    expect(saveBtn.querySelector('svg.lucide-bookmark-plus')).not.toBeNull();

    fireEvent.click(saveBtn);
    expect(onOpenWatchlistPicker).toHaveBeenCalledWith(
      expect.objectContaining({ mediaId: SAMPLE_ITEM.id, inOwnedWatchlistIds: ['wl-owned'] }),
    );
  });

  it('renders BookmarkPlus in PickCard .ticket-perforation for signed-in users and hides it for guests', async () => {
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue(SAMPLE_DETAILS);
    const onSaveToWatchlists = vi.fn();

    const { rerender } = render(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          isGuest={false}
          candidates={[SAMPLE_ITEM]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={1}
          reelWinner={null}
          picked={SAMPLE_ITEM}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenDetails={vi.fn()}
          onSaveToWatchlists={onSaveToWatchlists}
        />
      </I18nProvider>,
    );

    const saveBtn = await screen.findByRole('button', { name: 'Save to watchlists' });
    expect(saveBtn.closest('.ticket-perforation')).not.toBeNull();

    await act(async () => {
      fireEvent.click(saveBtn);
    });
    expect(onSaveToWatchlists).toHaveBeenCalledWith(SAMPLE_ITEM);

    rerender(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          isGuest
          candidates={[SAMPLE_ITEM]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={1}
          reelWinner={null}
          picked={SAMPLE_ITEM}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenDetails={vi.fn()}
          onSaveToWatchlists={onSaveToWatchlists}
        />
      </I18nProvider>,
    );

    expect(screen.queryByRole('button', { name: 'Save to watchlists' })).not.toBeInTheDocument();
  });
});
