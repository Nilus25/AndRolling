import { act, renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import type { WatchlistResponse } from '../../types/api';
import { useWatchlists } from '../useWatchlists';

function makeWatchlist(overrides: Partial<WatchlistResponse> & { id: string; name: string }): WatchlistResponse {
  return {
    itemCount: 10,
    updatedAt: '2026-01-01T00:00:00Z',
    owned: false,
    ownerName: 'system',
    visibility: 'PUBLIC',
    shareCode: null,
    official: false,
    ...overrides,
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
    listPublicWatchlists: vi.fn().mockResolvedValue([]),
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
    getWatchlistLibrary: vi.fn().mockResolvedValue({ mine: [], subscribed: [], official: [], virtualLists: [] }),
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
    setWatchStatus: vi.fn(),
    clearWatchStatus: vi.fn(),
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
    setAdminOfficialWatchlistTags: vi.fn(),
    listAdminCuratedTags: vi.fn(),
    createAdminTag: vi.fn(),
    setAdminTagCurated: vi.fn(),
    deleteAdminUser: vi.fn(),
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

describe('useWatchlists', () => {
  it('loads official public watchlists in guest mode without calling library or writing storage', async () => {
    const officialList = makeWatchlist({ id: 'pub-official', name: 'IMDb Top 250', official: true });
    const listPublicWatchlists = vi.fn<ApiClient['listPublicWatchlists']>().mockResolvedValue([officialList]);
    const getWatchlistLibrary = vi.fn<ApiClient['getWatchlistLibrary']>();
    const setItemSpy = vi.spyOn(Storage.prototype, 'setItem');

    const { result } = renderHook(() =>
      useWatchlists({
        userId: null,
        isGuest: true,
        onError: vi.fn(),
        onUnauthorized: vi.fn(),
        apiClient: createMockApiClient({ listPublicWatchlists, getWatchlistLibrary }),
      }),
    );

    await act(async () => {
      await result.current.refreshPublicOnly();
    });

    expect(listPublicWatchlists).toHaveBeenCalledWith(undefined, true);
    expect(getWatchlistLibrary).not.toHaveBeenCalled();
    expect(result.current.watchlists).toEqual([]);
    expect(result.current.publicWatchlists).toEqual([officialList]);
    expect(result.current.selectedWatchlistId).toBe('pub-official');
    expect(setItemSpy).not.toHaveBeenCalled();

    setItemSpy.mockRestore();
  });

  it('hydrates authenticated watchlists exclusively from getWatchlistLibrary and excludes non-official unsubscribed lists', async () => {
    const officialList = makeWatchlist({ id: 'pub-official', name: 'IMDb Top 250', official: true });
    const listPublicWatchlists = vi.fn<ApiClient['listPublicWatchlists']>();
    const getWatchlistLibrary = vi.fn<ApiClient['getWatchlistLibrary']>().mockResolvedValue({
      mine: [],
      subscribed: [],
      official: [officialList],
      virtualLists: [],
    });

    const { result } = renderHook(() =>
      useWatchlists({
        userId: 'user-1',
        isGuest: false,
        onError: vi.fn(),
        onUnauthorized: vi.fn(),
        apiClient: createMockApiClient({ getWatchlistLibrary, listPublicWatchlists }),
      }),
    );

    await act(async () => {
      await result.current.refreshWatchlists();
    });

    expect(getWatchlistLibrary).toHaveBeenCalledTimes(1);
    expect(listPublicWatchlists).not.toHaveBeenCalled();
    expect(result.current.selectedWatchlistId).toBe('pub-official');

    act(() => {
      result.current.setSelectedWatchlistId('pub-community');
    });

    expect(result.current.selectedWatchlistId).toBe('pub-official');
  });
});
