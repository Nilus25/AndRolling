import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n';
import { clearCreatorReviewCache } from '../../hooks/useFriends';
import type { MediaItemResponse, WatchlistResponse } from '../../types/api';
import { FriendsTab } from '../FriendsTab';
import { ShareWatchlistWithFriendsPanel } from '../ShareWatchlistWithFriendsPanel';
import { TitleViewerModal } from '../TitleViewerModal';
import { WatchlistMixerTab } from '../WatchlistMixerTab';
import { WatchlistTreeSelector } from '../WatchlistTreeSelector';

function makeWatchlist(overrides: Partial<WatchlistResponse> = {}): WatchlistResponse {
  return {
    id: 'w-1',
    name: 'My Picks',
    itemCount: 12,
    updatedAt: '2026-12-16T10:00:00Z',
    owned: true,
    ownerName: 'alice',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
    pinned: false,
    tags: [],
    tagLinks: [],
    directlyShared: false,
    directShareCount: 0,
    ...overrides,
  };
}

const SAMPLE_ITEM: MediaItemResponse = {
  id: 'm-1',
  imdbId: 'tt0133093',
  tmdbId: 603,
  title: 'The Matrix',
  originalTitle: 'The Matrix',
  director: 'Wachowski',
  releaseYear: 1999,
  rating: 8.7,
  runtimeMinutes: 136,
  numVotes: 2000000,
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt0133093/',
  genres: ['Sci-Fi'],
  overview: 'A computer hacker learns about the true nature of reality.',
};

describe('F-24 Friends, Direct Watchlist Sharing & Creator Reviews', () => {
  beforeEach(() => {
    clearCreatorReviewCache();
  });

  it('renders FriendsTab with code, add-by-identifier, incoming/outgoing requests, and unfriend confirm', async () => {
    const onSendRequest = vi.fn().mockResolvedValue({
      status: 'PENDING',
      userId: 'u-3',
      username: 'carol',
      createdAt: '2026-12-16T10:00:00Z',
      respondedAt: null,
    });
    const onAcceptRequest = vi.fn().mockResolvedValue(true);
    const onDeclineRequest = vi.fn().mockResolvedValue(true);
    const onRemoveFriend = vi.fn().mockResolvedValue(true);
    const onRegenerateCode = vi.fn().mockResolvedValue('WXYZ-9876');

    render(
      <I18nProvider>
        <FriendsTab
          friendCode="ABCD-EF23"
          friends={[{ userId: 'u-2', username: 'bob', since: '2026-12-10T10:00:00Z' }]}
          incomingRequests={[{ userId: 'u-4', username: 'dave', createdAt: '2026-12-16T09:00:00Z' }]}
          outgoingRequests={[{ userId: 'u-5', username: 'eve', createdAt: '2026-12-16T08:00:00Z' }]}
          loading={false}
          error={null}
          onSendRequest={onSendRequest}
          onAcceptRequest={onAcceptRequest}
          onDeclineRequest={onDeclineRequest}
          onRemoveFriend={onRemoveFriend}
          onRegenerateCode={onRegenerateCode}
        />
      </I18nProvider>,
    );

    expect(screen.getByTestId('my-friend-code')).toHaveTextContent('ABCD-EF23');

    fireEvent.change(screen.getByLabelText(/Exact username or friend code/i), {
      target: { value: 'carol' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Send request' }));
    await waitFor(() => expect(onSendRequest).toHaveBeenCalledWith('carol'));

    fireEvent.click(screen.getByRole('button', { name: 'Accept' }));
    await waitFor(() => expect(onAcceptRequest).toHaveBeenCalledWith('u-4'));

    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(onRemoveFriend).toHaveBeenCalledWith('u-5'));

    fireEvent.click(screen.getByRole('button', { name: 'Unfriend' }));
    expect(screen.getByText('Remove friend?')).toBeInTheDocument();
  });

  it('toggles direct shares in ShareWatchlistWithFriendsPanel and shows FRIENDS auto note', async () => {
    const shareWatchlistWithFriend = vi.fn().mockResolvedValue(undefined);
    const revokeWatchlistDirectShare = vi.fn().mockResolvedValue(undefined);
    const listWatchlistDirectShares = vi.fn().mockResolvedValue([
      { userId: 'u-2', username: 'bob', sharedAt: '2026-12-16T09:00:00Z' },
    ]);
    const apiClient = {
      listWatchlistDirectShares,
      shareWatchlistWithFriend,
      revokeWatchlistDirectShare,
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <ShareWatchlistWithFriendsPanel
          watchlist={makeWatchlist({ id: 'w-priv', visibility: 'FRIENDS' })}
          friends={[
            { userId: 'u-2', username: 'bob', since: '2026-12-10T10:00:00Z' },
            { userId: 'u-3', username: 'carol', since: '2026-12-11T10:00:00Z' },
          ]}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    expect(
      screen.getByText(/This list is set to friends visibility/i),
    ).toBeInTheDocument();

    await waitFor(() => expect(screen.getByText('bob')).toBeInTheDocument());

    fireEvent.click(screen.getByRole('button', { name: 'Share' }));
    await waitFor(() => expect(shareWatchlistWithFriend).toHaveBeenCalledWith('w-priv', 'u-3'));

    fireEvent.click(screen.getAllByRole('button', { name: 'Shared' })[0]);
    await waitFor(() => expect(revokeWatchlistDirectShare).toHaveBeenCalledWith('w-priv', 'u-2'));
  });

  it('separates Shared with me from Followed in WatchlistTreeSelector and WatchlistMixerTab', () => {
    const mine = makeWatchlist({ id: 'w-mine', name: 'Mine', owned: true });
    const sharedDirect = makeWatchlist({
      id: 'w-direct',
      name: 'Secret Friend List',
      owned: false,
      ownerName: 'bob',
      visibility: 'PRIVATE',
      directlyShared: true,
    });
    const sharedFriends = makeWatchlist({
      id: 'w-friends',
      name: 'Friday Queue',
      owned: false,
      ownerName: 'carol',
      visibility: 'FRIENDS',
    });
    const followedPublic = makeWatchlist({
      id: 'w-pub',
      name: 'Public Gems',
      owned: false,
      ownerName: 'dan',
      visibility: 'PUBLIC',
    });

    const { unmount } = render(
      <I18nProvider>
        <WatchlistTreeSelector
          watchlists={[mine, sharedDirect, sharedFriends, followedPublic]}
          publicWatchlists={[]}
          selectedWatchlistId="w-mine"
          onSelectWatchlist={vi.fn()}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));
    expect(screen.getByText('Shared with me')).toBeInTheDocument();
    expect(screen.getByText('Followed')).toBeInTheDocument();
    unmount();

    render(
      <I18nProvider>
        <WatchlistMixerTab
          mineLists={[mine]}
          sharedWithMeLists={[sharedDirect, sharedFriends]}
          subscribedLists={[followedPublic]}
          officialLists={[]}
          virtualLists={[]}
          selectedWatchlistId="w-mine"
          onApplyOperation={vi.fn()}
        />
      </I18nProvider>,
    );

    const sourceASelect = screen.getByRole('combobox');
    expect(sourceASelect.querySelector('optgroup[label="Shared with me"]')).not.toBeNull();
  });

  it('displays the watchlist creator review card in TitleViewerModal for accessible non-owned lists', async () => {
    const apiClient = {
      getMediaDetails: vi.fn().mockResolvedValue({
        item: SAMPLE_ITEM,
        franchise: null,
        cast: [],
        crew: [],
        studios: [],
        availability: null,
        tags: [],
        awardsText: null,
        tagline: null,
        trailerKey: null,
        userState: null,
      }),
      getWatchlistCreatorReview: vi.fn().mockResolvedValue({
        creatorName: 'bob',
        rating: 9.4,
        reviewText: 'Essential midnight sci-fi rewatch.',
        watchedAt: '2026-12-01',
        updatedAt: '2026-12-01T20:00:00Z',
      }),
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <TitleViewerModal
          item={SAMPLE_ITEM}
          seen={false}
          inProgress={false}
          isGuest
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          contextWatchlist={makeWatchlist({
            id: 'w-bob-pub',
            name: 'Bob Public',
            owned: false,
            ownerName: 'bob',
            visibility: 'PUBLIC',
            official: false,
          })}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(screen.getByTestId('creator-review-card')).toBeInTheDocument();
    });
    expect(screen.getByText('Note from bob')).toBeInTheDocument();
    expect(screen.getByText('9.4')).toBeInTheDocument();
    expect(screen.getByText('Essential midnight sci-fi rewatch.')).toBeInTheDocument();
  });
});
