import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import type { MediaItemResponse } from '../../types/api';
import { buildTmdbImageUrl } from '../../utils/tmdb';
import { GlobalFooter } from '../GlobalFooter';
import { PickCard } from '../PickCard';

const baseItem: MediaItemResponse = {
  id: '11111111-1111-1111-1111-111111111111',
  imdbId: 'tt0133093',
  tmdbId: 603,
  title: 'The Matrix',
  originalTitle: null,
  director: 'Lana Wachowski',
  releaseYear: 1999,
  rating: 8.7,
  runtimeMinutes: 136,
  numVotes: 2000000,
  imdbRating: 8.7,
  imdbVotes: 2000000,
  tmdbRating: 8.2,
  tmdbVotes: 25000,
  appRating: null,
  appRatingCount: 0,
  posterPath: '/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg',
  backdropPath: '/icmmSD4vTTDKOq2vvdulafOGw93.jpg',
  overview: 'A computer hacker learns from mysterious rebels about the true nature of his reality.',
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt0133093/',
  genres: ['Action', 'Sci-Fi'],
};

describe('F-18: Posters, score prefixes, and legal attributions', () => {
  it('validates TMDB image paths safely in buildTmdbImageUrl', () => {
    expect(buildTmdbImageUrl('/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg', 'w342')).toBe(
      'https://image.tmdb.org/t/p/w342/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg',
    );
    expect(buildTmdbImageUrl(null, 'w342')).toBeNull();
    expect(buildTmdbImageUrl('//evil.example/a.jpg', 'w342')).toBeNull();
    expect(buildTmdbImageUrl('/bad/path.jpg?x=1', 'w342')).toBeNull();
  });

  it('renders lazy aspect-[2/3] TMDB poster and IMDb prefix on PickCard, falling back on error', () => {
    render(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          candidates={[baseItem]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={1}
          reelWinner={null}
          picked={baseItem}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    const img = screen.getByAltText('Poster for The Matrix');
    expect(img).toHaveAttribute('src', 'https://image.tmdb.org/t/p/w342/f89U3ADr1oiB1s9GkdPOEpXUk5H.jpg');
    expect(img).toHaveAttribute('loading', 'lazy');
    expect(screen.getByText('IMDb')).toBeInTheDocument();
    expect(screen.getByText('8.7')).toBeInTheDocument();
    expect(
      screen.getByText(
        'A computer hacker learns from mysterious rebels about the true nature of his reality.',
      ),
    ).toBeInTheDocument();

    fireEvent.error(img);
    expect(screen.getByRole('img', { name: 'No poster available' })).toBeInTheDocument();
  });

  it('renders TMDB and AndRolling plain-text score prefixes when active', () => {
    const tmdbItem: MediaItemResponse = {
      ...baseItem,
      id: '22222222-2222-2222-2222-222222222222',
      rating: 8.2,
      posterPath: null,
    };

    const { rerender } = render(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          candidates={[tmdbItem]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={1}
          reelWinner={null}
          picked={tmdbItem}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(screen.getByText('TMDB')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'No poster available' })).toBeInTheDocument();

    const appItem: MediaItemResponse = {
      ...baseItem,
      id: '33333333-3333-3333-3333-333333333333',
      rating: 9.1,
      appRating: 9.1,
      appRatingCount: 3,
    };

    rerender(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          candidates={[appItem]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={2}
          reelWinner={null}
          picked={appItem}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(screen.getByText('AndRolling')).toBeInTheDocument();
    expect(screen.getByText('9.10')).toBeInTheDocument();
  });

  it('renders GlobalFooter with TMDB notice and opens/closes DataSourcesModal via Escape', () => {
    render(
      <I18nProvider>
        <GlobalFooter showCommitHash />
      </I18nProvider>,
    );

    expect(
      screen.getByText('This product uses the TMDB API but is not endorsed or certified by TMDB.'),
    ).toBeInTheDocument();

    const trigger = screen.getByRole('button', { name: 'About and data sources' });
    fireEvent.click(trigger);

    expect(screen.getByRole('dialog')).toBeInTheDocument();
    expect(screen.getByText('OMDb (IMDb, RT, MC)')).toBeInTheDocument();
    expect(screen.getByText('JustWatch readiness')).toBeInTheDocument();

    fireEvent.keyDown(document, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
