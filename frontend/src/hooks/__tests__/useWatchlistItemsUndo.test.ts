import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi, type Mock } from 'vitest';
import type { ApiClient } from '../../api/client';
import type { PagedWatchlistItemsResponse, WatchlistItemResponse } from '../../types/api';
import { EMPTY_FILTER } from '../../utils/constants';
import { useUndoStack } from '../useUndoStack';
import { useWatchlistItems } from '../useWatchlistItems';

const MEDIA_IDS: string[] = ['media-a', 'media-b', 'media-c'];

function makeRow(mediaId: string, seen: boolean): WatchlistItemResponse {
  return {
    item: {
      id: mediaId,
      imdbId: mediaId.replace('media-', 'tt-'),
      title: `Title ${mediaId}`,
      originalTitle: null,
      director: 'Director',
      releaseYear: 2020,
      rating: 8,
      runtimeMinutes: 100,
      numVotes: 1000,
      mediaType: 'Movie',
      imdbUrl: `https://www.imdb.com/title/${mediaId}/`,
      genres: ['Drama'],
    },
    seen,
  };
}

interface Harness {
  seenOnServer: Set<string>;
  apiClient: ApiClient;
  onError: Mock<(msg: string | null) => void>;
  onUnauthorized: Mock<() => void>;
  onMeUpdated: Mock<() => Promise<void>>;
}

function createHarness(failMark: { value: boolean } = { value: false }): Harness {
  const seenOnServer: Set<string> = new Set<string>();
  const getWatchlistItems = vi.fn(
    async (
      _watchlistId: string,
      filter: { excludeSeen: boolean },
    ): Promise<PagedWatchlistItemsResponse> => {
      const visible: string[] = MEDIA_IDS.filter(
        (id: string) => !(filter.excludeSeen && seenOnServer.has(id)),
      );
      return {
        items: visible.map((id: string) => makeRow(id, seenOnServer.has(id))),
        page: 0,
        size: 50,
        totalItems: visible.length,
        totalPages: 1,
        hasMore: false,
        unseenCount: MEDIA_IDS.filter((id: string) => !seenOnServer.has(id)).length,
        avgRating: 8,
        topGenre: 'Drama',
      };
    },
  );
  const setWatchStatus = vi.fn(async (mediaId: string, status: 'SEEN' | 'IN_PROGRESS') => {
    if (failMark.value) throw new Error('boom');
    if (status === 'SEEN') {
      seenOnServer.add(mediaId);
    }
  });
  const clearWatchStatus = vi.fn(async (mediaId: string) => {
    if (failMark.value) throw new Error('boom');
    seenOnServer.delete(mediaId);
  });
  const apiClient: ApiClient = {
    getWatchlistItems,
    setWatchStatus,
    clearWatchStatus,
  } as unknown as ApiClient;
  return {
    seenOnServer,
    apiClient,
    onError: vi.fn<(msg: string | null) => void>(),
    onUnauthorized: vi.fn<() => void>(),
    onMeUpdated: vi.fn<() => Promise<void>>().mockResolvedValue(undefined),
  };
}

function renderItemsWithUndo(harness: Harness, enabled: boolean = true, isGuest: boolean = false) {
  return renderHook(() => {
    const stack = useUndoStack({ enabled });
    const items = useWatchlistItems({
      userId: isGuest ? null : 'u-1',
      isGuest,
      selectedWatchlistId: 'wl-1',
      metadata: null,
      onError: harness.onError,
      onUnauthorized: harness.onUnauthorized,
      onMeUpdated: harness.onMeUpdated,
      apiClient: harness.apiClient,
      registerUndo: stack.push,
    });
    return { stack, items };
  });
}

async function enableUnseenOnly(
  result: ReturnType<typeof renderItemsWithUndo>['result'],
  harness: Harness,
): Promise<void> {
  await waitFor(() => expect(result.current.items.items).toHaveLength(3));
  act(() => {
    result.current.items.setFilter({ ...EMPTY_FILTER, excludeSeen: true });
  });
  await waitFor(
    () => expect(harness.apiClient.getWatchlistItems).toHaveBeenCalledTimes(2),
    { timeout: 3000 },
  );
  await waitFor(() => expect(result.current.items.items).toHaveLength(3));
}

describe('F-14 undo with Unseen Only', () => {
  it('re-inserts a removed row at its previous index on undo and removes it again on redo', async () => {
    const harness: Harness = createHarness();
    const { result } = renderItemsWithUndo(harness);
    await enableUnseenOnly(result, harness);

    await act(async () => {
      await result.current.items.toggleSeen('media-b', false);
    });

    expect(result.current.items.items.map((row) => row.item.id)).toEqual(['media-a', 'media-c']);
    expect(result.current.items.totalItems).toBe(2);
    expect(result.current.items.unseenCount).toBe(2);
    expect(result.current.stack.canUndo).toBe(true);

    await act(async () => {
      await result.current.stack.undo('keyboard');
    });

    expect(harness.apiClient.clearWatchStatus).toHaveBeenCalledWith('media-b');
    await waitFor(() =>
      expect(result.current.items.items.map((row) => row.item.id)).toEqual([
        'media-a',
        'media-b',
        'media-c',
      ]),
    );
    expect(result.current.items.totalItems).toBe(3);
    expect(result.current.items.unseenCount).toBe(3);
    expect(result.current.stack.canRedo).toBe(true);

    await act(async () => {
      await result.current.stack.redo('toast');
    });

    expect(harness.apiClient.setWatchStatus).toHaveBeenNthCalledWith(1, 'media-b', 'SEEN');
    expect(harness.apiClient.setWatchStatus).toHaveBeenNthCalledWith(2, 'media-b', 'SEEN');
    expect(result.current.items.items.map((row) => row.item.id)).toEqual(['media-a', 'media-c']);
    expect(result.current.items.totalItems).toBe(2);
  });

  it('keeps the entry on the stack and restores state when undo fails', async () => {
    const failMark: { value: boolean } = { value: false };
    const harness: Harness = createHarness(failMark);
    const { result } = renderItemsWithUndo(harness);
    await enableUnseenOnly(result, harness);

    await act(async () => {
      await result.current.items.toggleSeen('media-a', false);
    });
    expect(result.current.items.items.map((row) => row.item.id)).toEqual(['media-b', 'media-c']);

    failMark.value = true;
    await act(async () => {
      await result.current.stack.undo('keyboard');
    });

    expect(result.current.items.items.map((row) => row.item.id)).toEqual(['media-b', 'media-c']);
    expect(result.current.items.totalItems).toBe(2);
    expect(result.current.stack.canUndo).toBe(true);
    expect(result.current.stack.canRedo).toBe(false);
    expect(harness.onError).toHaveBeenCalled();

    failMark.value = false;
    await act(async () => {
      await result.current.stack.undo('keyboard');
    });
    await waitFor(() => expect(result.current.items.items).toHaveLength(3));
    expect(result.current.stack.canUndo).toBe(false);
  });

  it('does not register a command when the API call fails', async () => {
    const failMark: { value: boolean } = { value: true };
    const harness: Harness = createHarness(failMark);
    const { result } = renderItemsWithUndo(harness);
    await waitFor(() => expect(result.current.items.items).toHaveLength(3));

    await act(async () => {
      await result.current.items.toggleSeen('media-a', false);
    });

    expect(result.current.stack.canUndo).toBe(false);
    expect(result.current.items.items[0].seen).toBe(false);
  });

  it('never records commands for guests', async () => {
    const harness: Harness = createHarness();
    const { result } = renderItemsWithUndo(harness, false, true);
    await waitFor(() => expect(result.current.items.items).toHaveLength(3));

    await act(async () => {
      await result.current.items.toggleSeen('media-a', false);
    });

    expect(harness.apiClient.setWatchStatus).not.toHaveBeenCalled();
    expect(result.current.stack.canUndo).toBe(false);
    expect(result.current.stack.notice).toBeNull();
  });

  it('calls onUndone and onRedone hooks for the last-session prompt', async () => {
    const harness: Harness = createHarness();
    const { result } = renderItemsWithUndo(harness);
    await waitFor(() => expect(result.current.items.items).toHaveLength(3));
    const onUndone = vi.fn();
    const onRedone = vi.fn();

    await act(async () => {
      await result.current.items.toggleSeen('media-a', false, { onUndone, onRedone });
    });
    await act(async () => {
      await result.current.stack.undo('toast');
    });
    expect(onUndone).toHaveBeenCalledTimes(1);
    await act(async () => {
      await result.current.stack.redo('toast');
    });
    expect(onRedone).toHaveBeenCalledTimes(1);
  });

  it('supports undo/redo for Started progress and restores Started when undoing Seen', async () => {
    const harness: Harness = createHarness();
    const { result } = renderItemsWithUndo(harness);
    await waitFor(() => expect(result.current.items.items).toHaveLength(3));

    await act(async () => {
      await result.current.items.toggleProgress('media-a', false);
    });
    expect(harness.apiClient.setWatchStatus).toHaveBeenCalledWith('media-a', 'IN_PROGRESS');
    expect(result.current.items.items.find((r) => r.item.id === 'media-a')?.inProgress).toBe(true);

    await act(async () => {
      await result.current.stack.undo('toast');
    });
    expect(harness.apiClient.clearWatchStatus).toHaveBeenCalledWith('media-a');
    expect(result.current.items.items.find((r) => r.item.id === 'media-a')?.inProgress).toBe(false);

    await act(async () => {
      await result.current.stack.redo('toast');
    });
    expect(harness.apiClient.setWatchStatus).toHaveBeenNthCalledWith(2, 'media-a', 'IN_PROGRESS');
    expect(result.current.items.items.find((r) => r.item.id === 'media-a')?.inProgress).toBe(true);

    await act(async () => {
      await result.current.items.toggleSeen('media-a', false);
    });
    expect(harness.apiClient.setWatchStatus).toHaveBeenNthCalledWith(3, 'media-a', 'SEEN');
    expect(result.current.items.items.find((r) => r.item.id === 'media-a')?.inProgress).toBe(false);

    await act(async () => {
      await result.current.stack.undo('toast');
    });
    expect(harness.apiClient.clearWatchStatus).toHaveBeenNthCalledWith(2, 'media-a');
    expect(harness.apiClient.setWatchStatus).toHaveBeenNthCalledWith(4, 'media-a', 'IN_PROGRESS');
    expect(result.current.items.items.find((r) => r.item.id === 'media-a')?.inProgress).toBe(true);
  });
});
