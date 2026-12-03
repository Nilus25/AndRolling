import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { MediaItemResponse } from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';
import { FilterPanel } from '../FilterPanel';
import { PickCard } from '../PickCard';
import { WatchlistRow } from '../WatchlistRow';

function makeItem(mediaType: string, id = 'media-1', title = 'Breaking Bad'): MediaItemResponse {
  return {
    id,
    imdbId: 'tt0903747',
    title,
    originalTitle: null,
    director: 'Vince Gilligan',
    releaseYear: 2008,
    rating: 9.5,
    runtimeMinutes: 49,
    numVotes: 2100000,
    mediaType,
    imdbUrl: 'https://www.imdb.com/title/tt0903747/',
    genres: ['Drama'],
  };
}

describe('F-13 Episodic Progress UI', () => {
  it('shows Start/Started toggle in WatchlistRow only for episodic unseen items when signed in', () => {
    const onToggleProgress = vi.fn().mockResolvedValue(undefined);
    const { rerender } = render(
      <WatchlistRow
        item={makeItem('TV Series')}
        seen={false}
        inProgress={false}
        onToggleSeen={vi.fn()}
        onToggleProgress={onToggleProgress}
      />,
    );

    const startBtn = screen.getByRole('button', { name: /Mark Breaking Bad started/i });
    fireEvent.click(startBtn);
    expect(onToggleProgress).toHaveBeenCalledWith('media-1', false);

    rerender(
      <WatchlistRow
        item={makeItem('TV Mini Series')}
        seen={false}
        inProgress
        onToggleSeen={vi.fn()}
        onToggleProgress={onToggleProgress}
      />,
    );
    expect(screen.getByRole('button', { name: /Clear started on Breaking Bad/i })).toHaveAttribute(
      'aria-pressed',
      'true',
    );

    rerender(
      <WatchlistRow
        item={makeItem('Movie')}
        seen={false}
        inProgress={false}
        onToggleSeen={vi.fn()}
        onToggleProgress={onToggleProgress}
      />,
    );
    expect(screen.queryByRole('button', { name: /started/i })).toBeNull();

    rerender(
      <WatchlistRow
        item={makeItem('TV Series')}
        seen
        inProgress={false}
        onToggleSeen={vi.fn()}
        onToggleProgress={onToggleProgress}
      />,
    );
    expect(screen.queryByRole('button', { name: /started/i })).toBeNull();

    rerender(
      <WatchlistRow
        item={makeItem('TV Series')}
        seen={false}
        inProgress={false}
        isGuest
        onToggleSeen={vi.fn()}
        onToggleProgress={onToggleProgress}
      />,
    );
    expect(screen.queryByRole('button', { name: /started/i })).toBeNull();
  });

  it('shows Start/Started toggle on PickCard only for episodic unseen items when signed in', () => {
    const onToggleProgress = vi.fn().mockResolvedValue(undefined);
    const { rerender } = render(
      <PickCard
        hasWatchlist
        queryValid
        candidates={[]}
        candidateCount={1}
        loading={false}
        spinning={false}
        spinKey={0}
        reelWinner={null}
        picked={makeItem('TV Series')}
        pickedIsSeen={false}
        pickedIsInProgress={false}
        spinHistory={[]}
        onPick={vi.fn()}
        onSpinComplete={vi.fn()}
        onSelectFromHistory={vi.fn()}
        onToggleSeen={vi.fn()}
        onToggleProgress={onToggleProgress}
      />,
    );

    const startBtn = screen.getByRole('button', { name: 'Started' });
    fireEvent.click(startBtn);
    expect(onToggleProgress).toHaveBeenCalledWith('media-1', false);

    rerender(
      <PickCard
        hasWatchlist
        queryValid
        isGuest
        candidates={[]}
        candidateCount={1}
        loading={false}
        spinning={false}
        spinKey={0}
        reelWinner={null}
        picked={makeItem('TV Series')}
        pickedIsSeen={false}
        pickedIsInProgress={false}
        spinHistory={[]}
        onPick={vi.fn()}
        onSpinComplete={vi.fn()}
        onSelectFromHistory={vi.fn()}
        onToggleSeen={vi.fn()}
        onToggleProgress={onToggleProgress}
      />,
    );
    expect(screen.queryByRole('button', { name: 'Started' })).toBeNull();
  });

  it('shows Started Only filter toggle inside Filters drawer only when signed in', () => {
    const onChange = vi.fn();
    const { rerender } = render(
      <FilterPanel
        filter={EMPTY_FILTER}
        metadata={{ genres: ['Drama'], mediaTypes: ['TV Series'], minYear: 1980 }}
        flavor="NETFLIX_AND_CHILL"
        onChange={onChange}
        onReset={vi.fn()}
      />,
    );

    expect(screen.queryByRole('button', { name: 'Started only' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: /Filters/i }));

    const startedOnlyBtn = screen.getByRole('button', { name: 'Started only' });
    fireEvent.click(startedOnlyBtn);
    expect(onChange).toHaveBeenCalledWith({ ...EMPTY_FILTER, startedOnly: true });

    rerender(
      <FilterPanel
        filter={EMPTY_FILTER}
        metadata={{ genres: ['Drama'], mediaTypes: ['TV Series'], minYear: 1980 }}
        flavor="NETFLIX_AND_CHILL"
        isGuest
        onChange={onChange}
        onReset={vi.fn()}
      />,
    );
    expect(screen.queryByRole('button', { name: 'Started only' })).toBeNull();
  });
});
