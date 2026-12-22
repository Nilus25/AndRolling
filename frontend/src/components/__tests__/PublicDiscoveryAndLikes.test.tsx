import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../../api/client';
import { I18nProvider } from '../../i18n';
import { clearPublicTagTreeCache } from '../../hooks/usePublicWatchlistSearch';
import type {
  PublicTagTreeNodeResponse,
  PublicWatchlistHitResponse,
  PublicWatchlistSearchResponse,
} from '../../types/api';
import { LibraryModal } from '../LibraryModal';
import { WatchlistBrowser } from '../WatchlistBrowser';

function makeHit(
  overrides: Partial<PublicWatchlistHitResponse> & { id: string; name: string },
): PublicWatchlistHitResponse {
  return {
    itemCount: 14,
    updatedAt: '2026-06-01T00:00:00Z',
    ownerName: 'cinephile',
    official: false,
    subscriberCount: 5,
    tags: [{ slug: 'noir', label: 'Noir', curated: true }],
    likeCount: 10,
    likedByMe: false,
    liveLinked: false,
    liveOperator: null,
    ...overrides,
  };
}

function createPartialApiClient(overrides: Partial<ApiClient>): ApiClient {
  return {
    searchPublicWatchlists: vi.fn(),
    getPublicTagTree: vi.fn().mockResolvedValue([]),
    toggleWatchlistLike: vi.fn(),
    ...overrides,
  } as unknown as ApiClient;
}

describe('F-43 Scalable Community Public Discovery & Likes', () => {
  beforeEach(() => {
    clearPublicTagTreeCache();
  });

  it('supports sort switching, cursor pagination, tag-tree filtering, Live badge, and optimistic like toggle with rollback', async () => {
    const tagTree: PublicTagTreeNodeResponse[] = [
      {
        slug: 'horror',
        label: 'Horror',
        curated: true,
        watchlistCount: 12,
        children: [
          {
            slug: 'folk-horror',
            label: 'Folk Horror',
            curated: false,
            watchlistCount: 4,
            children: [],
          },
        ],
      },
    ];

    const page1: PublicWatchlistSearchResponse = {
      official: [],
      community: [
        makeHit({
          id: 'wl-1',
          name: 'Midnight Folk Tales',
          likeCount: 12,
          likedByMe: false,
          liveLinked: true,
          liveOperator: 'UNION',
        }),
        makeHit({
          id: 'wl-2',
          name: 'Classic Noir Gems',
          likeCount: 8,
          likedByMe: true,
        }),
      ],
      hasMore: true,
      nextCursor: 'cursor-page-2',
    };

    const page2: PublicWatchlistSearchResponse = {
      official: [],
      community: [
        makeHit({
          id: 'wl-3',
          name: 'Slow Burn Mysteries',
          likeCount: 3,
          likedByMe: false,
        }),
      ],
      hasMore: false,
      nextCursor: null,
    };

    const searchPublicWatchlists = vi
      .fn<ApiClient['searchPublicWatchlists']>()
      .mockImplementation(async (_q, _tag, _limit, _offset, _signal, options) => {
        if (options?.cursor === 'cursor-page-2') {
          return page2;
        }
        return page1;
      });

    const toggleWatchlistLike = vi
      .fn<ApiClient['toggleWatchlistLike']>()
      .mockResolvedValueOnce({ watchlistId: 'wl-1', liked: true, likeCount: 13 })
      .mockRejectedValueOnce(new Error('Server error'));

    const onSyncWatchlistLike = vi.fn();
    const apiClient = createPartialApiClient({
      searchPublicWatchlists,
      getPublicTagTree: vi.fn().mockResolvedValue(tagTree),
      toggleWatchlistLike,
    });

    render(
      <I18nProvider>
        <LibraryModal
          isGuest={false}
          library={null}
          watchlists={[]}
          publicWatchlists={[]}
          virtualLists={[]}
          selectedWatchlistId={null}
          initialTab="search"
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
          onSyncWatchlistLike={onSyncWatchlistLike}
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('Midnight Folk Tales')).toBeInTheDocument();
      expect(screen.getByText('Slow Burn Mysteries')).toBeInTheDocument();
    });

    expect(searchPublicWatchlists).toHaveBeenCalledWith(
      '',
      undefined,
      20,
      0,
      expect.any(AbortSignal),
      { sort: 'MOST_LIKED' },
    );
    expect(searchPublicWatchlists).toHaveBeenCalledWith(
      '',
      undefined,
      20,
      0,
      expect.any(AbortSignal),
      { sort: 'MOST_LIKED', cursor: 'cursor-page-2' },
    );
    expect(screen.getByText('Live')).toBeInTheDocument();

    const likeBtn = screen.getByRole('button', { name: /Like watchlist: Midnight Folk Tales/i });
    fireEvent.click(likeBtn);
    await waitFor(() => {
      expect(toggleWatchlistLike).toHaveBeenCalledWith('wl-1');
      expect(onSyncWatchlistLike).toHaveBeenCalledWith('wl-1', true, 13);
    });
    expect(screen.getByRole('button', { name: /Remove like: Midnight Folk Tales/i })).toHaveTextContent('13');

    fireEvent.click(screen.getByRole('button', { name: /Remove like: Midnight Folk Tales/i }));
    await waitFor(() => {
      expect(screen.getByText('Server error')).toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: /Remove like: Midnight Folk Tales/i })).toHaveTextContent('13');

    fireEvent.click(screen.getByRole('button', { name: 'Newest' }));
    await waitFor(() => {
      expect(searchPublicWatchlists).toHaveBeenCalledWith(
        '',
        undefined,
        20,
        0,
        expect.any(AbortSignal),
        { sort: 'NEWEST' },
      );
    });

    fireEvent.click(screen.getByRole('button', { name: /Browse by tag/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Expand Horror' }));
    fireEvent.click(screen.getByRole('button', { name: /Folk Horror/i }));
    await waitFor(() => {
      expect(searchPublicWatchlists).toHaveBeenCalledWith(
        '',
        'folk-horror',
        20,
        0,
        expect.any(AbortSignal),
        { sort: 'NEWEST' },
      );
    });

    fireEvent.click(screen.getByRole('button', { name: 'Clear tag filter' }));
    await waitFor(() => {
      expect(searchPublicWatchlists).toHaveBeenLastCalledWith(
        '',
        undefined,
        20,
        0,
        expect.any(AbortSignal),
        { sort: 'NEWEST' },
      );
    });
  });

  it('renders read-only like counts in Guest Mode without calling toggleWatchlistLike', async () => {
    const toggleWatchlistLike = vi.fn<ApiClient['toggleWatchlistLike']>();
    const apiClient = createPartialApiClient({
      searchPublicWatchlists: vi.fn().mockResolvedValue({
        official: [makeHit({ id: 'off-1', name: 'All-Timer Movies', official: true, likeCount: 99 })],
        community: [makeHit({ id: 'wl-pub', name: 'Guest Visible List', likeCount: 21 })],
        hasMore: false,
        nextCursor: null,
      }),
      getPublicTagTree: vi.fn().mockResolvedValue([]),
      toggleWatchlistLike,
    });

    render(
      <I18nProvider>
        <LibraryModal
          isGuest
          library={null}
          watchlists={[]}
          publicWatchlists={[]}
          virtualLists={[]}
          selectedWatchlistId={null}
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
          apiClient={apiClient}
        />
      </I18nProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('Guest Visible List')).toBeInTheDocument();
    });
    expect(screen.getByLabelText('99 likes')).toBeInTheDocument();
    expect(screen.getByLabelText('21 likes')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Like watchlist/i })).not.toBeInTheDocument();
    expect(toggleWatchlistLike).not.toHaveBeenCalled();
  });

  it('shows interactive public like pill in WatchlistBrowser when signed in and read-only count for Guests', () => {
    const onToggleLike = vi.fn();
    const { rerender } = render(
      <I18nProvider>
        <WatchlistBrowser
          listTitle="Public Sci-Fi"
          listOwner="alice"
          isPublicWatchlist
          likeCount={7}
          likedByMe={false}
          onToggleLike={onToggleLike}
          items={[]}
          totalItems={0}
          hasMore={false}
          loading={false}
          loadingMore={false}
          sortBy="DEFAULT"
          sortDir="ASC"
          quickSearch=""
          listResetKey="k1"
          onQuickSearchChange={vi.fn()}
          onChangeSort={vi.fn()}
          onLoadMore={vi.fn()}
          onToggleSeen={vi.fn().mockResolvedValue(undefined)}
        />
      </I18nProvider>,
    );

    const browserLikeBtn = screen.getByRole('button', { name: 'Like this watchlist' });
    expect(browserLikeBtn).toHaveTextContent('7');
    fireEvent.click(browserLikeBtn);
    expect(onToggleLike).toHaveBeenCalledTimes(1);

    rerender(
      <I18nProvider>
        <WatchlistBrowser
          listTitle="Public Sci-Fi"
          listOwner="alice"
          isPublicWatchlist
          isGuest
          likeCount={7}
          likedByMe={false}
          items={[]}
          totalItems={0}
          hasMore={false}
          loading={false}
          loadingMore={false}
          sortBy="DEFAULT"
          sortDir="ASC"
          quickSearch=""
          listResetKey="k1"
          onQuickSearchChange={vi.fn()}
          onChangeSort={vi.fn()}
          onLoadMore={vi.fn()}
          onToggleSeen={vi.fn().mockResolvedValue(undefined)}
        />
      </I18nProvider>,
    );

    expect(screen.queryByRole('button', { name: 'Like this watchlist' })).not.toBeInTheDocument();
    expect(screen.getByLabelText('7 likes')).toBeInTheDocument();
  });
});
