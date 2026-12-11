import type { UserDetailsResponse } from '../types/api';
import { request } from './http';
import type { ApiClient } from './types';

export const authApi: Pick<ApiClient, 'register' | 'login' | 'logout' | 'me' | 'changePassword'> = {
  register: (username, password) =>
    request<UserDetailsResponse>('/api/auth/register', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    }),

  login: (username, password) =>
    request<UserDetailsResponse>('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    }),

  logout: () => request<void>('/api/auth/logout', { method: 'POST' }),

  me: (signal) => request<UserDetailsResponse>('/api/auth/me', { signal }),

  changePassword: (currentPassword, newPassword) =>
    request<void>('/api/auth/password', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ currentPassword, newPassword }),
    }),
};
