import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { WatchlistBar } from '../WatchlistBar';
import { I18nProvider } from '../../i18n';
import type { VirtualWatchlistResponse, WatchlistResponse } from '../../types/api';

function makeWatchlist(overrides: Partial<WatchlistResponse> = {}): WatchlistResponse {
  return {
    id: 'wl-1',
    name: 'Watchlist',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
    owned: true,
    pinned: false,
    ownerName: 'nil',
    itemCount: 10,
    tags: [],
    tagLinks: [],
    updatedAt: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

function renderBar(props: {
  watchlists: WatchlistResponse[];
  publicWatchlists?: WatchlistResponse[];
  virtualLists?: VirtualWatchlistResponse[];
  selectedWatchlistId: string | null;
  onSelectWatchlist?: (id: string | null) => void;
}) {
  return render(
    <I18nProvider>
      <WatchlistBar
        watchlists={props.watchlists}
        publicWatchlists={props.publicWatchlists ?? []}
        virtualLists={props.virtualLists ?? []}
        selectedWatchlistId={props.selectedWatchlistId}
        onSelectWatchlist={props.onSelectWatchlist ?? vi.fn()}
        onSubscribePublic={vi.fn().mockResolvedValue(true)}
        onUnsubscribe={vi.fn().mockResolvedValue(true)}
        stats={null}
      />
    </I18nProvider>,
  );
}

describe('WatchlistBar tree selector', () => {
  it('shows Pinned flat at top and auto-expands only Pinned plus the active category and tag path', () => {
    const pinned = makeWatchlist({ id: 'pin-1', name: 'Friday Night', pinned: true, itemCount: 5 });
    const mineNested = makeWatchlist({
      id: 'mine-1',
      name: 'Criterion 70s',
      itemCount: 12,
      tags: [
        { slug: 'classics', label: 'classics', curated: true },
        { slug: 'french', label: 'french', curated: false },
      ],
      tagLinks: [{ parentSlug: 'classics', childSlug: 'french' }],
    });
    const followed = makeWatchlist({
      id: 'fol-1',
      name: 'Indie Picks',
      owned: false,
      ownerName: 'alice',
      itemCount: 8,
    });
    const official = makeWatchlist({
      id: 'off-1',
      name: 'IMDb Top 250',
      official: true,
      owned: false,
      itemCount: 250,
    });
    const virtualLists: VirtualWatchlistResponse[] = [
      { id: 'virt-seen', kind: 'SEEN', itemCount: 40 },
    ];

    renderBar({
      watchlists: [pinned, mineNested, followed],
      publicWatchlists: [official],
      virtualLists,
      selectedWatchlistId: 'mine-1',
    });

    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));

    expect(screen.getByRole('option', { name: 'Friday Night (5)' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'Criterion 70s (12)' })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: /Indie Picks/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('option', { name: 'IMDb Top 250 (250)' })).not.toBeInTheDocument();
    expect(screen.queryByRole('option', { name: 'Watched (40)' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Virtual/i }));
    expect(screen.getByRole('option', { name: 'Watched (40)' })).toBeInTheDocument();
  });

  it('filters across categories and nested tags with the quick search input and selects a list', () => {
    const onSelectWatchlist = vi.fn();
    const mineNoir = makeWatchlist({
      id: 'mine-noir',
      name: 'Bogart Essentials',
      itemCount: 9,
      tags: [{ slug: 'noir', label: 'noir', curated: true }],
    });
    const officialHorror = makeWatchlist({
      id: 'off-horror',
      name: 'Midnight Screams',
      official: true,
      owned: false,
      itemCount: 30,
      tags: [{ slug: 'horror', label: 'horror', curated: true }],
    });

    renderBar({
      watchlists: [mineNoir],
      publicWatchlists: [officialHorror],
      selectedWatchlistId: null,
      onSelectWatchlist,
    });

    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));
    const searchInput = screen.getByPlaceholderText('Filter watchlists or tags...');

    fireEvent.change(searchInput, { target: { value: 'noir' } });
    expect(screen.getByRole('option', { name: 'Bogart Essentials (9)' })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: 'Midnight Screams (30)' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('option', { name: 'Bogart Essentials (9)' }));
    expect(onSelectWatchlist).toHaveBeenCalledWith('mine-noir');
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));
    fireEvent.change(screen.getByPlaceholderText('Filter watchlists or tags...'), {
      target: { value: 'zzzzz' },
    });
    expect(screen.getByText('No matching watchlists')).toBeInTheDocument();
  });

  it('keeps Mine visible with its tag tree even when all owned watchlists are pinned', () => {
    const pinnedMine = makeWatchlist({
      id: 'mine-pinned',
      name: 'All-Time Sci-Fi',
      pinned: true,
      owned: true,
      itemCount: 15,
      tags: [{ slug: 'sci-fi', label: 'sci-fi', curated: true }],
    });

    renderBar({
      watchlists: [pinnedMine],
      selectedWatchlistId: 'mine-pinned',
    });

    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));

    expect(screen.getByRole('button', { name: /Mine/i })).toBeInTheDocument();
    expect(screen.getByText('sci-fi')).toBeInTheDocument();
    expect(screen.getAllByRole('option', { name: 'All-Time Sci-Fi (15)' })).toHaveLength(2);
  });

  it('renders Official tag tree nodes when official watchlists include tags and tagLinks', () => {
    const official = makeWatchlist({
      id: 'off-1',
      name: 'Criterion Sci-Fi',
      official: true,
      owned: false,
      itemCount: 50,
      tags: [
        { slug: 'awards', label: 'awards', curated: true },
        { slug: 'criterion', label: 'criterion', curated: true },
      ],
      tagLinks: [{ parentSlug: 'awards', childSlug: 'criterion' }],
    });

    renderBar({
      watchlists: [],
      publicWatchlists: [official],
      selectedWatchlistId: null,
    });

    fireEvent.click(screen.getByRole('button', { name: 'Active watchlist' }));
    fireEvent.click(screen.getByRole('button', { name: /Official/i }));

    expect(screen.getByText('awards')).toBeInTheDocument();
    fireEvent.click(screen.getByText('awards'));
    expect(screen.getByText('criterion')).toBeInTheDocument();
    fireEvent.click(screen.getByText('criterion'));
    expect(screen.getByRole('option', { name: 'Criterion Sci-Fi (50)' })).toBeInTheDocument();
  });
});
