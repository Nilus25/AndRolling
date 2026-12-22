import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n';
import type {
  FilterMetadata,
  FilterState,
  FriendSummaryResponse,
  VirtualWatchlistResponse,
  WatchlistResponse,
} from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';
import { FilterControls } from '../FilterPanel';
import { ShareWatchlistWithFriendsPanel } from '../ShareWatchlistWithFriendsPanel';
import { WatchlistBrowser } from '../WatchlistBrowser';
import { WatchlistMixerTab } from '../WatchlistMixerTab';

const STATIC_MINE: WatchlistResponse[] = [
  {
    id: 'w-1',
    name: 'Weekend Watch',
    itemCount: 5,
    updatedAt: '2026-12-20T00:00:00Z',
    owned: true,
    ownerName: 'You',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
    liveLinked: false,
  },
  {
    id: 'w-2',
    name: 'Sci-Fi Vault',
    itemCount: 4,
    updatedAt: '2026-12-20T00:00:00Z',
    owned: true,
    ownerName: 'You',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
    liveLinked: false,
  },
  {
    id: 'w-live-1',
    name: 'Existing Live',
    itemCount: 9,
    updatedAt: '2026-12-20T00:00:00Z',
    owned: true,
    ownerName: 'You',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
    liveLinked: true,
    liveOperator: 'UNION',
    liveSources: [
      { kind: 'PERSISTED', id: 'w-1', label: 'Weekend Watch', ownerName: 'You', available: true },
      { kind: 'PERSISTED', id: 'w-2', label: 'Sci-Fi Vault', ownerName: 'You', available: true },
    ],
  },
];

const OFFICIAL: WatchlistResponse[] = [
  {
    id: 'w-off-1',
    name: 'All-Timer Movies',
    itemCount: 50,
    updatedAt: '2026-12-20T00:00:00Z',
    owned: false,
    ownerName: 'AndRolling',
    visibility: 'PUBLIC',
    shareCode: null,
    official: true,
  },
];

const VIRTUAL: VirtualWatchlistResponse[] = [
  { id: 'virtual:SEEN', kind: 'SEEN', itemCount: 12 },
];

const METADATA: FilterMetadata = {
  genres: ['Sci-Fi', 'Drama'],
  mediaTypes: ['Movie'],
  minYear: 1920,
  originCountries: ['US'],
  originalLanguages: ['en'],
  certifications: ['PG-13'],
  seriesStatuses: ['Ended'],
};

describe('F-42 Live-Linked Watchlists and Cross-List Filters UI', () => {
  it('supports creating a multi-source live-linked watchlist in WatchlistMixerTab and excludes live lists from live sources', async () => {
    const onCreateLiveWatchlist = vi.fn().mockResolvedValue({
      ...STATIC_MINE[2],
      id: 'w-live-created',
      name: 'All Combined',
    });
    const onAppliedClose = vi.fn();

    render(
      <I18nProvider>
        <WatchlistMixerTab
          mineLists={STATIC_MINE}
          subscribedLists={[]}
          officialLists={OFFICIAL}
          virtualLists={VIRTUAL}
          selectedWatchlistId="w-1"
          onApplyOperation={vi.fn()}
          onCreateLiveWatchlist={onCreateLiveWatchlist}
          onAppliedClose={onAppliedClose}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('radio', { name: 'Union (A ∪ B)' }));
    fireEvent.click(screen.getByRole('button', { name: 'Live-linked list' }));

    const selectA = screen.getByLabelText('Source list A') as HTMLSelectElement;
    expect(Array.from(selectA.options).some((o) => o.value === 'w-live-1')).toBe(false);

    fireEvent.click(screen.getByRole('button', { name: 'Add source' }));
    const select3 = screen.getByLabelText('Source 3') as HTMLSelectElement;
    fireEvent.change(select3, { target: { value: 'virtual:SEEN' } });

    expect(
      screen.getByText('Linking a personal virtual list keeps this live list private.'),
    ).toBeInTheDocument();

    fireEvent.change(screen.getByPlaceholderText('New watchlist name...'), {
      target: { value: 'All Combined' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Create live list' }));

    await waitFor(() => expect(onCreateLiveWatchlist).toHaveBeenCalledTimes(1));
    expect(onCreateLiveWatchlist).toHaveBeenCalledWith({
      name: 'All Combined',
      operator: 'UNION',
      sources: ['w-1', 'w-2', 'virtual:SEEN'],
    });
    expect(onAppliedClose).toHaveBeenCalledTimes(1);
  });

  it('renders Live badge and non-leaking unavailable-source warning banner in WatchlistBrowser', () => {
    render(
      <I18nProvider>
        <WatchlistBrowser
          listTitle="Shared Common"
          listOwner="You"
          liveLinked={true}
          liveOperator="INTERSECTION"
          unavailableSourceCount={2}
          items={[]}
          totalItems={0}
          hasMore={false}
          loading={false}
          loadingMore={false}
          sortBy="DEFAULT"
          sortDir="DESC"
          quickSearch=""
          listResetKey="k"
          onQuickSearchChange={vi.fn()}
          onChangeSort={vi.fn()}
          onLoadMore={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(screen.getByText('Live')).toBeInTheDocument();
    expect(screen.getByText('2 linked sources are no longer accessible.')).toBeInTheDocument();
  });

  it('hides Editor share role for live-linked watchlists in ShareWatchlistWithFriendsPanel', async () => {
    const friends: FriendSummaryResponse[] = [
      { userId: 'u-bob', username: 'Bob', since: '2026-12-01T00:00:00Z' },
    ];
    const apiMock = {
      listWatchlistDirectShares: vi.fn().mockResolvedValue([]),
      shareWatchlistWithFriend: vi.fn().mockResolvedValue(undefined),
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <ShareWatchlistWithFriendsPanel
          watchlist={STATIC_MINE[2]}
          friends={friends}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    await waitFor(() => expect(screen.getByText('Bob')).toBeInTheDocument());
    expect(screen.getByRole('button', { name: 'Off' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Viewer' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Editor' })).not.toBeInTheDocument();
  });

  it('renders Also in list and Exclude list chips in FilterControls and hides virtual lists in Guest Mode', () => {
    const updates: FilterState[] = [];
    const availableWatchlists = [
      { id: 'w-1', name: 'Weekend Watch', ownerName: 'You' },
      { id: 'w-off-1', name: 'All-Timer Movies', ownerName: 'AndRolling' },
    ];

    const { rerender } = render(
      <I18nProvider>
        <FilterControls
          metadata={METADATA}
          filter={EMPTY_FILTER}
          flavor="NETFLIX_AND_CHILL"
          isGuest={false}
          availableWatchlists={availableWatchlists}
          onChange={(next) => updates.push(next)}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: /Catalog & metadata/i }));
    expect(screen.getByText('Also in list')).toBeInTheDocument();
    expect(screen.getByText('Exclude list')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: 'Watched' })).toHaveLength(2);

    const weekendButtons = screen.getAllByRole('button', { name: 'Weekend Watch' });
    fireEvent.click(weekendButtons[0]);
    expect(updates[0].includeLists).toEqual(['w-1']);

    rerender(
      <I18nProvider>
        <FilterControls
          metadata={METADATA}
          filter={{ ...EMPTY_FILTER, includeLists: ['w-1'] }}
          flavor="NETFLIX_AND_CHILL"
          isGuest={false}
          availableWatchlists={availableWatchlists}
          onChange={(next) => updates.push(next)}
        />
      </I18nProvider>,
    );
    fireEvent.click(screen.getAllByRole('button', { name: 'Weekend Watch' })[1]);
    expect(updates[1].includeLists).toEqual([]);
    expect(updates[1].excludeLists).toEqual(['w-1']);

    rerender(
      <I18nProvider>
        <FilterControls
          metadata={METADATA}
          filter={EMPTY_FILTER}
          flavor="NETFLIX_AND_CHILL"
          isGuest={true}
          availableWatchlists={availableWatchlists}
          onChange={vi.fn()}
        />
      </I18nProvider>,
    );
    expect(screen.queryByRole('button', { name: 'Watched' })).not.toBeInTheDocument();
  });
});
