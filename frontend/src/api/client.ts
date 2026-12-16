import { adminApi } from './adminApi';
import { authApi } from './authApi';
import { friendsApi } from './friendsApi';
import { mediaApi } from './mediaApi';
import { metadataApi } from './metadataApi';
import { roomsApi } from './roomsApi';
import type { ApiClient } from './types';
import { userApi } from './userApi';
import { watchlistApi } from './watchlistApi';

export type { ApiClient, WatchlistPatchPayload } from './types';
export { apiUrl, BASE } from './config';
export { toFilterCriteriaRequest, toFilterSliceRequest } from './http';

export const api: ApiClient = {
  ...metadataApi,
  ...authApi,
  ...userApi,
  ...mediaApi,
  ...watchlistApi,
  ...friendsApi,
  ...roomsApi,
  ...adminApi,
};
