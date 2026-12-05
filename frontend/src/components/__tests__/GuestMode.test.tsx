import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { MediaItemResponse, WatchlistResponse } from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';
import { AuthPanel } from '../AuthPanel';
import { FilterPanel } from '../FilterPanel';
import { GuestInfoPanel } from '../GuestInfoPanel';
import { PickCard } from '../PickCard';
import { WatchlistBar } from '../WatchlistBar';
import { WatchlistBrowser } from '../WatchlistBrowser';
import { WatchlistRow } from '../WatchlistRow';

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

function makeWatchlist(overrides: Partial<WatchlistResponse> & { id: string; name: string }): WatchlistResponse {
  return {
    itemCount: 25,
    updatedAt: '2026-01-01T00:00:00Z',
    owned: false,
    ownerName: 'system',
    visibility: 'PUBLIC',
    shareCode: null,
    official: false,
    ...overrides,
  };
}

describe('Guest Mode & Public Watchlists UI', () => {
  it('AuthPanel supports initialMode and Enter as Guest CTA', () => {
    const onEnterAsGuest = vi.fn();
    render(
      <AuthPanel
        initialMode="register"
        onLogin={vi.fn()}
        onRegister={vi.fn()}
        onEnterAsGuest={onEnterAsGuest}
        error={null}
      />,
    );

    expect(screen.getByRole('button', { name: 'Create Account' })).toBeInTheDocument();
    const guestBtn = screen.getByRole('button', { name: /Try Guest Mode/i });
    expect(
      screen.getByText('Explore a pre-loaded classic watchlist with no account required.'),
    ).toBeInTheDocument();

    fireEvent.click(guestBtn);
    expect(onEnterAsGuest).toHaveBeenCalledTimes(1);
  });

  it('GuestInfoPanel opens auth in register or login mode', () => {
    const onOpenAuth = vi.fn();
    render(<GuestInfoPanel onOpenAuth={onOpenAuth} />);

    expect(screen.getByText('Guest Mode')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }));
    fireEvent.click(screen.getByRole('button', { name: /Sign In/i }));

    expect(onOpenAuth).toHaveBeenNthCalledWith(1, 'register');
    expect(onOpenAuth).toHaveBeenNthCalledWith(2, 'login');
  });

  it('FilterPanel and QueryConstructor hide seen controls in guest mode', () => {
    render(
      <FilterPanel
        metadata={{ genres: ['Drama'], mediaTypes: ['Movie'], minYear: 1920 }}
        filter={EMPTY_FILTER}
        flavor="NETFLIX_AND_CHILL"
        isGuest
        onChange={vi.fn()}
        onReset={vi.fn()}
      />,
    );

    expect(screen.queryByRole('button', { name: /Include Seen|Unseen Only/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Filters/i }));
    fireEvent.click(screen.getByRole('button', { name: /Query Constructor/i }));

    expect(screen.queryByRole('button', { name: 'unseen' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'seen' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'AND' })).toBeInTheDocument();
  });

  it('PickCard hides Mark as Seen button in guest mode while keeping Details', () => {
    const item = makeMediaItem();
    render(
      <PickCard
        hasWatchlist
        queryValid
        isGuest
        candidates={[item]}
        candidateCount={1}
        loading={false}
        spinning={false}
        spinKey={0}
        reelWinner={null}
        picked={item}
        pickedIsSeen={false}
        spinHistory={[]}
        onPick={vi.fn()}
        onSpinComplete={vi.fn()}
        onSelectFromHistory={vi.fn()}
        onToggleSeen={vi.fn()}
        onOpenDetails={vi.fn()}
      />,
    );

    expect(screen.getByRole('button', { name: 'Details' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Open IMDb/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Mark as Seen|Seen/i })).not.toBeInTheDocument();
  });

  it('PickCard does not render Open IMDb even when imdbUrl is null', () => {
    const tmdbOnly = { ...makeMediaItem('tt0111161', 'TMDB Only Title'), imdbId: null, imdbUrl: null };
    render(
      <PickCard
        hasWatchlist
        queryValid
        isGuest={false}
        candidates={[tmdbOnly]}
        candidateCount={1}
        loading={false}
        spinning={false}
        spinKey={0}
        reelWinner={null}
        picked={tmdbOnly}
        pickedIsSeen={false}
        spinHistory={[]}
        onPick={vi.fn()}
        onSpinComplete={vi.fn()}
        onSelectFromHistory={vi.fn()}
        onToggleSeen={vi.fn()}
      />,
    );

    expect(screen.queryByRole('link', { name: /Open IMDb/i })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Mark as Seen/i })).toBeInTheDocument();
  });

  it('WatchlistBrowser hides UNSEEN sort option in guest mode', () => {
    render(
      <WatchlistBrowser
        items={[{ item: makeMediaItem(), seen: false }]}
        totalItems={1}
        hasMore={false}
        loading={false}
        loadingMore={false}
        sortBy="DEFAULT"
        sortDir="DESC"
        quickSearch=""
        listResetKey="k"
        isGuest
        onQuickSearchChange={vi.fn()}
        onChangeSort={vi.fn()}
        onLoadMore={vi.fn()}
        onToggleSeen={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: /Sort/i }));
    expect(screen.queryByRole('option', { name: 'Unseen First' })).not.toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'Rating' })).toBeInTheDocument();
  });

  it('WatchlistRow hides Mark/Seen button in guest mode', () => {
    const item = makeMediaItem();
    const { rerender } = render(
      <WatchlistRow item={item} seen={false} isGuest onToggleSeen={vi.fn()} />,
    );
    expect(screen.queryByRole('button', { name: /Mark/i })).not.toBeInTheDocument();

    rerender(<WatchlistRow item={item} seen={false} isGuest={false} onToggleSeen={vi.fn()} />);
    expect(screen.getByRole('button', { name: /Mark The Shawshank Redemption seen/i })).toBeInTheDocument();
  });

  it('WatchlistBar gates guest controls and shows Public optgroup with Follow action for authenticated users', () => {
    const official = makeWatchlist({ id: 'pub-1', name: 'IMDb Top 250', official: true, itemCount: 250 });
    const community = makeWatchlist({ id: 'pub-2', name: 'Indie Gems', official: false, ownerName: 'bob' });

    const { rerender } = render(
      <WatchlistBar
        watchlists={[]}
        publicWatchlists={[official]}
        selectedWatchlistId="pub-1"
        isGuest
        onSelectWatchlist={vi.fn()}
        onSubscribePublic={vi.fn()}
        onUnsubscribe={vi.fn()}
        stats={{ total: 250, unseenCount: 250, avgRating: '8.3', topGenre: 'Drama' }}
      />,
    );

    expect(screen.queryByRole('button', { name: /Follow/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Import/i })).not.toBeInTheDocument();
    expect(screen.getByText('Matching')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));
    expect(screen.getByRole('option', { name: 'IMDb Top 250 (250)' })).toBeInTheDocument();

    const onSubscribePublic = vi.fn().mockResolvedValue(true);
    rerender(
      <WatchlistBar
        watchlists={[]}
        publicWatchlists={[official, community]}
        selectedWatchlistId="pub-1"
        isGuest={false}
        onSelectWatchlist={vi.fn()}
        onSubscribePublic={onSubscribePublic}
        onUnsubscribe={vi.fn()}
        stats={{ total: 250, unseenCount: 250, avgRating: '8.3', topGenre: 'Drama' }}
      />,
    );

    expect(screen.getByRole('option', { name: 'IMDb Top 250 (250)' })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: /Indie Gems/i })).not.toBeInTheDocument();
    expect(screen.queryByTitle('Follow public watchlist')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));

    rerender(
      <WatchlistBar
        watchlists={[]}
        publicWatchlists={[official, community]}
        selectedWatchlistId="pub-2"
        isGuest={false}
        onSelectWatchlist={vi.fn()}
        onSubscribePublic={onSubscribePublic}
        onUnsubscribe={vi.fn()}
        stats={{ total: 40, unseenCount: 40, avgRating: '7.9', topGenre: 'Drama' }}
      />,
    );

    const followCommunityBtn = screen.getByTitle('Follow public watchlist');
    fireEvent.click(followCommunityBtn);
    expect(onSubscribePublic).toHaveBeenCalledWith('pub-2');
  });
});
