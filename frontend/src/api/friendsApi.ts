import type {
  DirectShareRecipientResponse,
  FriendSummaryResponse,
  SendFriendRequestResponse,
  SocialOverviewResponse,
  WatchlistCreatorReviewResponse,
  WatchlistShareRole,
} from '../types/api';
import { request } from './http';

export const friendsApi = {
  getSocialOverview: (signal?: AbortSignal) =>
    request<SocialOverviewResponse>('/api/friends', { signal }),

  sendFriendRequest: (identifier: string) =>
    request<SendFriendRequestResponse>('/api/friends/requests', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ identifier }),
    }),

  acceptFriendRequest: (requesterUserId: string) =>
    request<FriendSummaryResponse>(
      `/api/friends/requests/${encodeURIComponent(requesterUserId)}/accept`,
      { method: 'POST' },
    ),

  declineFriendRequest: (requesterUserId: string) =>
    request<void>(`/api/friends/requests/${encodeURIComponent(requesterUserId)}/decline`, {
      method: 'POST',
    }),

  removeFriendship: (otherUserId: string) =>
    request<void>(`/api/friends/${encodeURIComponent(otherUserId)}`, {
      method: 'DELETE',
    }),

  regenerateFriendCode: () =>
    request<{ friendCode: string }>('/api/friends/code/regenerate', {
      method: 'POST',
    }),

  listWatchlistDirectShares: (watchlistId: string, signal?: AbortSignal) =>
    request<DirectShareRecipientResponse[]>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/direct-shares`,
      { signal },
    ),

  shareWatchlistWithFriend: (
    watchlistId: string,
    friendUserId: string,
    role: WatchlistShareRole = 'VIEWER',
  ) =>
    request<void>(`/api/watchlists/${encodeURIComponent(watchlistId)}/direct-shares`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ friendUserId, role }),
    }),

  updateWatchlistDirectShareRole: (
    watchlistId: string,
    recipientUserId: string,
    role: WatchlistShareRole,
  ) =>
    request<void>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/direct-shares/${encodeURIComponent(recipientUserId)}`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ role }),
      },
    ),

  revokeWatchlistDirectShare: (watchlistId: string, recipientUserId: string) =>
    request<void>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/direct-shares/${encodeURIComponent(recipientUserId)}`,
      { method: 'DELETE' },
    ),

  leaveDirectSharedWatchlist: (watchlistId: string) =>
    request<void>(`/api/watchlists/${encodeURIComponent(watchlistId)}/direct-shares/me`, {
      method: 'DELETE',
    }),

  getWatchlistCreatorReview: async (
    watchlistId: string,
    mediaId: string,
    signal?: AbortSignal,
  ): Promise<WatchlistCreatorReviewResponse | null> => {
    const res = await request<WatchlistCreatorReviewResponse | undefined>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/media/${encodeURIComponent(mediaId)}/creator-review`,
      { signal },
    );
    return res ?? null;
  },
};
