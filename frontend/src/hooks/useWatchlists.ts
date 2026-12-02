import { useCallback, useEffect, useMemo, useState } from 'react';
import { api, type ApiClient } from '../api/client';
import { rowCountBucket, telemetry } from '../telemetry';
import type {
  WatchlistImportReportResponse,
  WatchlistResponse,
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
      const [accessible, pub] = await Promise.all([
        apiClient.listWatchlists(signal),
        apiClient.listPublicWatchlists(signal),
      ]);
      if (signal?.aborted) return;
      setWatchlists(accessible);
      setPublicWatchlists(pub);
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
    if (rawSelectedWatchlistId && allSelectable.some((w) => w.id === rawSelectedWatchlistId)) {
      return rawSelectedWatchlistId;
    }
    const saved = loadStoredWatchlistId(userId);
    const match = saved ? allSelectable.find((w) => w.id === saved) : null;
    return match ? match.id : (watchlists[0]?.id ?? officialPublic[0]?.id ?? null);
  }, [isGuest, publicWatchlists, rawSelectedWatchlistId, userId, watchlists]);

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
    (name: string, file: File) =>
      runAction(async () => {
        const created = await apiClient.importWatchlist(name, file);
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

  const dismissImportReport = useCallback(() => {
    setLastImportReport(null);
  }, []);

  const resetWatchlists = useCallback(() => {
    setWatchlists([]);
    setPublicWatchlists([]);
    setSelectedWatchlistId(null);
    setPendingUpdate(null);
    setLastImportReport(null);
  }, []);

  return {
    watchlists,
    publicWatchlists,
    selectedWatchlistId,
    setSelectedWatchlistId,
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
    deleteWatchlist,
    resetWatchlists,
  };
}
