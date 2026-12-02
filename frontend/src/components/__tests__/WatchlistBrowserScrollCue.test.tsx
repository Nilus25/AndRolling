import { act, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { MediaItemResponse } from '../../types/api';
import { WatchlistBrowser } from '../WatchlistBrowser';

function makeMediaItem(imdbId = 'tt0111161', title = 'The Shawshank Redemption'): MediaItemResponse {
  return {
    id: `media-${imdbId}`,
    imdbId,
    title,
    originalTitle: null,
    director: 'Frank Darabont',
    releaseYear: 1994,
    rating: 9.3,
    runtimeMinutes: 142,
    numVotes: 2900000,
    mediaType: 'Movie',
    imdbUrl: `https://www.imdb.com/title/${imdbId}/`,
    genres: ['Drama'],
  };
}

const baseProps = {
  loading: false,
  loadingMore: false,
  sortBy: 'DEFAULT' as const,
  sortDir: 'DESC' as const,
  quickSearch: '',
  listResetKey: 'k',
  isGuest: false,
  onQuickSearchChange: vi.fn(),
  onChangeSort: vi.fn(),
  onLoadMore: vi.fn(),
  onToggleSeen: vi.fn(),
};

describe('WatchlistBrowser scroll cue and fade', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('hides scroll text and fade when items fit without scrolling and hasMore is false', () => {
    render(
      <WatchlistBrowser
        {...baseProps}
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={1}
        hasMore={false}
      />,
    );

    expect(screen.queryByText(/Scroll for more/i)).not.toBeInTheDocument();
    expect(screen.queryByTestId('scroll-fade')).not.toBeInTheDocument();
  });

  it('shows scroll text and fade when hasMore is true', () => {
    render(
      <WatchlistBrowser
        {...baseProps}
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={10}
        hasMore
      />,
    );

    expect(screen.getByText('Scroll for more (1 / 10)')).toBeInTheDocument();
    expect(screen.getByTestId('scroll-fade')).toBeInTheDocument();
  });

  it('updates scroll cue via ResizeObserver when container settles after initial render', () => {
    const resizeCallbacks: ((entries: ResizeObserverEntry[]) => void)[] = [];
    class MockResizeObserver {
      constructor(cb: (entries: ResizeObserverEntry[]) => void) {
        resizeCallbacks.push(cb);
      }
      observe() {}
      unobserve() {}
      disconnect() {}
    }
    vi.stubGlobal('ResizeObserver', MockResizeObserver);

    const scrollHeightSpy = vi
      .spyOn(HTMLElement.prototype, 'scrollHeight', 'get')
      .mockReturnValue(200);
    vi.spyOn(HTMLElement.prototype, 'clientHeight', 'get').mockReturnValue(100);

    render(
      <WatchlistBrowser
        {...baseProps}
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={1}
        hasMore={false}
      />,
    );

    expect(screen.getByText('Scroll for more (1 / 1)')).toBeInTheDocument();
    expect(screen.getByTestId('scroll-fade')).toBeInTheDocument();

    scrollHeightSpy.mockReturnValue(100);
    act(() => {
      resizeCallbacks.forEach((cb) => cb([]));
    });

    expect(screen.queryByText(/Scroll for more/i)).not.toBeInTheDocument();
    expect(screen.queryByTestId('scroll-fade')).not.toBeInTheDocument();
  });
});
