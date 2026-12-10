import { act, renderHook } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  syncDocumentSeoHead,
  useAppRouter,
  type AppNavSnapshot,
} from './useAppRouter';

describe('useAppRouter', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/');
  });

  it('supports Back and Forward navigation across tabs, watchlists, browse, and titles', () => {
    const popped: AppNavSnapshot[] = [];
    const { result } = renderHook(() =>
      useAppRouter({
        onPopNav: (next) => popped.push(next),
      }),
    );

    act(() => {
      result.current.replaceNav(
        { watchlistId: '11111111-1111-4111-8111-111111111111' },
        { preserveCurrentPath: true },
      );
      result.current.pushNav(
        { mobileTab: 'profile' },
        { preserveCurrentPath: true },
      );
      result.current.pushNav(
        { watchlistId: '22222222-2222-4222-8222-222222222222' },
        { watchlistName: 'Sci-Fi Classics' },
      );
      result.current.pushNav(
        { browseOpen: true, browseQuery: 'matrix' },
      );
      result.current.pushNav(
        { titleId: '33333333-3333-4333-8333-333333333333' },
        { titleName: 'The Matrix', releaseYear: 1999 },
      );
    });

    expect(window.location.pathname).toBe(
      '/title/the-matrix-1999-33333333-3333-4333-8333-333333333333',
    );

    const pushStateTitle = window.history.state;
    const browseState = {
      __arNav: {
        mobileTab: 'profile',
        watchlistId: '22222222-2222-4222-8222-222222222222',
        browseOpen: true,
        browseQuery: 'matrix',
        browseType: 'ALL',
        titleId: null,
        navDepth: 3,
      },
    };
    const rootTabState = {
      __arNav: {
        mobileTab: 'roulette',
        watchlistId: '11111111-1111-4111-8111-111111111111',
        browseOpen: false,
        browseQuery: '',
        browseType: 'ALL',
        titleId: null,
        navDepth: 0,
      },
    };

    act(() => {
      window.dispatchEvent(new PopStateEvent('popstate', { state: browseState }));
    });
    expect(popped.at(-1)?.titleId).toBeNull();
    expect(popped.at(-1)?.browseOpen).toBe(true);

    act(() => {
      window.dispatchEvent(new PopStateEvent('popstate', { state: rootTabState }));
    });
    expect(popped.at(-1)?.mobileTab).toBe('roulette');
    expect(popped.at(-1)?.watchlistId).toBe('11111111-1111-4111-8111-111111111111');

    act(() => {
      window.dispatchEvent(new PopStateEvent('popstate', { state: pushStateTitle }));
    });
    expect(popped.at(-1)?.titleId).toBe('33333333-3333-4333-8333-333333333333');
  });

  it('ignores utility modal popstate events with identical __arNav state', () => {
    const popped: AppNavSnapshot[] = [];
    renderHook(() =>
      useAppRouter({
        onPopNav: (next) => popped.push(next),
      }),
    );

    const sameNavWithModal = {
      ...window.history.state,
      __andRollingModalId: 42,
    };

    act(() => {
      window.dispatchEvent(new PopStateEvent('popstate', { state: sameNavWithModal }));
    });

    expect(popped).toHaveLength(0);
  });

  it('uses pushState fallback instead of history.back() when closing a direct-landed title URL', () => {
    window.history.replaceState(
      null,
      '',
      '/title/the-matrix-1999-33333333-3333-4333-8333-333333333333',
    );
    const backSpy = vi.spyOn(window.history, 'back').mockImplementation(() => {});
    const { result } = renderHook(() =>
      useAppRouter({
        onPopNav: () => {},
      }),
    );

    act(() => {
      result.current.navigateBackOrFallback({ titleId: null });
    });

    expect(backSpy).not.toHaveBeenCalled();
    expect(window.location.pathname).toBe('/');
    backSpy.mockRestore();
  });

  it('calls history.back() when closing an in-app pushed title so Forward still works', () => {
    const backSpy = vi.spyOn(window.history, 'back').mockImplementation(() => {});
    const { result } = renderHook(() =>
      useAppRouter({
        onPopNav: () => {},
      }),
    );

    act(() => {
      result.current.pushNav(
        { titleId: '33333333-3333-4333-8333-333333333333' },
        { titleName: 'The Matrix', releaseYear: 1999 },
      );
      result.current.navigateBackOrFallback({ titleId: null });
    });

    expect(backSpy).toHaveBeenCalledTimes(1);
    backSpy.mockRestore();
  });

  it('updates document title and canonical link dynamically', () => {
    document.head.innerHTML =
      '<link rel="canonical" href="https://androlling.duckdns.org/" />' +
      '<meta name="description" content="Default" />';

    syncDocumentSeoHead({
      titleItem: {
        id: '33333333-3333-4333-8333-333333333333',
        title: 'The Matrix',
        releaseYear: 1999,
        overview: 'Welcome to the real world.',
      },
      lang: 'en',
    });

    expect(document.title).toBe('The Matrix (1999) | And... Rolling!');
    expect(document.querySelector<HTMLLinkElement>('link[rel="canonical"]')?.href).toContain(
      '/title/the-matrix-1999-33333333-3333-4333-8333-333333333333',
    );
    expect(document.querySelector<HTMLMetaElement>('meta[name="description"]')?.content).toBe(
      'Welcome to the real world.',
    );
  });
});
