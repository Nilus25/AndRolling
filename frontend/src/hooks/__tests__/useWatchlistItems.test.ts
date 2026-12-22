import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import type { MediaItemResponse, PagedWatchlistItemsResponse } from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';
import { useWatchlistItems } from '../useWatchlistItems';

function makeItem(imdbId: string, title: string): MediaItemResponse {
  return {
    id: `media-${imdbId}`,
    imdbId,
    title,
    originalTitle: null,
    director: 'Director',
    releaseYear: 2020,
    rating: 8.1,
    runtimeMinutes: 110,
    numVotes: 10000,
    mediaType: 'Movie',
    imdbUrl: `https://www.imdb.com/title/${imdbId}/`,
    genres: ['Drama'],
  };
}

function makePage(
  page: number,
  imdbId: string,
  title: string,
  hasMore: boolean,
): PagedWatchlistItemsResponse {
  return {
    items: [{ item: makeItem(imdbId, title), seen: false }],
    page,
    size: 50,
    totalItems: 2,
    totalPages: 2,
    hasMore,
    unseenCount: 2,
    avgRating: 8.1,
    topGenre: 'Drama',
  };
}

function createMockApiClient(overrides: Partial<ApiClient> = {}): ApiClient {
  return {
    getSocialOverview: vi.fn(),
    sendFriendRequest: vi.fn(),
    acceptFriendRequest: vi.fn(),
    declineFriendRequest: vi.fn(),
    removeFriendship: vi.fn(),
    regenerateFriendCode: vi.fn(),
    listWatchlistDirectShares: vi.fn(),
    shareWatchlistWithFriend: vi.fn(),
    updateWatchlistDirectShareRole: vi.fn(),
    revokeWatchlistDirectShare: vi.fn(),
    leaveDirectSharedWatchlist: vi.fn(),
    getWatchlistCreatorReview: vi.fn(),
    getWatchlistRoom: vi.fn(),
    setWatchlistRoomsEnabled: vi.fn(),
    createWatchlistSuggestion: vi.fn(),
    toggleSuggestionVote: vi.fn(),
    resolveWatchlistSuggestion: vi.fn(),
    deleteWatchlistSuggestion: vi.fn(),
    createWatchlistComment: vi.fn(),
    updateWatchlistComment: vi.fn(),
    deleteWatchlistComment: vi.fn(),
    listAdminRoomModeration: vi.fn(),
    deleteAdminRoomComment: vi.fn(),
    deleteAdminRoomSuggestion: vi.fn(),
    moderateAdminOfficialSuggestion: vi.fn(),
    listAdminCommunityTags: vi.fn(),
    unlinkAdminTitleTag: vi.fn(),
    setAdminTagBlocked: vi.fn(),
    deleteAdminCommunityTag: vi.fn(),
    mergeAdminCommunityTags: vi.fn(),
    getMediaDetails: vi.fn(),
    browseCatalog: vi.fn(),
    searchCatalog: vi.fn(),
    resolveTmdbMedia: vi.fn(),
    syncMediaWatchlists: vi.fn(),
    searchCommunityTags: vi.fn(),
    attachTitleTag: vi.fn(),
    voteTitleTag: vi.fn(),
    createEmptyWatchlist: vi.fn(),
    createLiveWatchlist: vi.fn(),
    updateLiveWatchlist: vi.fn(),
    addWatchlistItem: vi.fn(),
    removeWatchlistItem: vi.fn(),
    getFilterMetadata: vi.fn(),
    getWatchProviders: vi.fn(),
    me: vi.fn(),
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
    updatePreferences: vi.fn(),
    updateSubscriptions: vi.fn(),
    changePassword: vi.fn(),
    fetchUserExport: vi.fn(),
    previewAccountImport: vi.fn(),
    importAccountBackup: vi.fn(),
    previewImdbRatingsImport: vi.fn(),
    importImdbRatings: vi.fn(),
    previewLetterboxdImport: vi.fn(),
    startLetterboxdImport: vi.fn(),
    getActiveLetterboxdImportJob: vi.fn(),
    getLetterboxdImportJob: vi.fn(),
    listPublicWatchlists: vi.fn(),
    previewWatchlistImport: vi.fn(),
    importWatchlist: vi.fn(),
    previewWatchlistCsv: vi.fn(),
    updateWatchlistCsv: vi.fn(),
    updateWatchlist: vi.fn(),
    changeVisibility: vi.fn(),
    subscribeByCode: vi.fn(),
    subscribePublic: vi.fn(),
    unsubscribe: vi.fn(),
    deleteWatchlist: vi.fn(),
    getWatchlistLibrary: vi.fn(),
    searchPublicWatchlists: vi.fn(),
    getPublicTagTree: vi.fn(),
    toggleWatchlistLike: vi.fn(),
    searchWatchlistTags: vi.fn(),
    renameWatchlist: vi.fn(),
    restoreWatchlist: vi.fn(),
    cloneWatchlist: vi.fn(),
    pinWatchlist: vi.fn(),
    unpinWatchlist: vi.fn(),
    setWatchlistTags: vi.fn(),
    previewWatchlistOperation: vi.fn(),
    applyWatchlistOperation: vi.fn(),
    patchWatchlistItems: vi.fn(),
    getWatchlistItems: vi.fn(),
    exportWatchlistCsv: vi.fn(),
    setWatchStatus: vi.fn().mockResolvedValue(undefined),
    clearWatchStatus: vi.fn().mockResolvedValue(undefined),
    getMediaReviews: vi.fn(),
    createReview: vi.fn(),
    updateReview: vi.fn(),
    deleteReview: vi.fn(),
    deleteUserRating: vi.fn(),
    selectRandom: vi.fn(),
    getAdminOverview: vi.fn(),
    getAdminTelemetrySummary: vi.fn(),
    listAdminUsers: vi.fn(),
    updateAdminUserRole: vi.fn(),
    resetAdminUserPassword: vi.fn(),
    deleteAdminUser: vi.fn(),
    setAdminOfficialWatchlistTags: vi.fn(),
    listAdminCuratedTags: vi.fn(),
    createAdminTag: vi.fn(),
    setAdminTagCurated: vi.fn(),
    listOfficialWatchlistsAdmin: vi.fn(),
    createOfficialWatchlist: vi.fn(),
    previewOfficialWatchlistCsv: vi.fn(),
    updateOfficialWatchlistCsv: vi.fn(),
    renameOfficialWatchlist: vi.fn(),
    deleteOfficialWatchlist: vi.fn(),
    reseedOfficialWatchlists: vi.fn(),
    triggerCatalogSync: vi.fn(),
    ...overrides,
  };
}

describe('useWatchlistItems', () => {
  it('preserves paginated items after seen toggle and skips extra page-0 refetch on userDetails identity change', async () => {
    const getWatchlistItems = vi
      .fn<ApiClient['getWatchlistItems']>()
      .mockResolvedValueOnce(makePage(0, 'tt001', 'First Film', true))
      .mockResolvedValueOnce(makePage(1, 'tt002', 'Second Film', false));

    const onError = vi.fn();
    const onUnauthorized = vi.fn();
    const onMeUpdated = vi.fn().mockResolvedValue(undefined);
    const apiClient = createMockApiClient({ getWatchlistItems });

    const { result, rerender } = renderHook(
      ({ userId, watchlistId }: { userId: string | null; watchlistId: string | null }) =>
        useWatchlistItems({
          userId,
          selectedWatchlistId: watchlistId,
          metadata: null,
          onError,
          onUnauthorized,
          onMeUpdated,
          apiClient,
        }),
      { initialProps: { userId: 'u-1', watchlistId: 'wl-1' } },
    );

    await waitFor(() => {
      expect(result.current.items.map((row) => row.item.imdbId)).toEqual(['tt001']);
    });

    await act(async () => {
      await result.current.loadMoreItems();
    });

    expect(result.current.items.map((row) => row.item.imdbId)).toEqual(['tt001', 'tt002']);

    await act(async () => {
      await result.current.toggleSeen('media-tt001', false);
    });

    expect(apiClient.setWatchStatus).toHaveBeenCalledWith('media-tt001', 'SEEN');
    expect(onMeUpdated).toHaveBeenCalledTimes(1);

    rerender({ userId: 'u-1', watchlistId: 'wl-1' });

    expect(getWatchlistItems).toHaveBeenCalledTimes(2);
    expect(result.current.items.map((row) => row.item.imdbId)).toEqual(['tt001', 'tt002']);
    expect(result.current.items[0].seen).toBe(true);
  });

  it('aborts superseded page-0 requests when watchlist switches before first response resolves', async () => {
    const signals: AbortSignal[] = [];
    let resolveFirst!: (val: PagedWatchlistItemsResponse) => void;

    const getWatchlistItems = vi.fn<ApiClient['getWatchlistItems']>(
      (watchlistId, _filter, _sortBy, _sortDir, _page, _size, _q, signal) => {
        if (signal) signals.push(signal);
        if (watchlistId === 'wl-1') {
          return new Promise<PagedWatchlistItemsResponse>((resolve) => {
            resolveFirst = resolve;
          });
        }
        return Promise.resolve(makePage(0, 'tt999', 'Second Watchlist Pick', false));
      },
    );

    const apiClient = createMockApiClient({ getWatchlistItems });
    const onError = vi.fn();
    const onUnauthorized = vi.fn();
    const onMeUpdated = vi.fn().mockResolvedValue(undefined);

    const { result, rerender } = renderHook(
      ({ watchlistId }: { watchlistId: string }) =>
        useWatchlistItems({
          userId: 'u-1',
          selectedWatchlistId: watchlistId,
          metadata: null,
          onError,
          onUnauthorized,
          onMeUpdated,
          apiClient,
        }),
      { initialProps: { watchlistId: 'wl-1' } },
    );

    await waitFor(() => {
      expect(getWatchlistItems).toHaveBeenCalledTimes(1);
    });

    rerender({ watchlistId: 'wl-2' });

    await waitFor(() => {
      expect(result.current.items.map((row) => row.item.imdbId)).toEqual(['tt999']);
    });

    expect(signals[0]?.aborted).toBe(true);

    act(() => {
      resolveFirst(makePage(0, 'tt111', 'Stale Film', false));
    });

    expect(result.current.items.map((row) => row.item.imdbId)).toEqual(['tt999']);
  });

  it('loads items in guest mode, forces excludeSeen=false and sortBy!=UNSEEN, skips storage, and makes toggleSeen a no-op', async () => {
    const getWatchlistItems = vi
      .fn<ApiClient['getWatchlistItems']>()
      .mockResolvedValueOnce(makePage(0, 'tt010', 'Guest Pick 1', true))
      .mockResolvedValueOnce(makePage(1, 'tt020', 'Guest Pick 2', false));

    const apiClient = createMockApiClient({ getWatchlistItems });
    const onError = vi.fn();
    const onUnauthorized = vi.fn();
    const onMeUpdated = vi.fn().mockResolvedValue(undefined);
    const setItemSpy = vi.spyOn(Storage.prototype, 'setItem');

    const { result } = renderHook(() =>
      useWatchlistItems({
        userId: null,
        isGuest: true,
        selectedWatchlistId: 'pub-1',
        metadata: null,
        onError,
        onUnauthorized,
        onMeUpdated,
        apiClient,
      }),
    );

    await waitFor(() => {
      expect(result.current.items.map((row) => row.item.imdbId)).toEqual(['tt010']);
    });

    await act(async () => {
      await result.current.loadMoreItems();
    });

    expect(result.current.items.map((row) => row.item.imdbId)).toEqual(['tt010', 'tt020']);

    act(() => {
      result.current.setFilter({ ...EMPTY_FILTER, excludeSeen: true });
      result.current.changeSort('UNSEEN', 'DESC');
    });

    expect(result.current.filter.excludeSeen).toBe(false);
    expect(result.current.sortBy).toBe('ADDED_AT');

    await act(async () => {
      await result.current.toggleSeen('tt010', false);
    });

    expect(apiClient.setWatchStatus).not.toHaveBeenCalled();
    expect(apiClient.clearWatchStatus).not.toHaveBeenCalled();
    expect(onMeUpdated).not.toHaveBeenCalled();
    expect(setItemSpy).not.toHaveBeenCalled();

    setItemSpy.mockRestore();
  });
});
