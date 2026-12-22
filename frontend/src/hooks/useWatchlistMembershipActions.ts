import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api } from '../api/client';
import { clearCatalogBrowseCache, syncCatalogBrowseWatchlists } from './useCatalogSearch';
import {
  clearMediaDetailsCache,
  getCachedMediaDetails,
  seedMediaDetailsCache,
  updateCachedContainingWatchlists,
} from './useMediaDetails';
import type { WatchlistPickerTarget } from './useModalStack';
import type { useAppRouter } from './useAppRouter';
import type { useUndoStack } from './useUndoStack';
import type { useWatchlistItems } from './useWatchlistItems';
import type { useWatchlists } from './useWatchlists';
import { useI18n } from '../i18n';
import { telemetry } from '../telemetry';
import type {
  CatalogSearchItemResponse,
  CreateLiveWatchlistRequest,
  MediaItemResponse,
  UpdateLiveWatchlistRequest,
  WatchlistOperationApplyResponse,
  WatchlistOperationRequest,
  WatchlistResponse,
  WatchlistTagLinkResponse,
  WatchlistTagResponse,
} from '../types/api';
import { getSearchItemKey } from '../utils/catalogSearchKeys';
import { ApiError, getErrorMessage } from '../utils/errors';
import { resolveCatalogTmdbMedia, toMediaItemResponseFromSearchHit } from '../utils/mediaMappers';

interface UseWatchlistMembershipActionsOptions {
  isGuest: boolean;
  effectiveWatchRegion: string;
  inProgressItems: MediaItemResponse[] | undefined;
  watchlistsState: ReturnType<typeof useWatchlists>;
  itemsState: ReturnType<typeof useWatchlistItems>;
  pushUndo: ReturnType<typeof useUndoStack>['push'];
  router: ReturnType<typeof useAppRouter>;
  onResetPicked: () => void;
  onUnauthorized: () => void;
  setError: (error: string | null) => void;
  setWatchlistPickerTarget: (target: WatchlistPickerTarget | null) => void;
  markCatalogItemResolved: (
    tmdbId: number,
    mediaType: string,
    mediaId: string,
    containingIds: string[],
  ) => void;
}

export function useWatchlistMembershipActions({
  isGuest,
  effectiveWatchRegion,
  inProgressItems,
  watchlistsState,
  itemsState,
  pushUndo,
  router,
  onResetPicked,
  onUnauthorized,
  setError,
  setWatchlistPickerTarget,
  markCatalogItemResolved,
}: UseWatchlistMembershipActionsOptions) {
  const { t } = useI18n();
  const [catalogWatchlistOverrides, setCatalogWatchlistOverrides] = useState<
    Record<string, string[]>
  >({});
  const [resolvingSearchKey, setResolvingSearchKey] = useState<string | null>(null);
  const openingPickerMediaIdRef = useRef<string | null>(null);
  const watchlistItemsRef = useRef<typeof itemsState.items>([]);

  useEffect(() => {
    watchlistItemsRef.current = itemsState.items;
  }, [itemsState.items]);

  const resetCatalogWatchlistOverrides = useCallback(() => {
    setCatalogWatchlistOverrides({});
  }, []);

  const ownedWatchlists = useMemo(
    () =>
      watchlistsState.watchlists.filter(
        (w) => !w.official && !w.liveLinked && (w.owned || Boolean(w.canEdit)),
      ),
    [watchlistsState.watchlists],
  );
  const selectedOwnedWatchlist = useMemo(
    () => ownedWatchlists.find((w) => w.id === watchlistsState.selectedWatchlistId) ?? null,
    [ownedWatchlists, watchlistsState.selectedWatchlistId],
  );

  const reloadActiveWatchlistIfAffected = useCallback(
    (affectedIds: string[]) => {
      if (
        watchlistsState.selectedWatchlistId &&
        affectedIds.includes(watchlistsState.selectedWatchlistId)
      ) {
        void itemsState.loadItems();
      }
    },
    [itemsState, watchlistsState.selectedWatchlistId],
  );

  const applyWatchlistUpdateToCaches = useCallback(
    (mediaId: string, updater: (prev: string[]) => string[]) => {
      let nextIds: string[] = [];
      let hadCached = false;
      updateCachedContainingWatchlists(mediaId, (prev) => {
        hadCached = true;
        nextIds = updater(prev);
        return nextIds;
      });
      setCatalogWatchlistOverrides((prev) => {
        const rowFallback = watchlistItemsRef.current.find(
          (row) => row.item.id === mediaId,
        )?.inOwnedWatchlistIds;
        const base = prev[mediaId] ?? (hadCached ? nextIds : (rowFallback ?? nextIds));
        const updated = updater(base);
        syncCatalogBrowseWatchlists(mediaId, updated);
        return { ...prev, [mediaId]: updated };
      });
    },
    [],
  );

  const handleToggleItemInWatchlistWithUndo = useCallback(
    async (
      watchlist: WatchlistResponse,
      mediaId: string,
      title: string,
      currentlyInList: boolean,
    ): Promise<boolean> => {
      const ok = currentlyInList
        ? await watchlistsState.removeWatchlistItem(watchlist.id, mediaId)
        : await watchlistsState.addWatchlistItem(watchlist.id, mediaId);
      if (!ok) return false;
      applyWatchlistUpdateToCaches(mediaId, (prev) =>
        currentlyInList
          ? prev.filter((id) => id !== watchlist.id)
          : prev.includes(watchlist.id)
            ? prev
            : [...prev, watchlist.id],
      );
      reloadActiveWatchlistIfAffected([watchlist.id]);
      telemetry.trackEvent('title_action', {
        action: currentlyInList ? 'remove_from_watchlist' : 'add_to_watchlist',
        surface: 'title_viewer',
      });
      if (!isGuest) {
        pushUndo({
          label: t(currentlyInList ? 'undo.removedFromWatchlist' : 'undo.addedToWatchlist', {
            title,
            name: watchlist.name,
          }),
          undo: async () => {
            if (currentlyInList) {
              await watchlistsState.addWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.includes(watchlist.id) ? prev : [...prev, watchlist.id],
              );
            } else {
              await watchlistsState.removeWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.filter((id) => id !== watchlist.id),
              );
            }
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
          redo: async () => {
            if (currentlyInList) {
              await watchlistsState.removeWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.filter((id) => id !== watchlist.id),
              );
            } else {
              await watchlistsState.addWatchlistItem(watchlist.id, mediaId);
              applyWatchlistUpdateToCaches(mediaId, (prev) =>
                prev.includes(watchlist.id) ? prev : [...prev, watchlist.id],
              );
            }
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
        });
      }
      return true;
    },
    [
      applyWatchlistUpdateToCaches,
      isGuest,
      pushUndo,
      reloadActiveWatchlistIfAffected,
      t,
      watchlistsState,
    ],
  );

  const handleSaveWatchlistMembershipWithUndo = useCallback(
    async (
      mediaId: string,
      title: string,
      previousIds: string[],
      nextIds: string[],
    ): Promise<string[] | null> => {
      const updated = await watchlistsState.syncMediaWatchlists(mediaId, nextIds);
      if (!updated) return null;
      applyWatchlistUpdateToCaches(mediaId, () => updated);
      const touched = Array.from(new Set([...previousIds, ...updated]));
      reloadActiveWatchlistIfAffected(touched);
      telemetry.trackEvent('title_action', {
        action: 'sync_watchlists',
        surface: 'title_viewer',
      });
      const addedIds = nextIds.filter((id) => !previousIds.includes(id));
      const removedIds = previousIds.filter((id) => !nextIds.includes(id));
      if (!isGuest && (addedIds.length > 0 || removedIds.length > 0)) {
        pushUndo({
          label: t('undo.updatedWatchlists', { title }),
          undo: async () => {
            for (const id of addedIds) {
              await watchlistsState.removeWatchlistItem(id, mediaId);
            }
            for (const id of removedIds) {
              await watchlistsState.addWatchlistItem(id, mediaId);
            }
            applyWatchlistUpdateToCaches(mediaId, (prev) => {
              const nextSet = new Set(prev);
              for (const id of addedIds) nextSet.delete(id);
              for (const id of removedIds) nextSet.add(id);
              return Array.from(nextSet);
            });
            reloadActiveWatchlistIfAffected(touched);
          },
          redo: async () => {
            for (const id of addedIds) {
              await watchlistsState.addWatchlistItem(id, mediaId);
            }
            for (const id of removedIds) {
              await watchlistsState.removeWatchlistItem(id, mediaId);
            }
            applyWatchlistUpdateToCaches(mediaId, (prev) => {
              const nextSet = new Set(prev);
              for (const id of addedIds) nextSet.add(id);
              for (const id of removedIds) nextSet.delete(id);
              return Array.from(nextSet);
            });
            reloadActiveWatchlistIfAffected(touched);
          },
        });
      }
      return updated;
    },
    [
      applyWatchlistUpdateToCaches,
      isGuest,
      pushUndo,
      reloadActiveWatchlistIfAffected,
      t,
      watchlistsState,
    ],
  );

  const handleRemoveWatchlistItemWithUndo = useCallback(
    async (item: MediaItemResponse) => {
      if (!selectedOwnedWatchlist) return;
      const watchlist = selectedOwnedWatchlist;
      const ok = await watchlistsState.removeWatchlistItem(watchlist.id, item.id);
      if (!ok) return;
      applyWatchlistUpdateToCaches(item.id, (prev) =>
        prev.filter((id) => id !== watchlist.id),
      );
      reloadActiveWatchlistIfAffected([watchlist.id]);
      telemetry.trackEvent('title_action', {
        action: 'remove_from_watchlist',
        surface: 'cinematheque',
      });
      if (!isGuest) {
        pushUndo({
          label: t('undo.removedFromWatchlist', { title: item.title, name: watchlist.name }),
          undo: async () => {
            await watchlistsState.addWatchlistItem(watchlist.id, item.id);
            applyWatchlistUpdateToCaches(item.id, (prev) =>
              prev.includes(watchlist.id) ? prev : [...prev, watchlist.id],
            );
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
          redo: async () => {
            await watchlistsState.removeWatchlistItem(watchlist.id, item.id);
            applyWatchlistUpdateToCaches(item.id, (prev) =>
              prev.filter((id) => id !== watchlist.id),
            );
            reloadActiveWatchlistIfAffected([watchlist.id]);
          },
        });
      }
    },
    [
      applyWatchlistUpdateToCaches,
      isGuest,
      pushUndo,
      reloadActiveWatchlistIfAffected,
      selectedOwnedWatchlist,
      t,
      watchlistsState,
    ],
  );

  const openWatchlistPickerForMedia = useCallback(
    async (mediaId: string, title: string) => {
      if (isGuest) return;
      const overrideIds = catalogWatchlistOverrides[mediaId];
      if (overrideIds !== undefined) {
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: overrideIds,
        });
        return;
      }
      const cached = getCachedMediaDetails(mediaId, effectiveWatchRegion);
      const cachedIds = cached?.userState?.containingWatchlistIds;
      if (cachedIds !== undefined) {
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: cachedIds,
        });
        return;
      }
      const rowOwnedIds = watchlistItemsRef.current.find(
        (row) => row.item.id === mediaId,
      )?.inOwnedWatchlistIds;
      if (rowOwnedIds !== undefined) {
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: rowOwnedIds,
        });
        return;
      }
      if (openingPickerMediaIdRef.current === mediaId) return;
      openingPickerMediaIdRef.current = mediaId;
      try {
        const details = await api.getMediaDetails(mediaId, effectiveWatchRegion);
        seedMediaDetailsCache(details, effectiveWatchRegion);
        setWatchlistPickerTarget({
          mediaId,
          title,
          containingWatchlistIds: details.userState?.containingWatchlistIds ?? [],
        });
      } catch (err) {
        setError(getErrorMessage(err));
      } finally {
        if (openingPickerMediaIdRef.current === mediaId) {
          openingPickerMediaIdRef.current = null;
        }
      }
    },
    [catalogWatchlistOverrides, effectiveWatchRegion, isGuest, setError, setWatchlistPickerTarget],
  );

  const handleOpenMediaWatchlistPicker = useCallback(
    (item: MediaItemResponse) => {
      void openWatchlistPickerForMedia(item.id, item.title);
    },
    [openWatchlistPickerForMedia],
  );

  const handleOpenCatalogWatchlistPicker = useCallback(
    async (
      item: CatalogSearchItemResponse,
      options?: { resolveMembership?: boolean },
    ) => {
      if (isGuest) return;
      let mediaId = item.mediaId;
      let containingIds: string[];
      if (mediaId) {
        if (options?.resolveMembership) {
          await openWatchlistPickerForMedia(mediaId, item.title);
          return;
        }
        containingIds = catalogWatchlistOverrides[mediaId] ?? item.inOwnedWatchlistIds;
      } else {
        if (!item.tmdbId) return;
        const key = getSearchItemKey(item);
        setResolvingSearchKey(key);
        try {
          const resolved = await resolveCatalogTmdbMedia({
            tmdbId: item.tmdbId,
            mediaType: item.mediaType,
            watchRegion: effectiveWatchRegion,
          });
          mediaId = resolved.item.id;
          containingIds =
            catalogWatchlistOverrides[mediaId] ??
            resolved.userState?.containingWatchlistIds ??
            [];
          markCatalogItemResolved(item.tmdbId, item.mediaType, mediaId, containingIds);
        } catch (err) {
          setError(getErrorMessage(err));
          return;
        } finally {
          setResolvingSearchKey(null);
        }
      }
      setWatchlistPickerTarget({
        mediaId,
        title: item.title,
        containingWatchlistIds: containingIds,
      });
    },
    [
      catalogWatchlistOverrides,
      effectiveWatchRegion,
      isGuest,
      markCatalogItemResolved,
      openWatchlistPickerForMedia,
      setError,
      setWatchlistPickerTarget,
    ],
  );

  const handleToggleCatalogItemInWatchlist = useCallback(
    async (item: CatalogSearchItemResponse): Promise<CatalogSearchItemResponse | null> => {
      if (isGuest || !selectedOwnedWatchlist) return null;
      let mediaId = item.mediaId;
      if (!mediaId) {
        if (!item.tmdbId) return null;
        try {
          const resolved = await resolveCatalogTmdbMedia({
            tmdbId: item.tmdbId,
            mediaType: item.mediaType,
            watchRegion: effectiveWatchRegion,
          });
          mediaId = resolved.item.id;
        } catch (err) {
          setError(getErrorMessage(err));
          return null;
        }
      }
      const existingIds = catalogWatchlistOverrides[mediaId] ?? item.inOwnedWatchlistIds;
      const currentlyIn = existingIds.includes(selectedOwnedWatchlist.id);
      const ok = await handleToggleItemInWatchlistWithUndo(
        selectedOwnedWatchlist,
        mediaId,
        item.title,
        currentlyIn,
      );
      if (!ok) return null;
      const nextIds = currentlyIn
        ? existingIds.filter((id: string) => id !== selectedOwnedWatchlist.id)
        : existingIds.includes(selectedOwnedWatchlist.id)
          ? existingIds
          : [...existingIds, selectedOwnedWatchlist.id];
      return {
        ...item,
        mediaId,
        inLocalCatalog: true,
        inOwnedWatchlistIds: nextIds,
      };
    },
    [
      catalogWatchlistOverrides,
      effectiveWatchRegion,
      handleToggleItemInWatchlistWithUndo,
      isGuest,
      selectedOwnedWatchlist,
      setError,
    ],
  );

  const handleToggleCatalogItemSeen = useCallback(
    async (
      item: CatalogSearchItemResponse,
      currentlySeen: boolean,
    ): Promise<CatalogSearchItemResponse | null> => {
      if (isGuest) return null;
      let mediaId = item.mediaId;
      let targetItem: MediaItemResponse;
      if (!mediaId) {
        if (!item.tmdbId) return null;
        try {
          const resolved = await resolveCatalogTmdbMedia({
            tmdbId: item.tmdbId,
            mediaType: item.mediaType,
            watchRegion: effectiveWatchRegion,
          });
          mediaId = resolved.item.id;
          targetItem = resolved.item;
        } catch (err) {
          setError(getErrorMessage(err));
          return null;
        }
      } else {
        targetItem = toMediaItemResponseFromSearchHit(item, mediaId);
      }
      await itemsState.toggleSeen(mediaId, currentlySeen, {
        title: item.title,
        item: targetItem,
        wasInProgress: inProgressItems?.some((entry) => entry.id === mediaId) ?? false,
      });
      return {
        ...item,
        mediaId,
        inLocalCatalog: true,
      };
    },
    [effectiveWatchRegion, inProgressItems, isGuest, itemsState, setError],
  );

  const handleApplyWatchlistOperationWithUndo = useCallback(
    async (req: WatchlistOperationRequest): Promise<WatchlistOperationApplyResponse | null> => {
      if (isGuest) return null;
      setError(null);
      try {
        const res = await api.applyWatchlistOperation(req);
        clearMediaDetailsCache();
        clearCatalogBrowseCache();
        setCatalogWatchlistOverrides({});
        await watchlistsState.refreshWatchlists();
        const targetId = res.watchlist.id;
        const targetName = res.watchlist.name;

        if (res.createdNewWatchlist) {
          watchlistsState.setSelectedWatchlistId(targetId);
          onResetPicked();
          router.pushNav({ watchlistId: targetId }, { watchlistName: targetName });
          pushUndo({
            label: t('undo.mixerCreated', { name: targetName, count: res.watchlist.itemCount }),
            undo: async () => {
              await watchlistsState.deleteWatchlist(targetId, onResetPicked);
              clearMediaDetailsCache();
              clearCatalogBrowseCache();
              setCatalogWatchlistOverrides({});
            },
            redo: async () => {
              await watchlistsState.restoreWatchlist(targetId);
              clearMediaDetailsCache();
              clearCatalogBrowseCache();
              setCatalogWatchlistOverrides({});
            },
          });
        } else {
          reloadActiveWatchlistIfAffected([targetId]);
          if (res.addedMediaIds.length > 0) {
            const addedIds = res.addedMediaIds;
            pushUndo({
              label: t('undo.mixerAdded', { count: addedIds.length, name: targetName }),
              undo: async () => {
                await api.patchWatchlistItems(targetId, { remove: addedIds });
                clearMediaDetailsCache();
                clearCatalogBrowseCache();
                setCatalogWatchlistOverrides({});
                await watchlistsState.refreshWatchlists();
                reloadActiveWatchlistIfAffected([targetId]);
              },
              redo: async () => {
                await api.patchWatchlistItems(targetId, { add: addedIds });
                clearMediaDetailsCache();
                clearCatalogBrowseCache();
                setCatalogWatchlistOverrides({});
                await watchlistsState.refreshWatchlists();
                reloadActiveWatchlistIfAffected([targetId]);
              },
            });
          }
        }
        return res;
      } catch (err: unknown) {
        if (err instanceof ApiError && err.status === 401) {
          onUnauthorized();
          return null;
        }
        setError(getErrorMessage(err));
        return null;
      }
    },
    [
      isGuest,
      onResetPicked,
      onUnauthorized,
      pushUndo,
      reloadActiveWatchlistIfAffected,
      router,
      setError,
      t,
      watchlistsState,
    ],
  );

  const handleDeleteWatchlistWithUndo = useCallback(
    async (id: string, name: string) => {
      const ok = await watchlistsState.deleteWatchlist(id, onResetPicked);
      if (ok && !isGuest) {
        pushUndo({
          label: t('library.undoDelete', { name }),
          undo: async () => {
            await watchlistsState.restoreWatchlist(id);
          },
          redo: async () => {
            await watchlistsState.deleteWatchlist(id, onResetPicked);
          },
        });
      }
      return ok;
    },
    [isGuest, onResetPicked, pushUndo, t, watchlistsState],
  );

  const handleRenameWatchlistWithUndo = useCallback(
    async (id: string, oldName: string, newName: string) => {
      const ok = await watchlistsState.renameWatchlist(id, newName);
      if (ok && !isGuest) {
        pushUndo({
          label: t('library.undoRename', { name: newName }),
          undo: async () => {
            await watchlistsState.renameWatchlist(id, oldName);
          },
          redo: async () => {
            await watchlistsState.renameWatchlist(id, newName);
          },
        });
      }
      return ok;
    },
    [isGuest, pushUndo, t, watchlistsState],
  );

  const handlePinWatchlistWithUndo = useCallback(
    async (id: string, currentlyPinned: boolean) => {
      const target =
        watchlistsState.watchlists.find((w) => w.id === id) ??
        watchlistsState.publicWatchlists.find((w) => w.id === id);
      const name = target?.name ?? 'Watchlist';
      const ok = currentlyPinned
        ? await watchlistsState.unpinWatchlist(id)
        : await watchlistsState.pinWatchlist(id);
      if (ok && !isGuest) {
        pushUndo({
          label: t(currentlyPinned ? 'library.undoUnpin' : 'library.undoPin', { name }),
          undo: async () => {
            if (currentlyPinned) {
              await watchlistsState.pinWatchlist(id);
            } else {
              await watchlistsState.unpinWatchlist(id);
            }
          },
          redo: async () => {
            if (currentlyPinned) {
              await watchlistsState.unpinWatchlist(id);
            } else {
              await watchlistsState.pinWatchlist(id);
            }
          },
        });
      }
      return ok;
    },
    [isGuest, pushUndo, t, watchlistsState],
  );

  const handleCreateLiveWatchlistWithUndo = useCallback(
    async (req: CreateLiveWatchlistRequest): Promise<WatchlistResponse | null> => {
      const created = await watchlistsState.createLiveWatchlist(req);
      if (!created) return null;
      onResetPicked();
      router.pushNav({ watchlistId: created.id }, { watchlistName: created.name });
      if (!isGuest) {
        pushUndo({
          label: t('undo.createdLiveWatchlist', { name: created.name }),
          undo: async () => {
            await watchlistsState.deleteWatchlist(created.id, onResetPicked);
          },
          redo: async () => {
            await watchlistsState.restoreWatchlist(created.id);
          },
        });
      }
      return created;
    },
    [isGuest, onResetPicked, pushUndo, router, t, watchlistsState],
  );

  const handleUpdateLiveWatchlist = useCallback(
    async (id: string, req: UpdateLiveWatchlistRequest): Promise<WatchlistResponse | null> => {
      const updated = await watchlistsState.updateLiveWatchlist(id, req);
      if (!updated) return null;
      reloadActiveWatchlistIfAffected([id]);
      return updated;
    },
    [reloadActiveWatchlistIfAffected, watchlistsState],
  );

  const handleSetTagsWithUndo = useCallback(
    async (
      id: string,
      name: string,
      previousTags: WatchlistTagResponse[],
      nextTags: WatchlistTagResponse[],
      previousLinks: WatchlistTagLinkResponse[] = [],
      nextLinks: WatchlistTagLinkResponse[] = [],
    ) => {
      const prevSlugs = previousTags.map((tag) => tag.slug);
      const nextSlugs = nextTags.map((tag) => tag.slug);
      const ok = await watchlistsState.setWatchlistTags(id, nextSlugs, nextLinks);
      if (ok && !isGuest) {
        pushUndo({
          label: t('library.undoTags', { name }),
          undo: async () => {
            await watchlistsState.setWatchlistTags(id, prevSlugs, previousLinks);
          },
          redo: async () => {
            await watchlistsState.setWatchlistTags(id, nextSlugs, nextLinks);
          },
        });
      }
      return ok;
    },
    [isGuest, pushUndo, t, watchlistsState],
  );

  return useMemo(
    () => ({
      catalogWatchlistOverrides,
      resolvingSearchKey,
      setResolvingSearchKey,
      resetCatalogWatchlistOverrides,
      ownedWatchlists,
      selectedOwnedWatchlist,
      handleToggleItemInWatchlistWithUndo,
      handleSaveWatchlistMembershipWithUndo,
      handleRemoveWatchlistItemWithUndo,
      handleOpenMediaWatchlistPicker,
      handleOpenCatalogWatchlistPicker,
      handleToggleCatalogItemInWatchlist,
      handleToggleCatalogItemSeen,
      handleApplyWatchlistOperationWithUndo,
      handleCreateLiveWatchlistWithUndo,
      handleUpdateLiveWatchlist,
      handleDeleteWatchlistWithUndo,
      handleRenameWatchlistWithUndo,
      handlePinWatchlistWithUndo,
      handleSetTagsWithUndo,
    }),
    [
      catalogWatchlistOverrides,
      handleApplyWatchlistOperationWithUndo,
      handleCreateLiveWatchlistWithUndo,
      handleUpdateLiveWatchlist,
      handleDeleteWatchlistWithUndo,
      handleOpenCatalogWatchlistPicker,
      handleOpenMediaWatchlistPicker,
      handlePinWatchlistWithUndo,
      handleRemoveWatchlistItemWithUndo,
      handleRenameWatchlistWithUndo,
      handleSaveWatchlistMembershipWithUndo,
      handleSetTagsWithUndo,
      handleToggleCatalogItemInWatchlist,
      handleToggleCatalogItemSeen,
      handleToggleItemInWatchlistWithUndo,
      ownedWatchlists,
      resetCatalogWatchlistOverrides,
      resolvingSearchKey,
      selectedOwnedWatchlist,
    ],
  );
}
