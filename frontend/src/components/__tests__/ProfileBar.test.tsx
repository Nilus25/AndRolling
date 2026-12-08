import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ProfileBar } from '../ProfileBar';
import { I18nProvider } from '../../i18n';
import type { MediaItemResponse } from '../../types/api';

function makeMedia(overrides: Partial<MediaItemResponse> = {}): MediaItemResponse {
  return {
    id: 'media-1',
    imdbId: 'tt0133093',
    title: 'The Matrix',
    originalTitle: 'The Matrix',
    director: 'Lana Wachowski',
    mediaType: 'Movie',
    releaseYear: 1999,
    rating: 8.7,
    imdbRating: 8.7,
    numVotes: 2000000,
    runtimeMinutes: 136,
    genres: ['Action', 'Sci-Fi'],
    imdbUrl: 'https://www.imdb.com/title/tt0133093/',
    ...overrides,
  };
}

describe('ProfileBar in-app title viewer', () => {
  it('opens in-app details when clicking the last session link and recently screened items', () => {
    const promptItem = makeMedia({ id: 'media-prompt', imdbId: 'tt0133093', title: 'The Matrix', releaseYear: 1999 });
    const recentItem = makeMedia({
      id: 'media-recent',
      imdbId: 'tt0110912',
      title: 'Pulp Fiction',
      releaseYear: 1994,
    });
    const onOpenDetails = vi.fn();

    const { container } = render(
      <I18nProvider>
        <ProfileBar
          username="nil"
          onOpenAccount={vi.fn()}
          onLogout={vi.fn(async () => {})}
          lastGeneratedPrompt={promptItem}
          recentSeen={[recentItem]}
          onMarkLastSeen={vi.fn(async () => {})}
          onDismissPrompt={vi.fn()}
          onOpenDetails={onOpenDetails}
          stats={{
            totalSeen: 12,
            seenInWatchlist: 3,
            watchlistTotal: 10,
            topGenre: 'Sci-Fi',
          }}
        />
      </I18nProvider>,
    );

    expect(container.querySelectorAll('a[target="_blank"]').length).toBe(0);

    fireEvent.click(screen.getByRole('button', { name: /The Matrix \(1999\)/i }));
    expect(onOpenDetails).toHaveBeenCalledWith(promptItem);

    fireEvent.click(screen.getByRole('button', { name: /Pulp Fiction/i }));
    expect(onOpenDetails).toHaveBeenCalledWith(recentItem);
    expect(onOpenDetails).toHaveBeenCalledTimes(2);
  });
});
