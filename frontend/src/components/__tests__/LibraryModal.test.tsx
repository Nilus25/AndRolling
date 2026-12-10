import { act, render, screen, fireEvent, waitFor } from '@testing-library/react';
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
                id: 'w-classics',
                name: 'All-Timer Movies',
                itemCount: 50,
                updatedAt: '2026-01-01T00:00:00Z',
                owned: true,
                ownerName: 'You',
                visibility: 'PRIVATE',
                shareCode: null,
                official: false,
                pinned: false,
                tags: [
                  { slug: 'general', label: 'general', curated: true },
                  { slug: 'classics', label: 'classics', curated: true },
                ],
                tagLinks: [{ parentSlug: 'general', childSlug: 'classics' }],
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

    const generalItem = screen.getByRole('treeitem', { name: /^general/i });
    const fantasyItem = screen.getByRole('treeitem', { name: /^Fantasy/i });
    expect(generalItem).toBeInTheDocument();
    expect(generalItem.compareDocumentPosition(fantasyItem) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getAllByRole('treeitem', { name: /^general/i })).toHaveLength(1);
    expect(screen.getByRole('treeitem', { name: /^classics/i })).toBeInTheDocument();
    expect(screen.queryByText('Untagged')).not.toBeInTheDocument();
    expect(screen.getByRole('treeitem', { name: /^Fantasy/i })).toBeInTheDocument();
    expect(screen.getByRole('treeitem', { name: /^Sci-Fi/i })).toBeInTheDocument();
    expect(screen.getAllByRole('treeitem', { name: /^Cyberpunk/i })).toHaveLength(2);
    expect(screen.getAllByText('Speculative')).toHaveLength(2);

    const tagButtons = screen.getAllByLabelText('Tags');
    fireEvent.click(tagButtons[0]);
    await waitFor(() => {
      expect(screen.getByText('Featured tags')).toBeInTheDocument();
    });
    expect(apiMock.searchWatchlistTags).toHaveBeenCalledWith('', 200, expect.any(AbortSignal));
  });

  it('supports importing a CSV, updating CSV, and toggling visibility inside Manage watchlists', async () => {
    const apiMock = makeApiMock() as ApiClient;
    const onImportWatchlist = vi.fn().mockResolvedValue(true);
    const onUpdateWatchlistCsv = vi.fn().mockResolvedValue(true);
    const onChangeVisibility = vi.fn().mockResolvedValue(true);

    render(
      <I18nProvider>
        <LibraryModal
          isGuest={false}
          library={{
            mine: [
              {
                id: 'w-1',
                name: 'My Sci-Fi',
                itemCount: 12,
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
          onImportWatchlist={onImportWatchlist}
          onUpdateWatchlistCsv={onUpdateWatchlistCsv}
          onChangeVisibility={onChangeVisibility}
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

    expect(screen.getByText('Manage watchlists')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Import CSV' }));
    fireEvent.change(screen.getByLabelText('New watchlist name'), { target: { value: 'New List' } });
    const csvFile = new File(['Const\ntt0133093\n'], 'watchlist.csv', { type: 'text/csv' });
    const importFileInput = document.querySelector('form input[type="file"]') as HTMLInputElement;
    fireEvent.change(importFileInput, { target: { files: [csvFile] } });
    fireEvent.click(screen.getByRole('button', { name: 'Upload Watchlist' }));

    await waitFor(() => {
      expect(onImportWatchlist).toHaveBeenCalledWith('New List', csvFile);
    });

    fireEvent.click(screen.getByRole('button', { name: 'public' }));
    await waitFor(() => {
      expect(onChangeVisibility).toHaveBeenCalledWith('w-1', 'PUBLIC');
    });

    fireEvent.click(screen.getByRole('button', { name: 'Update My Sci-Fi from CSV' }));
    const updateInput = screen.getByLabelText('Update watchlist CSV file') as HTMLInputElement;
    fireEvent.change(updateInput, { target: { files: [csvFile] } });
    await waitFor(() => {
      expect(onUpdateWatchlistCsv).toHaveBeenCalledWith('w-1', csvFile);
    });
  });

  it('previews a new watchlist CSV upload with personal rating options when previewWatchlistImport is available', async () => {
    const apiMock = {
      ...makeApiMock(),
      previewWatchlistImport: vi.fn().mockResolvedValue({
        totalRows: 2,
        matchedInCatalog: 2,
        needsExternalLookup: 0,
        hasPersonalData: true,
        watchStatusToAdd: 2,
        ratingsToAdd: 2,
        ratingsToUpdate: 0,
        reviewsToAdd: 2,
        skippedItems: [],
      }),
    } as unknown as ApiClient;
    const onImportWatchlist = vi.fn().mockResolvedValue(true);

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
          onImportWatchlist={onImportWatchlist}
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

    fireEvent.click(screen.getByRole('button', { name: 'Import CSV' }));
    fireEvent.change(screen.getByLabelText('New watchlist name'), { target: { value: 'Rated Picks' } });
    const csvFile = new File(['Const,Your Rating\ntt0133093,9\n'], 'rated.csv', { type: 'text/csv' });
    const importFileInput = document.querySelector('form input[type="file"]') as HTMLInputElement;
    fireEvent.change(importFileInput, { target: { files: [csvFile] } });

    expect(await screen.findByText(/2 in catalog/i)).toBeInTheDocument();
    expect(screen.getByText(/Apply ratings and Seen status/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('checkbox', { name: /Overwrite existing ratings/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Upload Watchlist' }));

    await waitFor(() => {
      expect(onImportWatchlist).toHaveBeenCalledWith('Rated Picks', csvFile, {
        applyPersonalData: true,
        overwriteConflicts: true,
      });
    });
  });

  it('opens mobile watchlist settings sub-view and supports rename, visibility, tags, back, and delete', async () => {
    const apiMock = makeApiMock() as ApiClient;
    const onRenameWatchlist = vi.fn().mockResolvedValue(true);
    const onChangeVisibility = vi.fn().mockResolvedValue(true);
    const onCloneWatchlist = vi.fn().mockResolvedValue(true);
    const onSetWatchlistTags = vi.fn().mockResolvedValue(true);
    const onDeleteWatchlist = vi.fn().mockResolvedValue(true);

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
                pinned: false,
                tags: [],
                tagLinks: [],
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
          onChangeVisibility={onChangeVisibility}
          onRenameWatchlist={onRenameWatchlist}
          onCloneWatchlist={onCloneWatchlist}
          onDeleteWatchlist={onDeleteWatchlist}
          onSetWatchlistTags={onSetWatchlistTags}
          onSubscribeByCode={vi.fn().mockResolvedValue(true)}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Watchlist settings: Weekend Watch' }));

    expect(screen.getByRole('button', { name: 'Back' })).toBeInTheDocument();

    const renameInput = screen.getByLabelText('Rename') as HTMLInputElement;
    fireEvent.change(renameInput, { target: { value: 'Friday Favorites' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save name' }));
    await waitFor(() => {
      expect(onRenameWatchlist).toHaveBeenCalledWith('w-1', 'Weekend Watch', 'Friday Favorites');
    });

    fireEvent.click(screen.getByRole('button', { name: 'shared' }));
    await waitFor(() => {
      expect(onChangeVisibility).toHaveBeenCalledWith('w-1', 'SHARED');
    });

    await waitFor(() => {
      expect(screen.getByRole('button', { name: '+ Cozy' })).toBeInTheDocument();
    });
    fireEvent.click(screen.getByRole('button', { name: '+ Cozy' }));
    fireEvent.click(screen.getByRole('button', { name: 'Save tags' }));
    await waitFor(() => {
      expect(onSetWatchlistTags).toHaveBeenCalledWith(
        'w-1',
        'Weekend Watch',
        [],
        [{ slug: 'cozy', label: 'Cozy' }],
        [],
        [],
      );
    });

    fireEvent.click(screen.getByRole('button', { name: 'Clone' }));
    await waitFor(() => {
      expect(onCloneWatchlist).toHaveBeenCalledWith('w-1');
      expect(screen.getByRole('button', { name: 'Cloned' })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
    expect(onDeleteWatchlist).not.toHaveBeenCalled();
    expect(screen.getByText('Delete watchlist?')).toBeInTheDocument();

    const deleteButtons = screen.getAllByRole('button', { name: 'Delete' });
    fireEvent.click(deleteButtons[deleteButtons.length - 1]);
    await waitFor(() => {
      expect(onDeleteWatchlist).toHaveBeenCalledWith('w-1', 'Weekend Watch');
      expect(screen.queryByRole('button', { name: 'Save name' })).not.toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: 'Back' })).toHaveClass('sm:hidden');
    expect(screen.getByRole('button', { name: 'Close' })).toHaveClass('hidden', 'sm:inline-flex');
  });

  it('closes MobileWatchlistSettings sub-view on popstate before closing LibraryModal', () => {
    const onClose = vi.fn();
    const apiMock = makeApiMock() as ApiClient;
    const weekendList = {
      id: 'w-1',
      name: 'Weekend Watch',
      itemCount: 12,
      updatedAt: '2026-01-01T00:00:00Z',
      owned: true,
      ownerName: 'You',
      visibility: 'PRIVATE' as const,
      shareCode: null,
      official: false,
      pinned: false,
      tags: [],
      tagLinks: [],
    };
    render(
      <I18nProvider>
        <LibraryModal
          isGuest={false}
          library={{
            mine: [weekendList],
            subscribed: [],
            official: [],
            virtualLists: [],
          }}
          watchlists={[weekendList]}
          publicWatchlists={[]}
          virtualLists={[]}
          selectedWatchlistId="w-1"
          onClose={onClose}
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

    const libraryState = window.history.state;
    fireEvent.click(screen.getByRole('button', { name: 'Watchlist settings: Weekend Watch' }));
    expect(screen.getByRole('button', { name: 'Save name' })).toBeInTheDocument();

    act(() => {
      window.dispatchEvent(new PopStateEvent('popstate', { state: libraryState }));
    });
    expect(screen.queryByRole('button', { name: 'Save name' })).not.toBeInTheDocument();
    expect(onClose).not.toHaveBeenCalled();

    act(() => {
      window.dispatchEvent(new PopStateEvent('popstate', { state: null }));
    });
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('hides official lists in Public search for signed-in users since they are in My library', async () => {
    const apiMock = makeApiMock() as ApiClient;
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
          onSubscribeByCode={vi.fn().mockResolvedValue(true)}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Public search' }));
    await waitFor(() => {
      expect(screen.getByText('90s Sci-Fi Gems')).toBeInTheDocument();
    });
    expect(screen.queryByText('All-Timer Movies')).not.toBeInTheDocument();
  });

  it('shows Letterboxd onboarding shortcut when personal library is empty and autofills suggested list name', async () => {
    const onOpenLetterboxdImport = vi.fn();
    const previewWatchlistImport = vi.fn().mockResolvedValue({
      totalRows: 5,
      matchedInCatalog: 4,
      needsExternalLookup: 1,
      hasPersonalData: false,
      watchStatusToAdd: 0,
      ratingsToAdd: 0,
      ratingsToUpdate: 0,
      reviewsToAdd: 0,
      skippedItems: [],
      suggestedName: 'Horror Gems',
    });
    const apiMock = {
      ...makeApiMock(),
      previewWatchlistImport,
    } as unknown as ApiClient;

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
          onImportWatchlist={vi.fn().mockResolvedValue(true)}
          onRenameWatchlist={vi.fn().mockResolvedValue(true)}
          onCloneWatchlist={vi.fn().mockResolvedValue(true)}
          onDeleteWatchlist={vi.fn().mockResolvedValue(true)}
          onSetWatchlistTags={vi.fn().mockResolvedValue(true)}
          onSubscribeByCode={vi.fn().mockResolvedValue(true)}
          onSubscribePublic={vi.fn().mockResolvedValue(true)}
          onUnsubscribe={vi.fn().mockResolvedValue(true)}
          onOpenLetterboxdImport={onOpenLetterboxdImport}
          apiClient={apiMock}
        />
      </I18nProvider>,
    );

    const shortcutButtons = screen.getAllByRole('button', { name: 'Import from Letterboxd' });
    expect(shortcutButtons.length).toBeGreaterThanOrEqual(1);
    fireEvent.click(shortcutButtons[0]);
    expect(onOpenLetterboxdImport).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Import CSV' }));
    const nameInput = screen.getByLabelText('New watchlist name') as HTMLInputElement;
    const csvFile = new File(['Letterboxd list export v7\nDate,Name,Tags,URL,Description\n'], 'horror.csv', {
      type: 'text/csv',
    });
    const fileLabel = screen.getByText('Choose IMDb, And... Rolling!, or Letterboxd CSV...');
    const fileInput = fileLabel.closest('label')!.querySelector('input[type="file"]')!;
    fireEvent.change(fileInput, { target: { files: [csvFile] } });

    await waitFor(() => {
      expect(nameInput.value).toBe('Horror Gems');
    });
  });
});
