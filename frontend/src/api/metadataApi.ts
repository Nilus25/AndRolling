import type { FilterMetadata, WatchProviderOption } from '../types/api';
import { request } from './http';
import type { ApiClient } from './types';

export const metadataApi: Pick<ApiClient, 'getFilterMetadata' | 'getWatchProviders'> = {
  getFilterMetadata: (signal) => request<FilterMetadata>('/api/metadata/filters', { signal }),

  getWatchProviders: (region, signal) => {
    const query = region ? `?region=${encodeURIComponent(region)}` : '';
    return request<WatchProviderOption[]>(`/api/metadata/watch-providers${query}`, { signal });
  },
};
