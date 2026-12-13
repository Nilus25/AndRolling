import { useCallback, useEffect, useMemo, useRef } from 'react';
import type { useAppRouter } from './useAppRouter';
import type { CatalogSearchRequest, DetailsModalSource } from './useModalStack';
import type { useWatchlistItems } from './useWatchlistItems';
import { telemetry } from '../telemetry';
import type { CatalogSearchItemResponse, MediaItemResponse } from '../types/api';
import { getSearchItemKey } from '../utils/catalogSearchKeys';
import { EMPTY_STRING_ARRAY } from '../utils/constants';
import { getErrorMessage, isAbortError } from '../utils/errors';
import { resolveCatalogTmdbMedia, toMediaItemResponseFromSearchHit } from '../utils/mediaMappers';

interface UseDetailsNavigationOptions {
  isGuest: boolean;
  effectiveWatchRegion: string;
  selectedWatchlistId: string | null;
  resolveWatchlistName: (id: string | null) => string | null;
  inProgressSet: Set<string>;
  itemsState: ReturnType<typeof useWatchlistItems>;
  router: ReturnType<typeof useAppRouter>;
  detailsModalItem: MediaItemResponse | null;
  detailsModalSource: DetailsModalSource | null;
  catalogModalItems: CatalogSearchItemResponse[];
  setDetailsModal: (item: MediaItemResponse | null, source?: DetailsModalSource | null) => void;
  setCatalogModalOpen: (open: boolean, initialQuery?: string) => void;
  setCatalogSearchRequest: (req: CatalogSearchRequest | null) => void;
  setResolvingSearchKey: (key: string | null) => void;
  setError: (error: string | null) => void;
}

export function useDetailsNavigation({
  isGuest,
  effectiveWatchRegion,
  selectedWatchlistId,
  resolveWatchlistName,
  inProgressSet,
  itemsState,
  router,
  detailsModalItem,
  detailsModalSource,
  catalogModalItems,
  setDetailsModal,
  setCatalogModalOpen,
  setCatalogSearchRequest,
  setResolvingSearchKey,
  setError,
}: UseDetailsNavigationOptions) {
  const resolveSearchAbortRef = useRef<AbortController | null>(null);
  useEffect(() => {
    return () => {
      resolveSearchAbortRef.current?.abort();
    };
  }, []);

  const handleOpenDetails = useCallback(
    (item: MediaItemResponse, surface: 'pick_card' | 'cinematheque' | 'profile') => {
      telemetry.trackEvent('title_action', { action: 'open_details', surface });
      setDetailsModal(item, surface);
      router.pushNav(
        { titleId: item.id },
        { titleName: item.title, releaseYear: item.releaseYear },
      );
    },
    [router, setDetailsModal],
  );

  const handleOpenProfileDetails = useCallback(
    (item: MediaItemResponse) => handleOpenDetails(item, 'profile'),
    [handleOpenDetails],
  );
  const handleOpenPickDetails = useCallback(
    (item: MediaItemResponse) => handleOpenDetails(item, 'pick_card'),
    [handleOpenDetails],
  );
  const handleOpenCinemathequeDetails = useCallback(
    (item: MediaItemResponse) => handleOpenDetails(item, 'cinematheque'),
    [handleOpenDetails],
  );

  const handleSelectSearchResult = useCallback(
    async (result: CatalogSearchItemResponse) => {
      setError(null);
      resolveSearchAbortRef.current?.abort();
      resolveSearchAbortRef.current = null;
      if (result.mediaId) {
        const nextItem = toMediaItemResponseFromSearchHit(result);
        setDetailsModal(nextItem, 'search');
        router.pushNav(
          { titleId: nextItem.id, browseOpen: true },
          { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
        );
        return;
      }
      if (isGuest || !result.tmdbId) return;
      const key = getSearchItemKey(result);
      const controller = new AbortController();
      resolveSearchAbortRef.current = controller;
      setResolvingSearchKey(key);
      try {
        const resolved = await resolveCatalogTmdbMedia({
          tmdbId: result.tmdbId,
          mediaType: result.mediaType,
          watchRegion: effectiveWatchRegion,
          signal: controller.signal,
        });
        if (controller.signal.aborted) return;
        setDetailsModal(resolved.item, 'search');
        router.pushNav(
          { titleId: resolved.item.id, browseOpen: true },
          { titleName: resolved.item.title, releaseYear: resolved.item.releaseYear },
        );
      } catch (err: unknown) {
        if (!isAbortError(err) && !controller.signal.aborted) {
          setError(getErrorMessage(err));
        }
      } finally {
        if (resolveSearchAbortRef.current === controller) {
          resolveSearchAbortRef.current = null;
          setResolvingSearchKey(null);
        }
      }
    },
    [effectiveWatchRegion, isGuest, router, setDetailsModal, setError, setResolvingSearchKey],
  );

  const handleSelectCatalogResultSync = useCallback(
    (result: CatalogSearchItemResponse) => {
      void handleSelectSearchResult(result);
    },
    [handleSelectSearchResult],
  );

  const detailsWatchlistIndex = useMemo(
    () =>
      detailsModalItem && detailsModalSource === 'cinematheque'
        ? itemsState.items.findIndex((row) => row.item.id === detailsModalItem.id)
        : -1,
    [detailsModalItem, detailsModalSource, itemsState.items],
  );
  const detailsCatalogIndex = useMemo(
    () =>
      detailsModalItem && detailsModalSource === 'search'
        ? catalogModalItems.findIndex(
            (entry) =>
              (entry.mediaId && entry.mediaId === detailsModalItem.id) ||
              (entry.tmdbId !== null &&
                detailsModalItem.tmdbId !== null &&
                entry.tmdbId === detailsModalItem.tmdbId &&
                entry.mediaType === detailsModalItem.mediaType),
          )
        : -1,
    [catalogModalItems, detailsModalItem, detailsModalSource],
  );
  const detailsHasPrev = detailsWatchlistIndex > 0 || detailsCatalogIndex > 0;
  const detailsHasNext =
    (detailsWatchlistIndex >= 0 && detailsWatchlistIndex < itemsState.items.length - 1) ||
    (detailsCatalogIndex >= 0 && detailsCatalogIndex < catalogModalItems.length - 1);

  const detailsPrefetchIds = useMemo(() => {
    if (detailsWatchlistIndex >= 0) {
      return itemsState.items
        .slice(Math.max(0, detailsWatchlistIndex - 1), detailsWatchlistIndex + 2)
        .filter((row) => row.item.id !== detailsModalItem?.id)
        .map((row) => row.item.id);
    }
    if (detailsCatalogIndex >= 0) {
      return catalogModalItems
        .slice(Math.max(0, detailsCatalogIndex - 1), detailsCatalogIndex + 2)
        .map((entry) => entry.mediaId)
        .filter((id): id is string => Boolean(id) && id !== detailsModalItem?.id);
    }
    return EMPTY_STRING_ARRAY;
  }, [
    catalogModalItems,
    detailsCatalogIndex,
    detailsModalItem?.id,
    detailsWatchlistIndex,
    itemsState.items,
  ]);

  const handleCloseDetails = useCallback(() => {
    setDetailsModal(null, null);
    router.navigateBackOrFallback(
      { titleId: null },
      { watchlistName: resolveWatchlistName(selectedWatchlistId) },
    );
  }, [resolveWatchlistName, router, selectedWatchlistId, setDetailsModal]);

  const handlePrevWatchlistDetails = useCallback(() => {
    if (detailsWatchlistIndex > 0) {
      const nextItem = itemsState.items[detailsWatchlistIndex - 1].item;
      setDetailsModal(nextItem);
      router.replaceNav(
        { titleId: nextItem.id },
        { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
      );
    }
  }, [detailsWatchlistIndex, itemsState.items, router, setDetailsModal]);

  const handleNextWatchlistDetails = useCallback(() => {
    if (detailsWatchlistIndex >= 0 && detailsWatchlistIndex < itemsState.items.length - 1) {
      const nextItem = itemsState.items[detailsWatchlistIndex + 1].item;
      setDetailsModal(nextItem);
      router.replaceNav(
        { titleId: nextItem.id },
        { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
      );
    }
  }, [detailsWatchlistIndex, itemsState.items, router, setDetailsModal]);

  const replaceDetailsFromCatalog = useCallback(
    async (result: CatalogSearchItemResponse) => {
      if (result.mediaId) {
        const nextItem = toMediaItemResponseFromSearchHit(result);
        setDetailsModal(nextItem);
        router.replaceNav(
          { titleId: nextItem.id, browseOpen: true },
          { titleName: nextItem.title, releaseYear: nextItem.releaseYear },
        );
        return;
      }
      if (!isGuest && result.tmdbId) {
        const resolved = await resolveCatalogTmdbMedia({
          tmdbId: result.tmdbId,
          mediaType: result.mediaType,
          watchRegion: effectiveWatchRegion,
        });
        setDetailsModal(resolved.item);
        router.replaceNav(
          { titleId: resolved.item.id, browseOpen: true },
          { titleName: resolved.item.title, releaseYear: resolved.item.releaseYear },
        );
      }
    },
    [effectiveWatchRegion, isGuest, router, setDetailsModal],
  );

  const handlePrevCatalogDetails = useCallback(() => {
    if (detailsCatalogIndex > 0) {
      void replaceDetailsFromCatalog(catalogModalItems[detailsCatalogIndex - 1]);
    }
  }, [catalogModalItems, detailsCatalogIndex, replaceDetailsFromCatalog]);

  const handleNextCatalogDetails = useCallback(() => {
    if (detailsCatalogIndex >= 0 && detailsCatalogIndex < catalogModalItems.length - 1) {
      void replaceDetailsFromCatalog(catalogModalItems[detailsCatalogIndex + 1]);
    }
  }, [catalogModalItems, detailsCatalogIndex, replaceDetailsFromCatalog]);

  const handleDetailsToggleSeen = useCallback(
    (mediaId: string, currentlySeen: boolean) =>
      itemsState.toggleSeen(mediaId, currentlySeen, {
        title: detailsModalItem?.title,
        item: detailsModalItem,
        wasInProgress: detailsModalItem ? inProgressSet.has(detailsModalItem.id) : false,
      }),
    [detailsModalItem, inProgressSet, itemsState],
  );

  const handleDetailsToggleProgress = useCallback(
    (mediaId: string, currentlyInProgress: boolean) =>
      itemsState.toggleProgress(mediaId, currentlyInProgress, {
        title: detailsModalItem?.title,
      }),
    [detailsModalItem?.title, itemsState],
  );

  const handleSelectTagFromViewer = useCallback(
    (slug: string) => {
      itemsState.setFilter((prev) => ({ ...prev, query: `tag:${slug}` }));
      setCatalogModalOpen(false);
      router.replaceNav(
        { browseOpen: false, browseQuery: '', titleId: null },
        { watchlistName: resolveWatchlistName(selectedWatchlistId) },
      );
    },
    [itemsState, resolveWatchlistName, router, selectedWatchlistId, setCatalogModalOpen],
  );

  const handleSearchCatalogFieldFromViewer = useCallback(
    (fieldQuery: string) => {
      setDetailsModal(null, null);
      setCatalogSearchRequest({
        query: fieldQuery,
        disableFilters: true,
        nonce: Date.now(),
      });
      setCatalogModalOpen(true);
      router.pushNav({ titleId: null, browseOpen: true, browseQuery: fieldQuery });
    },
    [router, setCatalogModalOpen, setCatalogSearchRequest, setDetailsModal],
  );

  return useMemo(
    () => ({
      detailsWatchlistIndex,
      detailsCatalogIndex,
      detailsHasPrev,
      detailsHasNext,
      detailsPrefetchIds,
      handleOpenProfileDetails,
      handleOpenPickDetails,
      handleOpenCinemathequeDetails,
      handleSelectCatalogResultSync,
      handleCloseDetails,
      handlePrevWatchlistDetails,
      handleNextWatchlistDetails,
      handlePrevCatalogDetails,
      handleNextCatalogDetails,
      handleDetailsToggleSeen,
      handleDetailsToggleProgress,
      handleSelectTagFromViewer,
      handleSearchCatalogFieldFromViewer,
    }),
    [
      detailsCatalogIndex,
      detailsHasNext,
      detailsHasPrev,
      detailsPrefetchIds,
      detailsWatchlistIndex,
      handleCloseDetails,
      handleDetailsToggleProgress,
      handleDetailsToggleSeen,
      handleNextCatalogDetails,
      handleNextWatchlistDetails,
      handleOpenCinemathequeDetails,
      handleOpenPickDetails,
      handleOpenProfileDetails,
      handlePrevCatalogDetails,
      handlePrevWatchlistDetails,
      handleSearchCatalogFieldFromViewer,
      handleSelectCatalogResultSync,
      handleSelectTagFromViewer,
    ],
  );
}
