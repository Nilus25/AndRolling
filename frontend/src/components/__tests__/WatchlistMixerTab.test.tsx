import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n';
import type {
  VirtualWatchlistResponse,
  WatchlistOperationPreviewResponse,
  WatchlistResponse,
} from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';
import { LibraryModal } from '../LibraryModal';
import { WatchlistBrowser } from '../WatchlistBrowser';
import { WatchlistMixerTab } from '../WatchlistMixerTab';

const MINE: WatchlistResponse[] = [
  {
    id: 'w-mine-1',
    name: 'Weekend Watch',
    itemCount: 3,
    updatedAt: '2026-01-01T00:00:00Z',
    owned: true,
    ownerName: 'You',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
  },
  {
    id: 'w-mine-2',
    name: 'Sci-Fi Queue',
    itemCount: 2,
    updatedAt: '2026-01-01T00:00:00Z',
    owned: true,
    ownerName: 'You',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
  },
];

const OFFICIAL: WatchlistResponse[] = [
  {
    id: 'w-off-1',
    name: 'All-Timer Movies',
    itemCount: 50,
    updatedAt: '2026-01-01T00:00:00Z',
    owned: false,
    ownerName: 'AndRolling',
    visibility: 'PUBLIC',
    shareCode: null,
    official: true,
  },
];

const VIRTUAL: VirtualWatchlistResponse[] = [
  { id: 'virtual:seen', kind: 'SEEN', itemCount: 10 },
];

function makePreview(overrides: Partial<WatchlistOperationPreviewResponse> = {}): WatchlistOperationPreviewResponse {
  return {
    mode: 'COPY',
    sourceACount: 3,
    sourceBCount: 0,
    matchedCount: 3,
    newItemCount: 2,
    duplicateCount: 1,
    truncated: false,
    newItems: [
      {
        id: 'm-1',
        imdbId: 'tt0133093',
        title: 'The Matrix',
        releaseYear: 1999,
        mediaType: 'Movie',
        rating: 8.7,
        posterPath: null,
      },
      {
        id: 'm-2',
        imdbId: 'tt0083658',
        title: 'Blade Runner',
        releaseYear: 1982,
        mediaType: 'Movie',
        rating: 8.1,
        posterPath: null,
      },
    ],
    duplicateItems: [
      {
        id: 'm-3',
        imdbId: 'tt1160419',
        title: 'Dune',
        releaseYear: 2021,
        mediaType: 'Movie',
        rating: 8.0,
        posterPath: null,
      },
    ],
    ...overrides,
  };
}

describe('WatchlistMixerTab & F-16 Entry Points', () => {
  it('previews diff, excludes unchecked titles, swaps A/B in Difference, and applies operation', async () => {
    const previewMock = vi.fn().mockResolvedValue(makePreview());
    const apiMock = { previewWatchlistOperation: previewMock } as unknown as ApiClient;
    const onApplyOperation = vi.fn().mockResolvedValue({
      watchlist: { ...MINE[0], id: 'w-new', name: 'Mixed Gems', itemCount: 1 },
      createdNewWatchlist: true,
      addedMediaIds: ['m-1'],
      skippedDuplicateCount: 0,
      excludedCount: 1,
    });
    const onAppliedClose = vi.fn();

    render(
      <I18nProvider>
        <WatchlistMixerTab
          mineLists={MINE}
          subscribedLists={[]}
          officialLists={OFFICIAL}
          virtualLists={VIRTUAL}
          selectedWatchlistId="w-mine-1"
          onApplyOperation={onApplyOperation}
          onAppliedClose={onAppliedClose}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('radio', { name: 'Difference (A \\ B)' }));
    const selectA = screen.getByLabelText('Source list A') as HTMLSelectElement;
    const selectB = screen.getByLabelText('Source list B') as HTMLSelectElement;
    expect(selectA.value).toBe('w-mine-1');
    expect(selectB.value).toBe('w-mine-2');

    fireEvent.click(screen.getByRole('button', { name: 'Swap List A and List B' }));
    expect(selectA.value).toBe('w-mine-2');
    expect(selectB.value).toBe('w-mine-1');

    fireEvent.click(screen.getByRole('button', { name: 'Existing watchlist' }));
    fireEvent.click(screen.getByRole('button', { name: 'Preview diff' }));

    await waitFor(() => expect(previewMock).toHaveBeenCalledTimes(1));
    expect(screen.getByText('The Matrix')).toBeInTheDocument();
    expect(screen.getByText('Blade Runner')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Already in target (1)' }));
    expect(screen.getByText('Dune')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'New titles (2)' }));
    const checkboxes = screen.getAllByRole('checkbox');
    expect(checkboxes).toHaveLength(2);
    fireEvent.click(checkboxes[1]);

    const applyBtn = screen.getByRole('button', { name: 'Add to watchlist (1)' });
    fireEvent.click(applyBtn);

    await waitFor(() => expect(onApplyOperation).toHaveBeenCalledTimes(1));
    expect(onApplyOperation).toHaveBeenCalledWith(
      expect.objectContaining({
        mode: 'DIFFERENCE',
        sourceA: 'w-mine-2',
        sourceB: 'w-mine-1',
        targetWatchlistId: 'w-mine-1',
        excludedMediaIds: ['m-2'],
      }),
    );
    expect(onAppliedClose).toHaveBeenCalledTimes(1);
  });

  it('auto-previews when opened with FILTER_SLICE preset', async () => {
    const previewMock = vi.fn().mockResolvedValue(
      makePreview({ mode: 'FILTER_SLICE', duplicateCount: 0, duplicateItems: [] }),
    );
    const apiMock = { previewWatchlistOperation: previewMock } as unknown as ApiClient;

    render(
      <I18nProvider>
        <WatchlistMixerTab
          mineLists={MINE}
          subscribedLists={[]}
          officialLists={OFFICIAL}
          virtualLists={VIRTUAL}
          selectedWatchlistId="w-mine-1"
          preset={{ mode: 'FILTER_SLICE', sourceAId: 'w-off-1', autoPreview: true }}
          filter={{ ...EMPTY_FILTER, genres: ['Sci-Fi'] }}
          quickSearch="blade"
          onApplyOperation={vi.fn()}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    await waitFor(() => expect(previewMock).toHaveBeenCalledTimes(1));
    expect(previewMock).toHaveBeenCalledWith(
      expect.objectContaining({
        mode: 'FILTER_SLICE',
        sourceA: 'w-off-1',
        filter: expect.objectContaining({
          genres: ['Sci-Fi'],
          quickSearch: 'blade',
        }),
      }),
      expect.any(AbortSignal),
    );
  });

  it('exposes Watchlist mixer tab in LibraryModal and Save filtered list button in WatchlistBrowser', () => {
    const onSaveFilteredSlice = vi.fn();
    render(
      <I18nProvider>
        <WatchlistBrowser
          items={[
            {
              item: {
                id: 'm-1',
                imdbId: 'tt0133093',
                title: 'The Matrix',
                originalTitle: null,
                director: 'Wachowski',
                releaseYear: 1999,
                rating: 8.7,
                runtimeMinutes: 136,
                numVotes: 2000000,
                mediaType: 'Movie',
                imdbUrl: 'https://www.imdb.com/title/tt0133093/',
                genres: ['Sci-Fi'],
              },
              seen: false,
            },
          ]}
          totalItems={1}
          hasMore={false}
          loading={false}
          loadingMore={false}
          sortBy="DEFAULT"
          sortDir="DESC"
          quickSearch=""
          listResetKey="k"
          isGuest={false}
          onSaveFilteredSlice={onSaveFilteredSlice}
          onQuickSearchChange={vi.fn()}
          onChangeSort={vi.fn()}
          onLoadMore={vi.fn()}
          onToggleSeen={vi.fn()}
        />
      </I18nProvider>,
    );

    const saveBtn = screen.getByRole('button', { name: 'Save filtered list' });
    fireEvent.click(saveBtn);
    expect(onSaveFilteredSlice).toHaveBeenCalledTimes(1);

    render(
      <I18nProvider>
        <LibraryModal
          isGuest={false}
          library={{ mine: MINE, subscribed: [], official: OFFICIAL, virtualLists: VIRTUAL }}
          watchlists={MINE}
          publicWatchlists={OFFICIAL}
          virtualLists={VIRTUAL}
          selectedWatchlistId="w-mine-1"
          onClose={vi.fn()}
          onSelectWatchlist={vi.fn()}
          onSelectPublicHit={vi.fn()}
          onPinWatchlist={vi.fn().mockResolvedValue(true)}
          onRenameWatchlist={vi.fn().mockResolvedValue(true)}
          onCloneWatchlist={vi.fn().mockResolvedValue(true)}
          onDeleteWatchlist={vi.fn().mockResolvedValue(true)}
          onSetWatchlistTags={vi.fn().mockResolvedValue(true)}
          onSubscribeByCode={vi.fn().mockResolvedValue(true)}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          onApplyWatchlistOperation={vi.fn()}
        />
      </I18nProvider>,
    );

    const mixerTabBtn = screen.getByRole('button', { name: 'Watchlist mixer' });
    fireEvent.click(mixerTabBtn);
    expect(screen.getByRole('radio', { name: 'Union (A ∪ B)' })).toBeInTheDocument();
  });
});
