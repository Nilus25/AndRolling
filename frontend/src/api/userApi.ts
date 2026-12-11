import type {
  AccountImportReportResponse,
  ImdbRatingsImportReportResponse,
  LetterboxdImportJobStatusResponse,
  LetterboxdImportPreviewResponse,
  MediaReviewsResponse,
  ReviewResponse,
  UserResponse,
} from '../types/api';
import { apiUrl } from './config';
import { parseError, request } from './http';
import type { ApiClient } from './types';

type UserApiKeys =
  | 'updatePreferences'
  | 'updateSubscriptions'
  | 'fetchUserExport'
  | 'previewAccountImport'
  | 'importAccountBackup'
  | 'previewImdbRatingsImport'
  | 'importImdbRatings'
  | 'previewLetterboxdImport'
  | 'startLetterboxdImport'
  | 'getActiveLetterboxdImportJob'
  | 'getLetterboxdImportJob'
  | 'setWatchStatus'
  | 'clearWatchStatus'
  | 'getMediaReviews'
  | 'createReview'
  | 'updateReview'
  | 'deleteReview'
  | 'deleteUserRating';

export const userApi: Pick<ApiClient, UserApiKeys> = {
  updatePreferences: (queryFlavor, watchRegion) =>
    request<UserResponse>('/api/users/me/preferences', {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        ...(queryFlavor !== undefined ? { queryFlavor } : {}),
        ...(watchRegion !== undefined ? { watchRegion: watchRegion ?? '' } : {}),
      }),
    }),

  updateSubscriptions: (subscriptions) =>
    request<UserResponse>('/api/users/me/subscriptions', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        subscriptions: subscriptions.map((s) => ({
          providerId: s.providerId,
          regionCode: s.regionCode,
        })),
      }),
    }),

  fetchUserExport: async (signal) => {
    const res = await fetch(apiUrl('/api/users/me/export'), {
      credentials: 'include',
      signal,
    });
    if (!res.ok) {
      throw await parseError(res);
    }
    const disposition = res.headers.get('Content-Disposition') ?? '';
    const match = disposition.match(/filename="([^"]+)"/);
    const filename = match ? match[1] : 'androlling-backup.json';
    const blob = await res.blob();
    return { blob, filename };
  },

  previewAccountImport: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<AccountImportReportResponse>('/api/users/me/import/preview', {
      method: 'POST',
      body: form,
    });
  },

  importAccountBackup: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<AccountImportReportResponse>('/api/users/me/import', {
      method: 'POST',
      body: form,
    });
  },

  previewImdbRatingsImport: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<ImdbRatingsImportReportResponse>('/api/users/me/import/imdb-ratings/preview', {
      method: 'POST',
      body: form,
    });
  },

  importImdbRatings: (file, overwriteConflicts = false) => {
    const form = new FormData();
    form.append('file', file);
    form.append('overwriteConflicts', String(overwriteConflicts));
    return request<ImdbRatingsImportReportResponse>('/api/users/me/import/imdb-ratings', {
      method: 'POST',
      body: form,
    });
  },

  previewLetterboxdImport: (file, options) => {
    const form = new FormData();
    form.append('file', file);
    if (options) {
      form.append('options', JSON.stringify(options));
    }
    return request<LetterboxdImportPreviewResponse>('/api/users/me/import/letterboxd/preview', {
      method: 'POST',
      body: form,
    });
  },

  startLetterboxdImport: (file, options) => {
    const form = new FormData();
    form.append('file', file);
    form.append('options', JSON.stringify(options));
    return request<LetterboxdImportJobStatusResponse>('/api/users/me/import/letterboxd', {
      method: 'POST',
      body: form,
    });
  },

  getActiveLetterboxdImportJob: async (signal) => {
    const res = await fetch(apiUrl('/api/users/me/import/letterboxd/jobs/active'), {
      credentials: 'include',
      signal,
    });
    if (!res.ok) {
      throw await parseError(res);
    }
    if (res.status === 204) {
      return null;
    }
    return res.json() as Promise<LetterboxdImportJobStatusResponse>;
  },

  getLetterboxdImportJob: (jobId, signal) =>
    request<LetterboxdImportJobStatusResponse>(
      `/api/users/me/import/letterboxd/jobs/${encodeURIComponent(jobId)}`,
      { signal },
    ),

  setWatchStatus: (mediaId, status) =>
    request<UserResponse>(`/api/users/me/watch-status/${encodeURIComponent(mediaId)}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status }),
    }),

  clearWatchStatus: (mediaId) =>
    request<UserResponse>(`/api/users/me/watch-status/${encodeURIComponent(mediaId)}`, {
      method: 'DELETE',
    }),

  getMediaReviews: (mediaId, signal) =>
    request<MediaReviewsResponse>(`/api/users/me/media/${encodeURIComponent(mediaId)}/reviews`, { signal }),

  createReview: (mediaId, payload) =>
    request<ReviewResponse>(`/api/users/me/media/${encodeURIComponent(mediaId)}/reviews`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  updateReview: (reviewId, payload) =>
    request<ReviewResponse>(`/api/users/me/reviews/${encodeURIComponent(reviewId)}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),

  deleteReview: (reviewId) =>
    request<void>(`/api/users/me/reviews/${encodeURIComponent(reviewId)}`, { method: 'DELETE' }),

  deleteUserRating: (mediaId) =>
    request<void>(`/api/users/me/ratings/${encodeURIComponent(mediaId)}`, { method: 'DELETE' }),
};
