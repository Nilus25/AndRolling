import { render } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { MediaItemResponse } from '../../types/api';
import { SPIN_COMPLETE_MS } from '../../utils/constants';
import { FilmstripReel } from '../FilmstripReel';

const SAMPLE_ITEM: MediaItemResponse = {
  id: '00000000-0000-0000-0000-000000000001',
  imdbId: 'tt0133093',
  title: 'The Matrix',
  originalTitle: null,
  director: 'Lana Wachowski',
  releaseYear: 1999,
  rating: 8.7,
  runtimeMinutes: 136,
  numVotes: 2_000_000,
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt0133093/',
  genres: ['Action', 'Sci-Fi'],
};

function mockMatchMedia(reducedMotion: boolean) {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: reducedMotion && query === '(prefers-reduced-motion: reduce)',
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn(),
  }));
}

describe('FilmstripReel', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.stubGlobal('requestAnimationFrame', (cb: FrameRequestCallback) =>
      window.setTimeout(() => cb(performance.now()), 16),
    );
    vi.stubGlobal('cancelAnimationFrame', (id: number) => window.clearTimeout(id));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it('does not restart the spin timer when onSpinComplete callback identity changes mid-spin', () => {
    mockMatchMedia(false);
    const firstCallback = vi.fn();
    const latestCallback = vi.fn();

    const { rerender } = render(
      <FilmstripReel
        candidates={[SAMPLE_ITEM]}
        winner={SAMPLE_ITEM}
        spinKey={1}
        onSpinComplete={firstCallback}
      />,
    );

    vi.advanceTimersByTime(SPIN_COMPLETE_MS - 100);
    rerender(
      <FilmstripReel
        candidates={[SAMPLE_ITEM]}
        winner={SAMPLE_ITEM}
        spinKey={1}
        onSpinComplete={latestCallback}
      />,
    );

    vi.advanceTimersByTime(100);
    expect(firstCallback).not.toHaveBeenCalled();
    expect(latestCallback).toHaveBeenCalledTimes(1);
  });

  it('completes immediately when prefers-reduced-motion is enabled', () => {
    mockMatchMedia(true);
    const onSpinComplete = vi.fn();

    render(
      <FilmstripReel
        candidates={[SAMPLE_ITEM]}
        winner={SAMPLE_ITEM}
        spinKey={2}
        onSpinComplete={onSpinComplete}
      />,
    );

    vi.advanceTimersByTime(0);
    expect(onSpinComplete).toHaveBeenCalledTimes(1);
  });
});
