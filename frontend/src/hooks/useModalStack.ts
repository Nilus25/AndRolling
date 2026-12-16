import { useCallback, useMemo, useReducer } from 'react';
import type { WatchlistMixerPreset } from '../components/WatchlistMixerTab';
import type {
  CatalogSearchItemResponse,
  MediaItemResponse,
} from '../types/api';

export interface MediaReviewSummaryUpdate {
  appRating: number | null;
  appRatingCount: number;
  userRating: number | null;
  lastWatchedAt: string | null;
}
import type { ParsedAppRoute } from '../utils/slug';

export type ImportModalSource = 'letterboxd' | 'imdb' | 'androlling';
export type DetailsModalSource = 'pick_card' | 'cinematheque' | 'search' | 'profile';

export interface CatalogSearchRequest {
  query: string;
  disableFilters?: boolean;
  nonce: number;
}

export interface WatchlistPickerTarget {
  mediaId: string;
  title: string;
  containingWatchlistIds: string[];
}

interface ModalStackState {
  accountModalOpen: boolean;
  importModalSource: ImportModalSource | null;
  libraryModalOpen: boolean;
  libraryInitialTab: 'tree' | 'search' | 'mixer' | 'friends';
  libraryMixerPreset: WatchlistMixerPreset | null;
  reviewModalItem: MediaItemResponse | null;
  detailsModalItem: MediaItemResponse | null;
  detailsModalSource: DetailsModalSource | null;
  catalogModalOpen: boolean;
  catalogModalInitialQuery: string;
  catalogClearQueryNonce: number;
  catalogSearchRequest: CatalogSearchRequest | null;
  catalogModalItems: CatalogSearchItemResponse[];
  watchlistPickerTarget: WatchlistPickerTarget | null;
  roomModalOpen: boolean;
}

type ModalStackAction =
  | { type: 'setAccountOpen'; open: boolean }
  | { type: 'setImportSource'; source: ImportModalSource | null }
  | {
      type: 'openLibrary';
      tab: 'tree' | 'search' | 'mixer' | 'friends';
      preset: WatchlistMixerPreset | null;
    }
  | { type: 'closeLibrary' }
  | { type: 'setReviewItem'; item: MediaItemResponse | null }
  | {
      type: 'setDetails';
      item: MediaItemResponse | null;
      source?: DetailsModalSource | null;
    }
  | { type: 'setCatalogOpen'; open: boolean; initialQuery?: string }
  | { type: 'clearCatalogQuery' }
  | { type: 'setCatalogSearchRequest'; request: CatalogSearchRequest | null }
  | { type: 'setCatalogItems'; items: CatalogSearchItemResponse[] }
  | { type: 'setWatchlistPickerTarget'; target: WatchlistPickerTarget | null }
  | { type: 'setRoomOpen'; open: boolean }
  | { type: 'patchReviewSummary'; mediaId: string; summary: MediaReviewSummaryUpdate }
  | {
      type: 'markCatalogItemResolved';
      tmdbId: number;
      mediaType: string;
      mediaId: string;
      containingIds: string[];
    }
  | { type: 'clearSessionModals' };

function createInitialState(parsedInitialRoute: ParsedAppRoute | null): ModalStackState {
  const isInitialBrowse = parsedInitialRoute?.kind === 'browse';
  return {
    accountModalOpen: false,
    importModalSource: null,
    libraryModalOpen: false,
    libraryInitialTab: 'tree',
    libraryMixerPreset: null,
    reviewModalItem: null,
    detailsModalItem: null,
    detailsModalSource: null,
    catalogModalOpen: isInitialBrowse,
    catalogModalInitialQuery: isInitialBrowse ? parsedInitialRoute.query : '',
    catalogClearQueryNonce: 0,
    catalogSearchRequest: null,
    catalogModalItems: [],
    watchlistPickerTarget: null,
    roomModalOpen: false,
  };
}

function modalStackReducer(state: ModalStackState, action: ModalStackAction): ModalStackState {
  switch (action.type) {
    case 'setAccountOpen':
      return state.accountModalOpen === action.open
        ? state
        : { ...state, accountModalOpen: action.open };
    case 'setImportSource':
      return { ...state, importModalSource: action.source };
    case 'openLibrary':
      return {
        ...state,
        libraryModalOpen: true,
        libraryInitialTab: action.tab,
        libraryMixerPreset: action.preset,
      };
    case 'closeLibrary':
      return state.libraryModalOpen ? { ...state, libraryModalOpen: false } : state;
    case 'setReviewItem':
      return { ...state, reviewModalItem: action.item };
    case 'setDetails':
      return {
        ...state,
        detailsModalItem: action.item,
        detailsModalSource:
          action.item === null
            ? null
            : action.source !== undefined
              ? action.source
              : state.detailsModalSource,
      };
    case 'setCatalogOpen':
      return {
        ...state,
        catalogModalOpen: action.open,
        catalogModalInitialQuery:
          action.initialQuery !== undefined ? action.initialQuery : state.catalogModalInitialQuery,
        catalogSearchRequest: action.open ? state.catalogSearchRequest : null,
      };
    case 'clearCatalogQuery':
      return {
        ...state,
        catalogModalInitialQuery: '',
        catalogClearQueryNonce: state.catalogClearQueryNonce + 1,
      };
    case 'setCatalogSearchRequest':
      return { ...state, catalogSearchRequest: action.request };
    case 'setCatalogItems':
      return { ...state, catalogModalItems: action.items };
    case 'setWatchlistPickerTarget':
      return { ...state, watchlistPickerTarget: action.target };
    case 'setRoomOpen':
      return state.roomModalOpen === action.open
        ? state
        : { ...state, roomModalOpen: action.open };
    case 'patchReviewSummary': {
      const { mediaId, summary } = action;
      const patchMedia = (item: MediaItemResponse | null): MediaItemResponse | null =>
        item && item.id === mediaId
          ? {
              ...item,
              appRating: summary.appRating,
              appRatingCount: summary.appRatingCount,
              userRating: summary.userRating,
              lastWatchedAt: summary.lastWatchedAt,
            }
          : item;
      return {
        ...state,
        reviewModalItem: patchMedia(state.reviewModalItem),
        detailsModalItem: patchMedia(state.detailsModalItem),
        catalogModalItems: state.catalogModalItems.map((entry) =>
          entry.mediaId === mediaId
            ? {
                ...entry,
                appRating: summary.appRating,
                appRatingCount: summary.appRatingCount,
                userRating: summary.userRating,
              }
            : entry,
        ),
      };
    }
    case 'markCatalogItemResolved':
      return {
        ...state,
        catalogModalItems: state.catalogModalItems.map((entry) =>
          entry.mediaId === null &&
          entry.tmdbId === action.tmdbId &&
          entry.mediaType === action.mediaType
            ? {
                ...entry,
                mediaId: action.mediaId,
                inLocalCatalog: true,
                inOwnedWatchlistIds: action.containingIds,
              }
            : entry,
        ),
      };
    case 'clearSessionModals':
      return {
        ...state,
        watchlistPickerTarget: null,
        catalogModalItems: [],
        detailsModalItem: null,
        detailsModalSource: null,
        reviewModalItem: null,
        roomModalOpen: false,
      };
  }
}

export function useModalStack(
  parsedInitialRoute: ParsedAppRoute | null,
  hasPendingCsvUpdate: boolean,
) {
  const [state, dispatch] = useReducer(
    modalStackReducer,
    parsedInitialRoute,
    createInitialState,
  );

  const openAccountModal = useCallback(() => {
    dispatch({ type: 'setAccountOpen', open: true });
  }, []);
  const closeAccountModal = useCallback(() => {
    dispatch({ type: 'setAccountOpen', open: false });
  }, []);
  const openImportModal = useCallback((source: ImportModalSource) => {
    dispatch({ type: 'setImportSource', source });
  }, []);
  const closeImportModal = useCallback(() => {
    dispatch({ type: 'setImportSource', source: null });
  }, []);
  const openLibraryTree = useCallback(() => {
    dispatch({ type: 'openLibrary', tab: 'tree', preset: null });
  }, []);
  const openLibraryMixerPreset = useCallback((preset: WatchlistMixerPreset) => {
    dispatch({ type: 'openLibrary', tab: 'mixer', preset });
  }, []);
  const closeLibraryModal = useCallback(() => {
    dispatch({ type: 'closeLibrary' });
  }, []);
  const setReviewModalItem = useCallback((item: MediaItemResponse | null) => {
    dispatch({ type: 'setReviewItem', item });
  }, []);
  const setDetailsModal = useCallback(
    (item: MediaItemResponse | null, source?: DetailsModalSource | null) => {
      dispatch({ type: 'setDetails', item, source });
    },
    [],
  );
  const setCatalogModalOpen = useCallback((open: boolean, initialQuery?: string) => {
    dispatch({ type: 'setCatalogOpen', open, initialQuery });
  }, []);
  const clearCatalogQuery = useCallback(() => {
    dispatch({ type: 'clearCatalogQuery' });
  }, []);
  const setCatalogSearchRequest = useCallback((request: CatalogSearchRequest | null) => {
    dispatch({ type: 'setCatalogSearchRequest', request });
  }, []);
  const setCatalogModalItems = useCallback((items: CatalogSearchItemResponse[]) => {
    dispatch({ type: 'setCatalogItems', items });
  }, []);
  const setWatchlistPickerTarget = useCallback((target: WatchlistPickerTarget | null) => {
    dispatch({ type: 'setWatchlistPickerTarget', target });
  }, []);
  const openRoomModal = useCallback(() => {
    dispatch({ type: 'setRoomOpen', open: true });
  }, []);
  const closeRoomModal = useCallback(() => {
    dispatch({ type: 'setRoomOpen', open: false });
  }, []);
  const patchReviewSummary = useCallback(
    (mediaId: string, summary: MediaReviewSummaryUpdate) => {
      dispatch({ type: 'patchReviewSummary', mediaId, summary });
    },
    [],
  );
  const markCatalogItemResolved = useCallback(
    (tmdbId: number, mediaType: string, mediaId: string, containingIds: string[]) => {
      dispatch({ type: 'markCatalogItemResolved', tmdbId, mediaType, mediaId, containingIds });
    },
    [],
  );
  const clearSessionModals = useCallback(() => {
    dispatch({ type: 'clearSessionModals' });
  }, []);

  const anyModalOpen = Boolean(
    state.accountModalOpen ||
      state.libraryModalOpen ||
      state.reviewModalItem ||
      state.detailsModalItem ||
      state.catalogModalOpen ||
      state.watchlistPickerTarget ||
      state.roomModalOpen ||
      hasPendingCsvUpdate,
  );

  return useMemo(
    () => ({
      ...state,
      anyModalOpen,
      openAccountModal,
      closeAccountModal,
      openImportModal,
      closeImportModal,
      openLibraryTree,
      openLibraryMixerPreset,
      closeLibraryModal,
      setReviewModalItem,
      setDetailsModal,
      setCatalogModalOpen,
      clearCatalogQuery,
      setCatalogSearchRequest,
      setCatalogModalItems,
      setWatchlistPickerTarget,
      openRoomModal,
      closeRoomModal,
      patchReviewSummary,
      markCatalogItemResolved,
      clearSessionModals,
    }),
    [
      anyModalOpen,
      clearCatalogQuery,
      clearSessionModals,
      closeAccountModal,
      closeImportModal,
      closeLibraryModal,
      closeRoomModal,
      markCatalogItemResolved,
      openAccountModal,
      openImportModal,
      openLibraryMixerPreset,
      openLibraryTree,
      openRoomModal,
      patchReviewSummary,
      setCatalogModalItems,
      setCatalogModalOpen,
      setCatalogSearchRequest,
      setDetailsModal,
      setReviewModalItem,
      setWatchlistPickerTarget,
      state,
    ],
  );
}
