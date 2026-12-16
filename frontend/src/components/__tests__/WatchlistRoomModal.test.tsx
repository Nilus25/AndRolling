import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { clearWatchlistRoomCache } from '../../hooks/useWatchlistRoom';
import { I18nProvider } from '../../i18n';
import type {
  AdminRoomModerationResponse,
  MediaItemResponse,
  WatchlistResponse,
  WatchlistRoomResponse,
} from '../../types/api';
import { AdminRoomModerationPanel } from '../AdminRoomModerationPanel';
import { WatchlistBrowser } from '../WatchlistBrowser';
import { WatchlistRoomModal } from '../WatchlistRoomModal';

const DUNE_MEDIA: MediaItemResponse = {
  id: 'm-dune',
  imdbId: 'tt1160419',
  tmdbId: 438631,
  title: 'Dune',
  originalTitle: 'Dune',
  director: 'Denis Villeneuve',
  releaseYear: 2021,
  rating: 8.0,
  runtimeMinutes: 155,
  numVotes: 900000,
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt1160419/',
  genres: ['Sci-Fi'],
  posterPath: '/dune.jpg',
};

function makeWatchlist(overrides: Partial<WatchlistResponse> = {}): WatchlistResponse {
  return {
    id: 'w-room-1',
    name: 'Sci-Fi Club',
    itemCount: 8,
    updatedAt: '2026-12-16T10:00:00Z',
    owned: true,
    ownerName: 'alice',
    visibility: 'PUBLIC',
    shareCode: 'SCIFI',
    official: false,
    pinned: false,
    tags: [],
    tagLinks: [],
    roomsEnabled: true,
    pendingSuggestionCount: 1,
    ...overrides,
  };
}

function makeRoomResponse(overrides: Partial<WatchlistRoomResponse> = {}): WatchlistRoomResponse {
  return {
    watchlistId: 'w-room-1',
    watchlistName: 'Sci-Fi Club',
    ownerName: 'alice',
    visibility: 'PUBLIC',
    official: false,
    owned: true,
    roomsEnabled: true,
    canModerate: true,
    canToggleRoom: true,
    canContribute: true,
    pendingSuggestionCount: 1,
    totalSuggestions: 1,
    totalComments: 1,
    suggestions: [
      {
        id: 'sug-1',
        watchlistId: 'w-room-1',
        media: DUNE_MEDIA,
        authorUserId: 'u-bob',
        authorName: 'bob',
        note: 'Fits the desert sci-fi vibe',
        status: 'PENDING',
        voteCount: 2,
        viewerVoted: false,
        alreadyInWatchlist: false,
        canWithdraw: true,
        canModerate: true,
        resolvedByName: null,
        resolvedAt: null,
        createdAt: '2026-12-16T11:00:00Z',
      },
    ],
    comments: [
      {
        id: 'com-1',
        watchlistId: 'w-room-1',
        authorUserId: 'u-alice',
        authorName: 'alice',
        authorIsOwner: true,
        authorIsAdmin: false,
        body: 'Welcome to the sci-fi room!',
        edited: false,
        canEdit: true,
        canDelete: true,
        createdAt: '2026-12-16T10:30:00Z',
        updatedAt: '2026-12-16T10:30:00Z',
      },
    ],
    ...overrides,
  };
}

describe('F-26 Watchlist Rooms UI', () => {
  beforeEach(() => {
    clearWatchlistRoomCache();
  });

  it('renders Room button with pending badge in WatchlistBrowser header', () => {
    const onOpenRoom = vi.fn();
    render(
      <I18nProvider>
        <WatchlistBrowser
          listTitle="Sci-Fi Club"
          listOwner="alice"
          items={[]}
          totalItems={0}
          hasMore={false}
          loading={false}
          loadingMore={false}
          sortBy="ADDED_AT"
          sortDir="DESC"
          quickSearch=""
          listResetKey="k1"
          onOpenRoom={onOpenRoom}
          pendingRoomSuggestionsCount={3}
          onQuickSearchChange={vi.fn()}
          onChangeSort={vi.fn()}
          onLoadMore={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    const roomButton = screen.getByRole('button', { name: /Open watchlist room \(3 pending suggestions\)/i });
    expect(roomButton).toBeTruthy();
    expect(roomButton.textContent).toContain('3');
    fireEvent.click(roomButton);
    expect(onOpenRoom).toHaveBeenCalledTimes(1);
  });

  it('supports upvoting, accepting with F-14 undo, and posting/deleting comments in WatchlistRoomModal', async () => {
    const roomData = makeRoomResponse();
    const getWatchlistRoom = vi.fn().mockResolvedValue(roomData);
    const toggleSuggestionVote = vi.fn().mockResolvedValue({ voted: true, voteCount: 3 });
    const resolveWatchlistSuggestion = vi.fn().mockResolvedValue({
      suggestionId: 'sug-1',
      status: 'ACCEPTED',
      addedToWatchlist: true,
      removedFromWatchlist: false,
      resolvedAt: '2026-12-16T12:00:00Z',
    });
    const createWatchlistComment = vi.fn().mockResolvedValue({
      id: 'com-2',
      watchlistId: 'w-room-1',
      authorUserId: 'u-alice',
      authorName: 'alice',
      authorIsOwner: true,
      authorIsAdmin: false,
      body: 'Adding more classics soon.',
      edited: false,
      canEdit: true,
      canDelete: true,
      createdAt: '2026-12-16T12:05:00Z',
      updatedAt: '2026-12-16T12:05:00Z',
    });
    const deleteWatchlistComment = vi.fn().mockResolvedValue(undefined);
    const setWatchlistRoomsEnabled = vi
      .fn()
      .mockResolvedValue({ watchlistId: 'w-room-1', roomsEnabled: false });

    const mockApi = {
      getWatchlistRoom,
      toggleSuggestionVote,
      resolveWatchlistSuggestion,
      createWatchlistComment,
      deleteWatchlistComment,
      setWatchlistRoomsEnabled,
      searchCatalog: vi.fn().mockResolvedValue({ items: [], tmdbIncluded: false, hasMore: false }),
    } as unknown as ApiClient;

    const onWatchlistMutated = vi.fn();
    const onRegisterUndo = vi.fn();

    render(
      <I18nProvider>
        <WatchlistRoomModal
          watchlist={makeWatchlist()}
          isGuest={false}
          onClose={vi.fn()}
          onWatchlistMutated={onWatchlistMutated}
          onRegisterUndo={onRegisterUndo}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    expect(await screen.findByText('Dune')).toBeTruthy();
    expect(screen.getByText('Fits the desert sci-fi vibe')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: /Upvote suggestion/i }));
    await waitFor(() => {
      expect(toggleSuggestionVote).toHaveBeenCalledWith('w-room-1', 'sug-1');
    });

    fireEvent.click(screen.getByRole('button', { name: /^Accept$/i }));
    await waitFor(() => {
      expect(resolveWatchlistSuggestion).toHaveBeenCalledWith('w-room-1', 'sug-1', 'ACCEPT', false);
      expect(onWatchlistMutated).toHaveBeenCalled();
      expect(onRegisterUndo).toHaveBeenCalledTimes(1);
    });

    const registeredCommand = onRegisterUndo.mock.calls[0][0] as {
      undo: () => Promise<void>;
    };
    await registeredCommand.undo();
    expect(resolveWatchlistSuggestion).toHaveBeenCalledWith('w-room-1', 'sug-1', 'REOPEN', true);

    fireEvent.click(screen.getByRole('tab', { name: /Discussion/i }));
    expect(await screen.findByText('Welcome to the sci-fi room!')).toBeTruthy();

    const textarea = screen.getByPlaceholderText(/Share a quick note about this list/i);
    fireEvent.change(textarea, { target: { value: 'Adding more classics soon.' } });
    fireEvent.click(screen.getByRole('button', { name: /Post note/i }));
    await waitFor(() => {
      expect(createWatchlistComment).toHaveBeenCalledWith('w-room-1', 'Adding more classics soon.');
      expect(screen.getByText('Adding more classics soon.')).toBeTruthy();
    });

    const deleteButtons = screen.getAllByRole('button', { name: /^Delete$/i });
    fireEvent.click(deleteButtons[0]);
    expect(await screen.findByText(/Delete discussion note\?/i)).toBeTruthy();
    const allDeleteButtons = screen.getAllByRole('button', { name: /^Delete$/i });
    fireEvent.click(allDeleteButtons[allDeleteButtons.length - 1]);
    await waitFor(() => {
      expect(deleteWatchlistComment).toHaveBeenCalledTimes(1);
    });

    fireEvent.click(screen.getByRole('button', { name: /Close room/i }));
    await waitFor(() => {
      expect(setWatchlistRoomsEnabled).toHaveBeenCalledWith('w-room-1', false);
    });
  });

  it('renders Guest Mode read-only on PUBLIC rooms without write composers', async () => {
    const guestRoom = makeRoomResponse({
      owned: false,
      canModerate: false,
      canToggleRoom: false,
      canContribute: false,
      suggestions: [
        {
          ...makeRoomResponse().suggestions[0],
          canWithdraw: false,
          canModerate: false,
        },
      ],
    });
    const mockApi = {
      getWatchlistRoom: vi.fn().mockResolvedValue(guestRoom),
    } as unknown as ApiClient;

    render(
      <I18nProvider>
        <WatchlistRoomModal
          watchlist={makeWatchlist({ owned: false })}
          isGuest={true}
          onClose={vi.fn()}
          apiClient={mockApi}
        />
      </I18nProvider>,
    );

    expect(await screen.findByText('Dune')).toBeTruthy();
    expect(screen.getByText(/Sign in to suggest titles/i)).toBeTruthy();
    expect(screen.queryByPlaceholderText(/Search a movie or series/i)).toBeNull();
    const upvoteBtn = screen.getByRole('button', { name: /Upvote suggestion/i });
    expect((upvoteBtn as HTMLButtonElement).disabled).toBe(true);
  });

  it('renders AdminRoomModerationPanel and allows moderating official suggestions and comments', async () => {
    const moderationData: AdminRoomModerationResponse = {
      suggestions: [
        {
          id: 'mod-sug-1',
          watchlistId: 'w-off-1',
          watchlistName: 'Official Classics',
          watchlistVisibility: 'PUBLIC',
          officialWatchlist: true,
          watchlistOwnerName: 'AndRolling',
          mediaId: 'm-dune',
          mediaTitle: 'Dune',
          mediaReleaseYear: 2021,
          mediaType: 'Movie',
          authorUserId: 'u-bob',
          authorName: 'bob',
          note: 'Modern classic',
          status: 'PENDING',
          voteCount: 4,
          createdAt: '2026-12-16T11:00:00Z',
        },
      ],
      comments: [
        {
          id: 'mod-com-1',
          watchlistId: 'w-off-1',
          watchlistName: 'Official Classics',
          watchlistVisibility: 'PUBLIC',
          officialWatchlist: true,
          watchlistOwnerName: 'AndRolling',
          authorUserId: 'u-bob',
          authorName: 'bob',
          body: 'Spam comment',
          edited: false,
          createdAt: '2026-12-16T11:05:00Z',
          updatedAt: '2026-12-16T11:05:00Z',
        },
      ],
    };

    const moderateAdminOfficialSuggestion = vi.fn().mockResolvedValue({
      suggestionId: 'mod-sug-1',
      status: 'ACCEPTED',
      addedToWatchlist: true,
      removedFromWatchlist: false,
      resolvedAt: '2026-12-16T12:00:00Z',
    });
    const deleteAdminRoomComment = vi.fn().mockResolvedValue(undefined);
    const mockApi = {
      listAdminRoomModeration: vi.fn().mockResolvedValue(moderationData),
      moderateAdminOfficialSuggestion,
      deleteAdminRoomComment,
      deleteAdminRoomSuggestion: vi.fn().mockResolvedValue(undefined),
    } as unknown as ApiClient;

    vi.spyOn(window, 'confirm').mockReturnValue(true);

    render(
      <AdminRoomModerationPanel
        apiClient={mockApi}
        onNotice={vi.fn()}
        onError={vi.fn()}
      />,
    );

    expect(await screen.findByText(/Dune \(2021\)/)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /^Accept$/i }));
    await waitFor(() => {
      expect(moderateAdminOfficialSuggestion).toHaveBeenCalledWith('mod-sug-1', 'ACCEPT');
    });

    fireEvent.click(screen.getByRole('button', { name: /Comments \(1\)/i }));
    expect(await screen.findByText('Spam comment')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /^Delete$/i }));
    await waitFor(() => {
      expect(deleteAdminRoomComment).toHaveBeenCalledWith('mod-com-1');
    });
  });
});
