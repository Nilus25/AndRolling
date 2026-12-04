import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import type { ApiClient } from '../../api/client';
import { LibraryModal } from '../LibraryModal';

function makeApiMock(): Partial<ApiClient> {
  return {
    searchPublicWatchlists: vi.fn().mockResolvedValue({
      official: [
        {
          id: 'off-1',
          name: 'All-Timer Movies',
          itemCount: 100,
          updatedAt: '2026-01-01T00:00:00Z',
          ownerName: 'And... Rolling!',
          official: true,
          subscriberCount: 42,
          tags: [{ slug: 'classics', label: 'Classics' }],
        },
      ],
      community: [
        {
          id: 'pub-1',
          name: '90s Sci-Fi Gems',
          itemCount: 25,
          updatedAt: '2026-01-01T00:00:00Z',
          ownerName: 'alice',
          official: false,
          subscriberCount: 7,
          tags: [{ slug: 'sci-fi', label: 'Sci-Fi' }],
        },
      ],
      hasMore: true,
    }),
    searchWatchlistTags: vi.fn().mockResolvedValue([{ slug: 'cozy', label: 'Cozy' }]),
  };
}

describe('LibraryModal', () => {
  it('renders tree with Mine, Subscribed, Official, Virtual and supports keyboard navigation', () => {
    const apiMock = makeApiMock() as ApiClient;
    render(
      <I18nProvider>
        <LibraryModal
          isGuest={false}
          library={{
            mine: [
              {
                id: 'w-1',
                name: 'Weekend Watch',
                itemCount: 12,
                updatedAt: '2026-01-01T00:00:00Z',
                owned: true,
                ownerName: 'You',
                visibility: 'PRIVATE',
                shareCode: null,
                official: false,
                pinned: true,
                tags: [],
              },
            ],
            subscribed: [],
            official: [],
            virtualLists: [
              { id: 'virtual:seen', kind: 'SEEN', itemCount: 5 },
              { id: 'virtual:in-progress', kind: 'IN_PROGRESS', itemCount: 2 },
              { id: 'virtual:reviewed', kind: 'REVIEWED', itemCount: 3 },
            ],
          }}
          watchlists={[]}
          publicWatchlists={[]}
          virtualLists={[]}
          selectedWatchlistId="w-1"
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
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    const tree = screen.getByRole('tree');
    expect(tree).toBeInTheDocument();
    expect(screen.getByText('Weekend Watch')).toBeInTheDocument();
    expect(screen.getByText('Watched')).toBeInTheDocument();
    expect(screen.getByText('In progress')).toBeInTheDocument();
    expect(screen.getByText('Reviewed')).toBeInTheDocument();

    const treeItems = screen.getAllByRole('treeitem');
    treeItems[0].focus();
    fireEvent.keyDown(treeItems[0], { key: 'ArrowDown' });
    expect(document.activeElement).toBe(treeItems[1]);
  });

  it('shows read-only public search for guests and loads results', async () => {
    const apiMock = makeApiMock() as ApiClient;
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
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    expect(screen.queryByRole('tree')).not.toBeInTheDocument();
    expect(screen.queryByPlaceholderText('Paste share code to follow...')).not.toBeInTheDocument();
    await waitFor(() => {
      expect(screen.getByText('90s Sci-Fi Gems')).toBeInTheDocument();
    });
    expect(screen.queryByLabelText('Clone')).not.toBeInTheDocument();
    expect(screen.getByText('Load more')).toBeInTheDocument();
  });

  it('allows authenticated users to follow by share code from the public search tab', async () => {
    const apiMock = makeApiMock() as ApiClient;
    const onSubscribeByCode = vi.fn().mockResolvedValue(true);
    render(
      <I18nProvider>
        <LibraryModal
          isGuest={false}
          library={{ mine: [], subscribed: [], official: [], virtualLists: [] }}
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
          onSubscribeByCode={onSubscribeByCode}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Public search' }));
    const input = screen.getByPlaceholderText('Paste share code to follow...');
    fireEvent.change(input, { target: { value: 'SHARE-123' } });
    fireEvent.click(screen.getByRole('button', { name: 'Follow' }));

    await waitFor(() => {
      expect(onSubscribeByCode).toHaveBeenCalledWith('SHARE-123');
    });
    await waitFor(() => {
      expect((input as HTMLInputElement).value).toBe('');
    });
  });

  it('groups untagged lists under General and renders multi-parent tag dependency trees', async () => {
    const apiMock = makeApiMock() as ApiClient;
    const onSetWatchlistTags = vi.fn().mockResolvedValue(true);
    render(
      <I18nProvider>
        <LibraryModal
          isGuest={false}
          library={{
            mine: [
              {
                id: 'w-general',
                name: 'Weekend Watch',
                itemCount: 4,
                updatedAt: '2026-01-01T00:00:00Z',
                owned: true,
                ownerName: 'You',
                visibility: 'PRIVATE',
                shareCode: null,
                official: false,
                pinned: false,
                tags: [],
                tagLinks: [],
              },
              {
                id: 'w-spec',
                name: 'Speculative',
                itemCount: 8,
                updatedAt: '2026-01-01T00:00:00Z',
                owned: true,
                ownerName: 'You',
                visibility: 'PRIVATE',
                shareCode: null,
                official: false,
                pinned: false,
                tags: [
                  { slug: 'fantasy', label: 'Fantasy', curated: true },
                  { slug: 'sci-fi', label: 'Sci-Fi', curated: true },
                  { slug: 'cyberpunk', label: 'Cyberpunk', curated: false },
                ],
                tagLinks: [
                  { parentSlug: 'fantasy', childSlug: 'cyberpunk' },
                  { parentSlug: 'sci-fi', childSlug: 'cyberpunk' },
                ],
              },
            ],
            subscribed: [],
            official: [],
            virtualLists: [],
          }}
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
          onSetWatchlistTags={onSetWatchlistTags}
          onSubscribeByCode={vi.fn().mockResolvedValue(true)}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    expect(screen.getByRole('treeitem', { name: /^General/i })).toBeInTheDocument();
    expect(screen.queryByText('Untagged')).not.toBeInTheDocument();
    expect(screen.getByRole('treeitem', { name: /^Fantasy/i })).toBeInTheDocument();
    expect(screen.getByRole('treeitem', { name: /^Sci-Fi/i })).toBeInTheDocument();
    expect(screen.getAllByRole('treeitem', { name: /^Cyberpunk/i })).toHaveLength(2);
    expect(screen.getAllByText('Speculative')).toHaveLength(2);

    const tagButtons = screen.getAllByLabelText('Tags');
    fireEvent.click(tagButtons[tagButtons.length - 1]);
    await waitFor(() => {
      expect(screen.getByText('Genres')).toBeInTheDocument();
    });
    expect(apiMock.searchWatchlistTags).toHaveBeenCalledWith('', 30, expect.any(AbortSignal));
  });
});
