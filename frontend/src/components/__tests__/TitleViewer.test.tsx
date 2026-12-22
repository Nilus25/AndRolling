import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../../api/client';
import {
  clearMediaDetailsCache,
  DETAILS_CACHE_TTL_MS,
  getCachedMediaDetails,
  getMediaDetailsCacheSize,
  MAX_DETAILS_CACHE_ENTRIES,
  prefetchMediaDetails,
  seedMediaDetailsCache,
  updateCachedUserState,
} from '../../hooks/useMediaDetails';
import { I18nProvider } from '../../i18n';
import type { MediaDetailsResponse, MediaItemResponse } from '../../types/api';
import { PROJECTOR_STORAGE_KEY } from '../../utils/displayPreferences';
import { buildTmdbPersonUrl, buildYoutubeWatchUrl } from '../../utils/tmdb';
import { PickCard } from '../PickCard';
import { TitleViewerModal } from '../TitleViewerModal';
import { WatchlistRow } from '../WatchlistRow';

const sampleItem: MediaItemResponse = {
  id: '22222222-2222-2222-2222-222222222222',
  imdbId: 'tt1856101',
  tmdbId: 335984,
  title: 'Blade Runner 2049',
  originalTitle: null,
  director: 'Denis Villeneuve',
  releaseYear: 2017,
  rating: 8.0,
  runtimeMinutes: 164,
  numVotes: 680000,
  imdbRating: 8.0,
  imdbVotes: 680000,
  tmdbRating: 7.6,
  tmdbVotes: 13500,
  rtCriticScore: 88,
  metacriticScore: 81,
  appRating: 8.5,
  appRatingCount: 4,
  posterPath: '/gajva2L0rPYkEWjzgFlBXCAVBE5.jpg',
  backdropPath: '/ilRyazdMJwN05exqhwK4tMKBYZs.jpg',
  originCountry: 'US',
  rated: 'R',
  overview: 'A young blade runner discovers a long-buried secret.',
  mediaType: 'Movie',
  imdbUrl: 'https://www.imdb.com/title/tt1856101/',
  genres: ['Sci-Fi', 'Drama'],
};

const sampleDetails: MediaDetailsResponse = {
  item: sampleItem,
  tagline: 'More human than human.',
  trailerYoutubeKey: 'gCcx85zbxz4',
  popularity: 95.4,
  awardsText: 'Won 2 Oscars.',
  seriesRun: null,
  franchise: {
    tmdbCollectionId: 422837,
    name: 'Blade Runner Collection',
    posterPath: '/br.jpg',
    partNumber: 2,
    totalParts: 2,
  },
  cast: [
    {
      tmdbPersonId: 30614,
      name: 'Ryan Gosling',
      profilePath: '/rg.jpg',
      billingOrder: 0,
    },
  ],
  crew: [
    {
      tmdbPersonId: 137427,
      name: 'Denis Villeneuve',
      profilePath: null,
      job: 'DIRECTOR',
    },
    {
      tmdbPersonId: 153,
      name: 'Roger Deakins',
      profilePath: null,
      job: 'DIRECTOR_OF_PHOTOGRAPHY',
    },
  ],
  studios: [
    {
      tmdbCompanyId: 12,
      kind: 'PRODUCTION',
      name: 'Alcon Entertainment',
      logoPath: null,
    },
  ],
  availability: {
    region: 'ES',
    justWatchLink: 'https://www.justwatch.com/es/pelicula/blade-runner-2049',
    offers: [
      {
        tmdbProviderId: 8,
        name: 'Netflix',
        logoPath: '/nf.png',
        offerType: 'SUBSCRIPTION',
      },
      {
        tmdbProviderId: 2,
        name: 'Apple TV',
        logoPath: '/atv.png',
        offerType: 'RENT',
      },
    ],
  },
  userState: null,
};

describe('F-19: In-App Title Viewer & Golden Ticket streaming badges', () => {
  beforeEach(() => {
    clearMediaDetailsCache();
    window.localStorage.removeItem(PROJECTOR_STORAGE_KEY);
    vi.restoreAllMocks();
  });

  it('validates TMDB person and YouTube trailer URLs safely', () => {
    expect(buildTmdbPersonUrl(30614)).toBe('https://www.themoviedb.org/person/30614');
    expect(buildTmdbPersonUrl(-1)).toBeNull();
    expect(buildYoutubeWatchUrl('gCcx85zbxz4')).toBe('https://www.youtube.com/watch?v=gCcx85zbxz4');
    expect(buildYoutubeWatchUrl('javascript:alert(1)')).toBeNull();
  });

  it('renders rich details, TMDB person links, JustWatch attribution, and hides personal actions in Guest Mode', async () => {
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue(sampleDetails);
    const onClose = vi.fn();

    render(
      <I18nProvider>
        <TitleViewerModal
          item={sampleItem}
          seen={false}
          inProgress={false}
          isGuest
          onClose={onClose}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(await screen.findByText('More human than human.')).toBeInTheDocument();
    expect(screen.getByText(/Blade Runner Collection/)).toBeInTheDocument();
    expect(screen.getByText('Won 2 Oscars.')).toBeInTheDocument();
    const heroRating = screen.getByTestId('hero-main-rating');
    expect(heroRating).toHaveTextContent('8.0');
    expect(heroRating.querySelector('svg')).toHaveClass('fill-[#090118]');
    expect(screen.getByText('IMDb 8.0').parentElement?.querySelector('svg')).toHaveClass('fill-[#FFE600]');
    expect(screen.getByText('TMDB 7.6').parentElement?.querySelector('svg')).toHaveClass('fill-[#00E5FF]');
    expect(screen.getByText('RT 88%').parentElement?.querySelector('svg')).toHaveClass('fill-purple-200');
    expect(screen.getByText('MC 81').parentElement?.querySelector('svg')).toHaveClass('fill-purple-200');
    expect(screen.getByText('Netflix')).toBeInTheDocument();
    expect(screen.getByText('Apple TV')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Streaming data by JustWatch/i })).toHaveAttribute(
      'href',
      'https://www.justwatch.com/es/pelicula/blade-runner-2049',
    );
    expect(screen.getByRole('link', { name: 'Ryan Gosling TMDB' })).toHaveAttribute(
      'href',
      'https://www.themoviedb.org/person/30614',
    );
    expect(screen.getByRole('link', { name: 'Trailer' })).toHaveAttribute(
      'href',
      'https://www.youtube.com/watch?v=gCcx85zbxz4',
    );
    expect(screen.queryByRole('button', { name: /Mark as Seen/i })).not.toBeInTheDocument();

    fireEvent.keyDown(document, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('opens Title Viewer when clicking a WatchlistRow', () => {
    const onOpenDetails = vi.fn();
    const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null);

    render(
      <I18nProvider>
        <WatchlistRow
          item={sampleItem}
          seen={false}
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Blade Runner 2049' }));
    expect(onOpenDetails).toHaveBeenCalledWith(sampleItem);
    expect(openSpy).not.toHaveBeenCalled();
  });

  it('prefetches winner details during spin and shows compact subscription badges + Details button on Golden Ticket', async () => {
    const detailsSpy = vi.spyOn(api, 'getMediaDetails').mockResolvedValue(sampleDetails);
    const onOpenDetails = vi.fn();

    const { rerender } = render(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          candidates={[sampleItem]}
          candidateCount={1}
          loading={false}
          spinning
          spinKey={1}
          reelWinner={sampleItem}
          picked={null}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(detailsSpy).toHaveBeenCalledWith(sampleItem.id, undefined, expect.any(AbortSignal));
    });

    rerender(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          candidates={[sampleItem]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={1}
          reelWinner={null}
          picked={sampleItem}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenDetails={onOpenDetails}
        />
      </I18nProvider>,
    );

    expect(await screen.findByText('Netflix')).toBeInTheDocument();
    expect(screen.queryByText('Apple TV')).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Streaming data by JustWatch/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Details' }));
    expect(onOpenDetails).toHaveBeenCalledWith(sampleItem);
  });

  it('keeps projector cone off by default with green frame, toggles via corner icon, and debounces neighbor prefetch', async () => {
    const detailsSpy = vi.spyOn(api, 'getMediaDetails').mockResolvedValue(sampleDetails);
    const onPrev = vi.fn();
    const onNext = vi.fn();

    const { container, unmount } = render(
      <I18nProvider>
        <TitleViewerModal
          item={sampleItem}
          seen={false}
          inProgress={false}
          isGuest
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          hasPrev
          hasNext
          onPrev={onPrev}
          onNext={onNext}
          prefetchIds={['prev-1', 'next-1']}
        />
      </I18nProvider>,
    );

    const panel = container.querySelector('.neo-panel-projector');
    expect(panel).toBeInTheDocument();
    expect(panel).toHaveClass('max-w-[988px]');
    expect(container.querySelector('.projector-cone')).not.toBeInTheDocument();

    const closeBtn = screen.getByRole('button', { name: 'Close title details' });
    expect(closeBtn).toHaveClass('fixed', 'top-4', 'right-4');
    expect(closeBtn.textContent).toBe('');
    expect(panel?.contains(closeBtn)).toBe(false);

    const projectorToggle = screen.getByRole('button', { name: 'Turn projector light on' });
    expect(projectorToggle).toHaveAttribute('aria-pressed', 'false');
    expect(projectorToggle.textContent).toBe('');
    fireEvent.click(projectorToggle);

    expect(window.localStorage.getItem(PROJECTOR_STORAGE_KEY)).toBe('1');
    expect(screen.getByRole('button', { name: 'Turn projector light off' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );

    await waitFor(() => {
      expect(detailsSpy).toHaveBeenCalledWith('prev-1', 'ES', expect.any(AbortSignal));
      expect(detailsSpy).toHaveBeenCalledWith('next-1', 'ES', expect.any(AbortSignal));
    });

    fireEvent.click(screen.getByRole('button', { name: /Previous title in watchlist/i }));
    fireEvent.click(screen.getByRole('button', { name: /Next title in watchlist/i }));
    fireEvent.keyDown(document, { key: 'ArrowLeft' });
    fireEvent.keyDown(document, { key: 'ArrowRight' });

    expect(onPrev).toHaveBeenCalledTimes(2);
    expect(onNext).toHaveBeenCalledTimes(2);
    unmount();
  });

  it('evicts oldest entries from detailsCache (LRU), expires TTL entries, preloads only primary images, and aborts cancelled prefetches', async () => {
    for (let i = 0; i < MAX_DETAILS_CACHE_ENTRIES + 5; i++) {
      seedMediaDetailsCache(
        {
          ...sampleDetails,
          item: { ...sampleItem, id: `movie-${i}` },
        },
        'ES',
      );
    }

    expect(getMediaDetailsCacheSize()).toBe(MAX_DETAILS_CACHE_ENTRIES);
    expect(getCachedMediaDetails('movie-0', 'ES')).toBeNull();
    expect(getCachedMediaDetails(`movie-${MAX_DETAILS_CACHE_ENTRIES + 4}`, 'ES')).not.toBeNull();

    const nowSpy = vi.spyOn(Date, 'now').mockReturnValue(1_000_000);
    seedMediaDetailsCache({ ...sampleDetails, item: { ...sampleItem, id: 'ttl-item' } }, 'ES');
    nowSpy.mockReturnValue(1_000_000 + DETAILS_CACHE_TTL_MS + 1);
    expect(getCachedMediaDetails('ttl-item', 'ES')).toBeNull();
    nowSpy.mockRestore();

    const createdImageSrcs: string[] = [];
    const OriginalImage = globalThis.Image;
    class MockImage {
      set src(value: string) {
        createdImageSrcs.push(value);
      }
    }
    globalThis.Image = MockImage as unknown as typeof Image;

    try {
      vi.spyOn(api, 'getMediaDetails').mockResolvedValueOnce({
        ...sampleDetails,
        item: { ...sampleItem, id: 'img-check' },
      });
      await act(async () => {
        await prefetchMediaDetails('img-check', 'ES');
      });
      expect(createdImageSrcs).toHaveLength(2);
      expect(createdImageSrcs[0]).toContain(sampleItem.posterPath!);
      expect(createdImageSrcs[1]).toContain(sampleItem.backdropPath!);
    } finally {
      globalThis.Image = OriginalImage;
    }

    let capturedSignal: AbortSignal | undefined;
    vi.spyOn(api, 'getMediaDetails').mockImplementationOnce((_id, _region, signal) => {
      capturedSignal = signal;
      return new Promise(() => {});
    });
    const controller = new AbortController();
    const pending = prefetchMediaDetails('abort-check', 'ES', controller.signal);
    expect(capturedSignal?.aborted).toBe(false);
    controller.abort();
    expect(capturedSignal?.aborted).toBe(true);
    void pending;
  });

  it('renders explanatory hover titles on detailed view metadata, ratings, offers, cast, crew, and studios', async () => {
    const itemWithLanguage: MediaItemResponse = { ...sampleItem, originalLanguage: 'en' };
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...sampleDetails,
      item: itemWithLanguage,
      studios: [
        ...sampleDetails.studios,
        { tmdbCompanyId: 999999, kind: 'PRODUCTION', name: 'about:blank', logoPath: null },
      ],
    });

    render(
      <I18nProvider>
        <TitleViewerModal
          item={itemWithLanguage}
          seen={false}
          inProgress={false}
          isGuest
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    expect(await screen.findByText('Roger Deakins')).toBeInTheDocument();
    expect(screen.getByText('R')).toHaveAttribute('title', 'Content rating (age classification)');
    expect(screen.getByTitle('Country of origin: United States (US)')).toHaveTextContent('US');
    expect(screen.getByText('en')).toHaveAttribute('title', 'Original language: English (en)');
    expect(screen.getByText('Sci-Fi')).toHaveAttribute('title', 'Genre');
    expect(screen.getByText('IMDb 8.0').closest('span[title]')).toHaveAttribute(
      'title',
      'IMDb rating and vote count',
    );
    expect(screen.getByText('Netflix').closest('span[title]')).toHaveAttribute(
      'title',
      'Netflix: available to stream',
    );
    expect(screen.getByRole('link', { name: 'Ryan Gosling TMDB' })).toHaveAttribute(
      'title',
      'Cast member (opens TMDB profile)',
    );
    expect(screen.getByText('Alcon Entertainment')).toHaveAttribute(
      'title',
      'Production studio',
    );
    expect(screen.queryByText('about:blank')).not.toBeInTheDocument();
  });

  it('prioritizes subscribed streaming offers first and highlights them in blue on the golden ticket', async () => {
    const itemWithAllFields: MediaItemResponse = {
      ...sampleItem,
      genres: ['Sci-Fi'],
      originCountry: 'US',
      originalLanguage: 'en',
    };
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...sampleDetails,
      item: itemWithAllFields,
      availability: {
        region: 'ES',
        justWatchLink: 'https://www.justwatch.com/es/pelicula/blade-runner-2049',
        offers: [
          { tmdbProviderId: 8, name: 'Netflix', logoPath: '/n.jpg', offerType: 'SUBSCRIPTION' },
          { tmdbProviderId: 337, name: 'Disney Plus', logoPath: '/d.jpg', offerType: 'SUBSCRIPTION' },
          { tmdbProviderId: 119, name: 'Amazon Prime Video', logoPath: '/a.jpg', offerType: 'SUBSCRIPTION' },
          { tmdbProviderId: 1899, name: 'Max', logoPath: '/m.jpg', offerType: 'SUBSCRIPTION' },
          { tmdbProviderId: 149, name: 'Movistar Plus+', logoPath: '/mv.jpg', offerType: 'SUBSCRIPTION' },
          { tmdbProviderId: 63, name: 'Filmin', logoPath: '/f.jpg', offerType: 'SUBSCRIPTION' },
        ],
      },
    });

    render(
      <I18nProvider>
        <PickCard
          hasWatchlist
          queryValid
          effectiveWatchRegion="ES"
          subscriptions={[
            {
              providerId: 63,
              providerName: 'Filmin',
              regionCode: 'ES',
            },
          ]}
          candidates={[sampleItem]}
          candidateCount={1}
          loading={false}
          spinning={false}
          spinKey={1}
          reelWinner={null}
          picked={sampleItem}
          pickedIsSeen={false}
          spinHistory={[]}
          onPick={vi.fn()}
          onSpinComplete={vi.fn()}
          onSelectFromHistory={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    const filminChip = (await screen.findByText('Filmin')).closest('span[title]') as HTMLElement;
    expect(filminChip).toHaveAttribute('title', 'Filmin: included in your subscription');
    expect(filminChip.className).toContain('border-[#00E5FF]');
    expect(filminChip.className).toContain('text-[#00E5FF]');

    const netflixChip = screen.getByText('Netflix').closest('span[title]') as HTMLElement;
    expect(netflixChip).toHaveAttribute('title', 'Netflix');
    expect(netflixChip.className).toContain('border-purple-400/40');
    expect(netflixChip.className).not.toContain('border-[#00E5FF]');

    const offerNames = Array.from(
      filminChip.parentElement?.querySelectorAll('span[title]') ?? [],
    ).map((el) => el.textContent);
    expect(offerNames[0]).toBe('Filmin');
    expect(offerNames).toHaveLength(5);
  });

  it('shows filled star and Reviewed from userState in TitleViewerModal and allows clicking to review again', async () => {
    const onOpenReview = vi.fn();
    const itemWithAllFields: MediaItemResponse = {
      ...sampleItem,
      genres: ['Sci-Fi'],
      originCountry: 'US',
      originalLanguage: 'en',
    };
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...sampleDetails,
      item: itemWithAllFields,
      userState: {
        seen: true,
        inProgress: false,
        userRating: null,
        lastWatchedAt: '2026-10-15T12:00:00Z',
        containingWatchlistIds: [],
      },
    });

    render(
      <I18nProvider>
        <TitleViewerModal
          item={sampleItem}
          seen
          inProgress={false}
          isGuest={false}
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          onOpenReview={onOpenReview}
        />
      </I18nProvider>,
    );

    const reviewedBtn = await screen.findByRole('button', { name: 'Reviewed' });
    expect(reviewedBtn.className).toContain('bg-[#9B6BFF]');
    expect(reviewedBtn.querySelector('svg')?.getAttribute('class')).toContain('fill-[#090118]');

    fireEvent.click(reviewedBtn);
    expect(onOpenReview).toHaveBeenCalledWith(
      expect.objectContaining({
        id: sampleItem.id,
        lastWatchedAt: '2026-10-15T12:00:00Z',
        userRating: null,
      }),
    );
  });

  it('renders all title tags in a vertically scrollable wrap and filters by tag:<slug> on click', async () => {
    const onSelectTag = vi.fn();
    const onClose = vi.fn();
    const itemWithAllFields: MediaItemResponse = {
      ...sampleItem,
      genres: ['Sci-Fi'],
      originCountry: 'US',
      originalLanguage: 'en',
    };
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...sampleDetails,
      item: itemWithAllFields,
      tags: [
        { slug: 'time-loop', label: 'time loop', source: 'SYSTEM', voteScore: 5 },
        { slug: 'mind-bending', label: 'mind bending', source: 'SYSTEM', voteScore: 2 },
      ],
    });

    render(
      <I18nProvider>
        <TitleViewerModal
          item={sampleItem}
          seen={false}
          inProgress={false}
          isGuest={false}
          watchRegion="ES"
          onClose={onClose}
          onToggleSeen={vi.fn()}
          onSelectTag={onSelectTag}
        />
      </I18nProvider>,
    );

    const timeLoopBtn = await screen.findByRole('button', { name: 'Time Loop' });
    const mindBendingBtn = screen.getByRole('button', { name: 'Mind Bending' });
    const tagsContainer = timeLoopBtn.closest('.flex-wrap');
    expect(tagsContainer).not.toBeNull();
    expect(tagsContainer?.className).toContain('overflow-y-auto');
    expect(mindBendingBtn).toBeInTheDocument();

    fireEvent.click(timeLoopBtn);
    expect(onSelectTag).toHaveBeenCalledWith('time-loop');
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('triggers exact field: catalog searches for genres, cast, crew by job, studios, franchise, country, language, and tags while keeping TMDB person links', async () => {
    const onSearchCatalogField = vi.fn();
    const onClose = vi.fn();
    const itemWithAllFields: MediaItemResponse = {
      ...sampleItem,
      genres: ['Sci-Fi'],
      originCountry: 'US',
      originalLanguage: 'en',
    };
    vi.spyOn(api, 'getMediaDetails').mockResolvedValue({
      ...sampleDetails,
      item: itemWithAllFields,
      franchise: {
        tmdbCollectionId: 399,
        name: 'Predator Collection',
        posterPath: null,
        partNumber: 1,
        totalParts: 5,
      },
      cast: [
        { tmdbPersonId: 101, name: 'Amber Midthunder', billingOrder: 0, profilePath: null },
      ],
      crew: [
        { tmdbPersonId: 202, name: 'Dan Trachtenberg', job: 'DIRECTOR', profilePath: null },
        { tmdbPersonId: 303, name: 'Sarah Schachner', job: 'ORIGINAL_MUSIC_COMPOSER', profilePath: null },
      ],
      studios: [
        { tmdbCompanyId: 404, name: '20th Century Studios', kind: 'PRODUCTION', logoPath: null },
      ],
      tags: [
        { slug: 'time-loop', label: 'time loop', source: 'SYSTEM', voteScore: 5 },
      ],
    });

    render(
      <I18nProvider>
        <TitleViewerModal
          item={itemWithAllFields}
          seen={false}
          inProgress={false}
          isGuest={false}
          watchRegion="ES"
          onClose={onClose}
          onToggleSeen={vi.fn()}
          onSearchCatalogField={onSearchCatalogField}
        />
      </I18nProvider>,
    );

    const castBtn = await screen.findByRole('button', { name: 'Amber Midthunder' });
    const tmdbLink = screen.getByRole('link', { name: 'Amber Midthunder TMDB' });
    expect(tmdbLink).toHaveAttribute('href', 'https://www.themoviedb.org/person/101');

    fireEvent.click(castBtn);
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('actor:"Amber Midthunder"');

    fireEvent.click(screen.getByRole('button', { name: 'Dan Trachtenberg' }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('director:"Dan Trachtenberg"');

    fireEvent.click(screen.getByRole('button', { name: 'Sarah Schachner' }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('composer:"Sarah Schachner"');

    fireEvent.click(screen.getByRole('button', { name: '20th Century Studios' }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('studio:"20th Century Studios"');

    fireEvent.click(screen.getByRole('button', { name: /Predator Collection/i }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('franchise:"Predator Collection"');

    fireEvent.click(screen.getByRole('button', { name: 'US' }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('country:US');

    fireEvent.click(screen.getByRole('button', { name: 'en' }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('lang:en');

    fireEvent.click(screen.getByRole('button', { name: 'Sci-Fi' }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('genre:Sci-Fi');

    fireEvent.click(screen.getByRole('button', { name: 'Time Loop' }));
    expect(onSearchCatalogField).toHaveBeenLastCalledWith('tag:time-loop');
    expect(onClose).not.toHaveBeenCalled();
  });

  it('toggles the Seen button immediately when updateCachedUserState updates cached userState', async () => {
    vi.spyOn(api, 'getMediaDetails').mockResolvedValueOnce({
      ...sampleDetails,
      userState: {
        seen: false,
        inProgress: false,
        userRating: null,
        lastWatchedAt: null,
        containingWatchlistIds: [],
      },
    });

    const onToggleSeen = vi.fn(async (mediaId: string, currentlySeen: boolean) => {
      updateCachedUserState(mediaId, { seen: !currentlySeen, inProgress: false });
    });

    render(
      <I18nProvider>
        <TitleViewerModal
          item={sampleItem}
          seen={false}
          inProgress={false}
          isGuest={false}
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={onToggleSeen}
        />
      </I18nProvider>,
    );

    const markSeenBtn = await screen.findByRole('button', { name: /mark as seen/i });
    expect(markSeenBtn).toHaveAttribute('aria-pressed', 'false');

    fireEvent.click(markSeenBtn);

    await waitFor(() => {
      expect(onToggleSeen).toHaveBeenCalledWith(sampleItem.id, false);
    });
    const seenBtn = await screen.findByRole('button', { name: /^seen$/i });
    expect(seenBtn).toHaveAttribute('aria-pressed', 'true');
  });

  it('renders mobile top-left Back button inside hero and keeps desktop Close hidden on mobile', async () => {
    const onClose = vi.fn();
    render(
      <I18nProvider>
        <TitleViewerModal
          item={sampleItem}
          seen={false}
          inProgress={false}
          isGuest={true}
          watchRegion="ES"
          onClose={onClose}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    const backBtn = screen.getByRole('button', { name: 'Back' });
    expect(backBtn).toHaveClass('sm:hidden', 'top-3', 'left-3');
    const closeBtn = screen.getByRole('button', { name: 'Close title details' });
    expect(closeBtn).toHaveClass('hidden', 'sm:inline-flex');

    fireEvent.click(backBtn);
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('navigates to next/previous title on horizontal swipe gestures', () => {
    const onPrev = vi.fn();
    const onNext = vi.fn();
    render(
      <I18nProvider>
        <TitleViewerModal
          item={sampleItem}
          seen={false}
          inProgress={false}
          isGuest={true}
          watchRegion="ES"
          onClose={vi.fn()}
          onToggleSeen={vi.fn()}
          onPrev={onPrev}
          onNext={onNext}
          hasPrev
          hasNext
        />
      </I18nProvider>,
    );

    const dialog = screen.getByRole('dialog');
    const titleHeading = screen.getByRole('heading', { name: sampleItem.title });

    fireEvent.touchStart(titleHeading, { touches: [{ clientX: 240, clientY: 200 }] });
    fireEvent.touchMove(titleHeading, { touches: [{ clientX: 120, clientY: 205 }] });
    fireEvent.touchEnd(titleHeading, { changedTouches: [{ clientX: 120, clientY: 205 }] });
    expect(onNext).toHaveBeenCalledTimes(1);
    expect(onPrev).not.toHaveBeenCalled();

    fireEvent.touchStart(dialog.querySelector('h2')!, { touches: [{ clientX: 100, clientY: 200 }] });
    fireEvent.touchMove(dialog.querySelector('h2')!, { touches: [{ clientX: 220, clientY: 205 }] });
    fireEvent.touchEnd(dialog.querySelector('h2')!, { changedTouches: [{ clientX: 220, clientY: 205 }] });
    expect(onPrev).toHaveBeenCalledTimes(1);
  });
});
