import { act, renderHook } from '@testing-library/react';
import { createElement, type ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { I18nProvider } from '../../i18n';
import type { WatchlistResponse } from '../../types/api';
import { useWatchlistMembershipActions } from '../useWatchlistMembershipActions';

function wrapper({ children }: { children: ReactNode }) {
  return createElement(I18nProvider, null, children);
}

function makeWatchlist(overrides: Partial<WatchlistResponse> = {}): WatchlistResponse {
  return {
    id: 'w-1',
    name: 'Mine',
    itemCount: 5,
    updatedAt: '2026-12-20T12:00:00Z',
    owned: true,
    ownerName: 'alice',
    visibility: 'PRIVATE',
    shareCode: null,
    official: false,
    canEdit: true,
    ...overrides,
  };
}

describe('useWatchlistMembershipActions (F-41 collaborative EDITOR & delta Undo)', () => {
  it('includes collaborative EDITOR watchlists in editable watchlists and scopes Undo/Redo to the actor delta', async () => {
    const ownedList = makeWatchlist({ id: 'w-owned', name: 'Owned', owned: true, canEdit: true });
    const editorList = makeWatchlist({
      id: 'w-collab',
      name: 'Collab',
      owned: false,
      ownerName: 'bob',
      directlyShared: true,
      canEdit: true,
      directShareRole: 'EDITOR',
    });
    const viewerList = makeWatchlist({
      id: 'w-viewer',
      name: 'Viewer Only',
      owned: false,
      ownerName: 'carol',
      directlyShared: true,
      canEdit: false,
      directShareRole: 'VIEWER',
    });

    const addWatchlistItem = vi.fn().mockResolvedValue(true);
    const removeWatchlistItem = vi.fn().mockResolvedValue(true);
    const syncMediaWatchlists = vi.fn().mockResolvedValue(['w-owned', 'w-collab']);
    const pushedEntries: Array<{ label: string; undo: () => Promise<void>; redo: () => Promise<void> }> = [];
    const pushUndo = vi.fn((entry) => {
      pushedEntries.push(entry);
    });

    const { result } = renderHook(
      () =>
        useWatchlistMembershipActions({
          isGuest: false,
          effectiveWatchRegion: 'ES',
          inProgressItems: [],
          watchlistsState: {
            watchlists: [ownedList, editorList, viewerList],
            selectedWatchlistId: 'w-collab',
            addWatchlistItem,
            removeWatchlistItem,
            syncMediaWatchlists,
          } as unknown as Parameters<typeof useWatchlistMembershipActions>[0]['watchlistsState'],
          itemsState: {
            items: [],
            loadItems: vi.fn(),
            toggleSeen: vi.fn(),
          } as unknown as Parameters<typeof useWatchlistMembershipActions>[0]['itemsState'],
          pushUndo,
          router: {
            pushNav: vi.fn(),
          } as unknown as Parameters<typeof useWatchlistMembershipActions>[0]['router'],
          onResetPicked: vi.fn(),
          onUnauthorized: vi.fn(),
          setError: vi.fn(),
          setWatchlistPickerTarget: vi.fn(),
          markCatalogItemResolved: vi.fn(),
        }),
      { wrapper },
    );

    expect(result.current.ownedWatchlists.map((w) => w.id)).toEqual(['w-owned', 'w-collab']);
    expect(result.current.selectedOwnedWatchlist?.id).toBe('w-collab');

    await act(async () => {
      await result.current.handleSaveWatchlistMembershipWithUndo(
        'm-1',
        'The Matrix',
        ['w-owned'],
        ['w-owned', 'w-collab'],
      );
    });

    expect(syncMediaWatchlists).toHaveBeenCalledTimes(1);
    expect(syncMediaWatchlists).toHaveBeenCalledWith('m-1', ['w-owned', 'w-collab']);
    expect(pushedEntries).toHaveLength(1);

    await act(async () => {
      await pushedEntries[0].undo();
    });
    expect(removeWatchlistItem).toHaveBeenCalledWith('w-collab', 'm-1');
    expect(syncMediaWatchlists).toHaveBeenCalledTimes(1);

    await act(async () => {
      await pushedEntries[0].redo();
    });
    expect(addWatchlistItem).toHaveBeenCalledWith('w-collab', 'm-1');
    expect(syncMediaWatchlists).toHaveBeenCalledTimes(1);
  });
});
