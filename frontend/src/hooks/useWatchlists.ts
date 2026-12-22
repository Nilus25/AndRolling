import { useCallback, useEffect, useMemo, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import { clearCreatorReviewCache } from './useFriends';
import { rowCountBucket, telemetry } from '../telemetry';
import type {
  CreateLiveWatchlistRequest,
  PublicWatchlistHitResponse,
  UpdateLiveWatchlistRequest,
  VirtualWatchlistResponse,
  WatchlistImportReportResponse,
  WatchlistLibraryResponse,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistUpdateApplyOptions,
  WatchlistUpdatePreviewResponse,
  WatchlistVisibility,
} from '../types/api';
import { ApiError, getErrorMessage, isAbortError } from '../utils/errors';
import { loadStoredWatchlistId, saveStoredWatchlistId } from '../utils/storage';

interface UseWatchlistsOptions {
  userId: string | null;
  isGuest?: boolean;
  onError: (msg: string | null) => void;
  onUnauthorized: () => void;
  apiClient?: ApiClient;
}

export function useWatchlists({
  userId,
  isGuest = false,
  onError,
  onUnauthorized,
  apiClient = api,
}: UseWatchlistsOptions) {
  const [watchlists, setWatchlists] = useState<WatchlistResponse[]>([]);
  const [publicWatchlists, setPublicWatchlists] = useState<WatchlistResponse[]>([]);
  const [virtualLists, setVirtualLists] = useState<VirtualWatchlistResponse[]>([]);
  const [library, setLibrary] = useState<WatchlistLibraryResponse | null>(null);
  const [rawSelectedWatchlistId, setSelectedWatchlistId] = useState<string | null>(null);
  const [pendingUpdate, setPendingUpdate] = useState<{
    watchlistId: string;
    watchlistName: string;
    file: File;
    preview: WatchlistUpdatePreviewResponse;
  } | null>(null);
  const [applyingUpdate, setApplyingUpdate] = useState(false);
  const [lastImportReport, setLastImportReport] = useState<WatchlistImportReportResponse | null>(null);

  const handleFailure = useCallback(
    (err: unknown) => {
      if (isAbortError(err)) return;
      if (err instanceof ApiError && err.status === 401) {
        onUnauthorized();
        return;
      }
      onError(getErrorMessage(err));
    },
    [onError, onUnauthorized],
  );

  const refreshWatchlists = useCallback(
    async (signal?: AbortSignal) => {
      const lib = await apiClient.getWatchlistLibrary(signal);
      if (signal?.aborted) return;
      setWatchlists([...lib.mine, ...(lib.sharedWithMe ?? []), ...lib.subscribed]);
      setPublicWatchlists(lib.official);
      setLibrary(lib);
      setVirtualLists(lib.virtualLists);
    },
    [apiClient],
  );

  const refreshPublicOnly = useCallback(
    async (signal?: AbortSignal) => {
      onError(null);
      try {
        const pub = await apiClient.listPublicWatchlists(signal, true);
        if (signal?.aborted) return;
        setWatchlists([]);
        setPublicWatchlists(pub);
      } catch (err: unknown) {
        handleFailure(err);
      }
    },
    [apiClient, handleFailure, onError],
  );

  const selectedWatchlistId = useMemo(() => {
    if (isGuest) {
      if (publicWatchlists.length === 0) return null;
      if (rawSelectedWatchlistId && publicWatchlists.some((w) => w.id === rawSelectedWatchlistId)) {
        return rawSelectedWatchlistId;
      }
      const allTimer = publicWatchlists.find((w) => w.name === 'All-Timer Movies');
      return allTimer ? allTimer.id : publicWatchlists[0].id;
    }

    if (!userId) return null;
    const officialPublic = publicWatchlists.filter(
      (p) => p.official && !watchlists.some((w) => w.id === p.id),
    );
    const allSelectable = [...watchlists, ...officialPublic];
    if (allSelectable.length === 0) return null;
      if (rawSelectedWatchlistId && (allSelectable.some((w) => w.id === rawSelectedWatchlistId) || virtualLists.some((v) => v.id === rawSelectedWatchlistId) || rawSelectedWatchlistId.startsWith('virtual:'))) {
      return rawSelectedWatchlistId;
    }
    const saved = loadStoredWatchlistId(userId);
    const match = saved ? allSelectable.find((w) => w.id === saved) : null;
    return match ? match.id : (watchlists[0]?.id ?? officialPublic[0]?.id ?? null);
  }, [isGuest, publicWatchlists, rawSelectedWatchlistId, userId, virtualLists, watchlists]);

  useEffect(() => {
    if (userId && !isGuest && selectedWatchlistId) {
      saveStoredWatchlistId(userId, selectedWatchlistId);
    }
  }, [isGuest, userId, selectedWatchlistId]);

  const runAction = useCallback(
    async (fn: () => Promise<void>): Promise<boolean> => {
      onError(null);
      try {
        await fn();
        return true;
      } catch (err: unknown) {
        handleFailure(err);
        return false;
      }
    },
    [handleFailure, onError],
  );

  const importWatchlist = useCallback(
    (
      name: string,
      file: File,
      options?: { applyPersonalData?: boolean; overwriteConflicts?: boolean },
    ) =>
      runAction(async () => {
        const created = await apiClient.importWatchlist(name, file, options);
        setLastImportReport(created.importReport ?? null);
        telemetry.trackEvent('watchlist_csv_imported', {
          rowBucket: rowCountBucket(created.itemCount),
        });
        await refreshWatchlists();
        setSelectedWatchlistId(created.id);
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const previewCsvUpdate = useCallback(
    (id: string, file: File) =>
      runAction(async () => {
        const preview = await apiClient.previewWatchlistCsv(id, file);
        const target = watchlists.find((w) => w.id === id);
        setPendingUpdate({
          watchlistId: id,
          watchlistName: target?.name ?? 'Watchlist',
          file,
          preview,
        });
      }),
    [apiClient, runAction, watchlists],
  );

  const confirmCsvUpdate = useCallback(
    async (options: WatchlistUpdateApplyOptions, afterUpdate: () => Promise<void>) => {
      if (!pendingUpdate) return;
      setApplyingUpdate(true);
      onError(null);
      try {
        const updated = await apiClient.updateWatchlistCsv(
          pendingUpdate.watchlistId,
          pendingUpdate.file,
          options,
        );
        setLastImportReport(updated.importReport ?? null);
        setPendingUpdate(null);
        await Promise.all([refreshWatchlists(), afterUpdate()]);
      } catch (err: unknown) {
        handleFailure(err);
      } finally {
        setApplyingUpdate(false);
      }
    },
    [apiClient, handleFailure, onError, pendingUpdate, refreshWatchlists],
  );

  const cancelCsvUpdate = useCallback(() => {
    setPendingUpdate(null);
  }, []);

  const changeVisibility = useCallback(
    (id: string, visibility: WatchlistVisibility) =>
      runAction(async () => {
        await apiClient.changeVisibility(id, visibility);
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const subscribeByCode = useCallback(
    (code: string) =>
      runAction(async () => {
        await apiClient.subscribeByCode(code);
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const subscribePublic = useCallback(
    (id: string) =>
      runAction(async () => {
        await apiClient.subscribePublic(id);
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const unsubscribe = useCallback(
    (id: string, onRemovedSelection?: () => void) =>
      runAction(async () => {
        await apiClient.unsubscribe(id);
        if (selectedWatchlistId === id) {
          setSelectedWatchlistId(null);
          onRemovedSelection?.();
        }
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction, selectedWatchlistId],
  );

  const deleteWatchlist = useCallback(
    (id: string, onDeletedSelection?: () => void) =>
      runAction(async () => {
        await apiClient.deleteWatchlist(id);
        if (selectedWatchlistId === id) {
          setSelectedWatchlistId(null);
          onDeletedSelection?.();
        }
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction, selectedWatchlistId],
  );

  const selectPublicHit = useCallback((hit: PublicWatchlistHitResponse) => {
    setPublicWatchlists((prev) => {
      if (prev.some((w) => w.id === hit.id)) {
        return prev;
      }
      const synthetic: WatchlistResponse = {
        id: hit.id,
        name: hit.name,
        itemCount: hit.itemCount,
        updatedAt: hit.updatedAt,
        owned: false,
        ownerName: hit.ownerName,
        visibility: 'PUBLIC',
        shareCode: null,
        official: hit.official,
        pinned: false,
        tags: hit.tags,
        liveLinked: Boolean(hit.liveLinked),
        liveOperator: hit.liveOperator ?? null,
        likeCount: hit.likeCount ?? 0,
        likedByMe: Boolean(hit.likedByMe),
      };
      return [...prev, synthetic];
    });
    setSelectedWatchlistId(hit.id);
  }, []);

  const syncWatchlistLike = useCallback((id: string, liked: boolean, likeCount: number) => {
    const patch = (list: WatchlistResponse[]) =>
      list.map((w) => (w.id === id ? { ...w, likedByMe: liked, likeCount } : w));
    setWatchlists((prev) => patch(prev));
    setPublicWatchlists((prev) => patch(prev));
    setLibrary((prev) =>
      prev
        ? {
            ...prev,
            mine: patch(prev.mine),
            sharedWithMe: prev.sharedWithMe ? patch(prev.sharedWithMe) : undefined,
            subscribed: patch(prev.subscribed),
            official: patch(prev.official),
          }
        : prev,
    );
  }, []);

  const toggleWatchlistLike = useCallback(
    async (id: string): Promise<boolean> => {
      if (isGuest) return false;
      const current =
        watchlists.find((w) => w.id === id) ?? publicWatchlists.find((w) => w.id === id);
      const prevLiked = Boolean(current?.likedByMe);
      const prevCount = current?.likeCount ?? 0;
      const optimisticLiked = !prevLiked;
      const optimisticCount = Math.max(0, prevCount + (optimisticLiked ? 1 : -1));
      syncWatchlistLike(id, optimisticLiked, optimisticCount);
      onError(null);
      try {
        const res = await apiClient.toggleWatchlistLike(id);
        syncWatchlistLike(id, res.liked, res.likeCount);
        return true;
      } catch (err: unknown) {
        syncWatchlistLike(id, prevLiked, prevCount);
        handleFailure(err);
        return false;
      }
    },
    [apiClient, handleFailure, isGuest, onError, publicWatchlists, syncWatchlistLike, watchlists],
  );

  const renameWatchlist = useCallback(
    (id: string, name: string) =>
      runAction(async () => {
        await apiClient.renameWatchlist(id, name);
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const restoreWatchlist = useCallback(
    (id: string) =>
      runAction(async () => {
        const restored = await apiClient.restoreWatchlist(id);
        await refreshWatchlists();
        setSelectedWatchlistId(restored.id);
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const cloneWatchlist = useCallback(
    (id: string) =>
      runAction(async () => {
        const cloned = await apiClient.cloneWatchlist(id);
        await refreshWatchlists();
        setSelectedWatchlistId(cloned.id);
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const pinWatchlist = useCallback(
    (id: string) =>
      runAction(async () => {
        await apiClient.pinWatchlist(id);
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const unpinWatchlist = useCallback(
    (id: string) =>
      runAction(async () => {
        await apiClient.unpinWatchlist(id);
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const setWatchlistTags = useCallback(
    (id: string, tagSlugs: string[], tagLinks: WatchlistTagLinkResponse[] = []) =>
      runAction(async () => {
        await apiClient.setWatchlistTags(id, tagSlugs, tagLinks);
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction],
  );

  const createEmptyWatchlist = useCallback(
    async (name: string): Promise<WatchlistResponse | null> => {
      onError(null);
      try {
        const created = await apiClient.createEmptyWatchlist(name);
        await refreshWatchlists();
        setSelectedWatchlistId(created.id);
        return created;
      } catch (err: unknown) {
        handleFailure(err);
        return null;
      }
    },
    [apiClient, handleFailure, onError, refreshWatchlists],
  );

  const createLiveWatchlist = useCallback(
    async (req: CreateLiveWatchlistRequest): Promise<WatchlistResponse | null> => {
      onError(null);
      try {
        const created = await apiClient.createLiveWatchlist(req);
        await refreshWatchlists();
        setSelectedWatchlistId(created.id);
        return created;
      } catch (err: unknown) {
        handleFailure(err);
        return null;
      }
    },
    [apiClient, handleFailure, onError, refreshWatchlists],
  );

  const updateLiveWatchlist = useCallback(
    async (id: string, req: UpdateLiveWatchlistRequest): Promise<WatchlistResponse | null> => {
      onError(null);
      try {
        const updated = await apiClient.updateLiveWatchlist(id, req);
        await refreshWatchlists();
        return updated;
      } catch (err: unknown) {
        handleFailure(err);
        return null;
      }
    },
    [apiClient, handleFailure, onError, refreshWatchlists],
  );

  const addWatchlistItem = useCallback(
    async (watchlistId: string, mediaId: string): Promise<boolean> => {
      onError(null);
      try {
        await apiClient.addWatchlistItem(watchlistId, mediaId);
        await refreshWatchlists();
        return true;
      } catch (err: unknown) {
        if (err instanceof ApiError && err.status === 403) {
          void refreshWatchlists().catch(() => {});
        }
        handleFailure(err);
        return false;
      }
    },
    [apiClient, handleFailure, onError, refreshWatchlists],
  );

  const removeWatchlistItem = useCallback(
    async (watchlistId: string, mediaId: string): Promise<boolean> => {
      onError(null);
      try {
        await apiClient.removeWatchlistItem(watchlistId, mediaId);
        await refreshWatchlists();
        return true;
      } catch (err: unknown) {
        if (err instanceof ApiError && err.status === 403) {
          void refreshWatchlists().catch(() => {});
        }
        handleFailure(err);
        return false;
      }
    },
    [apiClient, handleFailure, onError, refreshWatchlists],
  );

  const syncMediaWatchlists = useCallback(
    async (mediaId: string, watchlistIds: string[]): Promise<string[] | null> => {
      onError(null);
      try {
        const res = await apiClient.syncMediaWatchlists(mediaId, watchlistIds);
        await refreshWatchlists();
        return res.watchlistIds;
      } catch (err: unknown) {
        if (err instanceof ApiError && err.status === 403) {
          void refreshWatchlists().catch(() => {});
        }
        handleFailure(err);
        return null;
      }
    },
    [apiClient, handleFailure, onError, refreshWatchlists],
  );

  const leaveDirectSharedWatchlist = useCallback(
    async (watchlistId: string, onResetSelection?: () => void): Promise<boolean> =>
      runAction(async () => {
        await apiClient.leaveDirectSharedWatchlist(watchlistId);
        clearCreatorReviewCache();
        if (selectedWatchlistId === watchlistId) {
          setSelectedWatchlistId(null);
          onResetSelection?.();
        }
        await refreshWatchlists();
      }),
    [apiClient, refreshWatchlists, runAction, selectedWatchlistId],
  );

  const dismissImportReport = useCallback(() => {
    setLastImportReport(null);
  }, []);

  const resetWatchlists = useCallback(() => {
    setWatchlists([]);
    setPublicWatchlists([]);
    setVirtualLists([]);
    setLibrary(null);
    setSelectedWatchlistId(null);
    setPendingUpdate(null);
    setLastImportReport(null);
  }, []);

  return useMemo(
    () => ({
      watchlists,
      publicWatchlists,
      virtualLists,
      library,
      selectedWatchlistId,
      setSelectedWatchlistId,
      selectPublicHit,
      pendingUpdate,
      applyingUpdate,
      lastImportReport,
      dismissImportReport,
      refreshWatchlists,
      refreshPublicOnly,
      importWatchlist,
      previewCsvUpdate,
      confirmCsvUpdate,
      cancelCsvUpdate,
      changeVisibility,
      subscribeByCode,
      subscribePublic,
      unsubscribe,
      leaveDirectSharedWatchlist,
      deleteWatchlist,
      renameWatchlist,
      restoreWatchlist,
      cloneWatchlist,
      pinWatchlist,
      unpinWatchlist,
      setWatchlistTags,
      createEmptyWatchlist,
      createLiveWatchlist,
      updateLiveWatchlist,
      addWatchlistItem,
      removeWatchlistItem,
      syncMediaWatchlists,
      syncWatchlistLike,
      toggleWatchlistLike,
      resetWatchlists,
    }),
    [
      watchlists,
      publicWatchlists,
      virtualLists,
      library,
      selectedWatchlistId,
      selectPublicHit,
      pendingUpdate,
      applyingUpdate,
      lastImportReport,
      dismissImportReport,
      refreshWatchlists,
      refreshPublicOnly,
      importWatchlist,
      previewCsvUpdate,
      confirmCsvUpdate,
      cancelCsvUpdate,
      changeVisibility,
      subscribeByCode,
      subscribePublic,
      unsubscribe,
      leaveDirectSharedWatchlist,
      deleteWatchlist,
      renameWatchlist,
      restoreWatchlist,
      cloneWatchlist,
      pinWatchlist,
      unpinWatchlist,
      setWatchlistTags,
      createEmptyWatchlist,
      createLiveWatchlist,
      updateLiveWatchlist,
      addWatchlistItem,
      removeWatchlistItem,
      syncMediaWatchlists,
      syncWatchlistLike,
      toggleWatchlistLike,
      resetWatchlists,
    ],
  );
}
