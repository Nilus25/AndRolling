import type {
  ResolveSuggestionResponse,
  SuggestionResolutionAction,
  SuggestionStatus,
  VoteToggleResponse,
  WatchlistCommentResponse,
  WatchlistRoomResponse,
  WatchlistSuggestionResponse,
} from '../types/api';
import { request } from './http';
import type { ApiClient } from './types';

type RoomsApiKeys =
  | 'getWatchlistRoom'
  | 'setWatchlistRoomsEnabled'
  | 'createWatchlistSuggestion'
  | 'toggleSuggestionVote'
  | 'resolveWatchlistSuggestion'
  | 'deleteWatchlistSuggestion'
  | 'createWatchlistComment'
  | 'updateWatchlistComment'
  | 'deleteWatchlistComment';

export const roomsApi: Pick<ApiClient, RoomsApiKeys> = {
  getWatchlistRoom: (watchlistId, options, signal) => {
    const params = new URLSearchParams();
    if (options?.status) params.set('status', options.status);
    if (options?.suggestionsLimit !== undefined) {
      params.set('suggestionsLimit', String(options.suggestionsLimit));
    }
    if (options?.suggestionsOffset !== undefined) {
      params.set('suggestionsOffset', String(options.suggestionsOffset));
    }
    if (options?.commentsLimit !== undefined) {
      params.set('commentsLimit', String(options.commentsLimit));
    }
    if (options?.commentsOffset !== undefined) {
      params.set('commentsOffset', String(options.commentsOffset));
    }
    const qs = params.toString();
    return request<WatchlistRoomResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room${qs ? `?${qs}` : ''}`,
      { signal },
    );
  },

  setWatchlistRoomsEnabled: (watchlistId, roomsEnabled) =>
    request<{ watchlistId: string; roomsEnabled: boolean }>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/settings`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ roomsEnabled }),
      },
    ),

  createWatchlistSuggestion: (watchlistId, payload) =>
    request<WatchlistSuggestionResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/suggestions`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          mediaId: payload.mediaId ?? null,
          tmdbId: payload.tmdbId ?? null,
          mediaType: payload.mediaType ?? null,
          note: payload.note ?? null,
        }),
      },
    ),

  toggleSuggestionVote: (watchlistId, suggestionId) =>
    request<VoteToggleResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/suggestions/${encodeURIComponent(suggestionId)}/vote`,
      { method: 'POST' },
    ),

  resolveWatchlistSuggestion: (
    watchlistId: string,
    suggestionId: string,
    action: SuggestionResolutionAction,
    removeItemOnReopen = false,
  ) =>
    request<ResolveSuggestionResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/suggestions/${encodeURIComponent(suggestionId)}`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action, removeItemOnReopen }),
      },
    ),

  deleteWatchlistSuggestion: (watchlistId, suggestionId) =>
    request<void>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/suggestions/${encodeURIComponent(suggestionId)}`,
      { method: 'DELETE' },
    ),

  createWatchlistComment: (watchlistId, body) =>
    request<WatchlistCommentResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/comments`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ body }),
      },
    ),

  updateWatchlistComment: (watchlistId, commentId, body) =>
    request<WatchlistCommentResponse>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/comments/${encodeURIComponent(commentId)}`,
      {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ body }),
      },
    ),

  deleteWatchlistComment: (watchlistId, commentId) =>
    request<void>(
      `/api/watchlists/${encodeURIComponent(watchlistId)}/room/comments/${encodeURIComponent(commentId)}`,
      { method: 'DELETE' },
    ),
};

export type RoomSuggestionFilter = SuggestionStatus | 'ALL';
