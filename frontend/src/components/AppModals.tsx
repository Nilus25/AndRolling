import { Suspense, lazy } from 'react';
import { api } from '../api/client';
import type { useDetailsNavigation } from '../hooks/useDetailsNavigation';
import type { useFriends } from '../hooks/useFriends';
import type { MediaReviewSummaryUpdate, useModalStack } from '../hooks/useModalStack';
import type { usePwa } from '../hooks/usePwa';
import type { useRoulette } from '../hooks/useRoulette';
import type { useAppRouter } from '../hooks/useAppRouter';
import type { useWatchlistItems } from '../hooks/useWatchlistItems';
import type { useWatchlistMembershipActions } from '../hooks/useWatchlistMembershipActions';
import type { useWatchlists } from '../hooks/useWatchlists';
import { useI18n } from '../i18n';
import type {
  CatalogSearchItemResponse,
  QueryFlavor,
  UserSubscription,
  WatchlistResponse,
} from '../types/api';
import type { AutocompleteWatchlistOption } from '../utils/query';
import { WatchlistMembershipModal } from './WatchlistMembershipPicker';

const AccountModal = lazy(() =>
  import('./AccountModal').then((m) => ({ default: m.AccountModal })),
);
const UpdateDiffModal = lazy(() =>
  import('./UpdateDiffModal').then((m) => ({ default: m.UpdateDiffModal })),
);
const ReviewModal = lazy(() =>
  import('./ReviewModal').then((m) => ({ default: m.ReviewModal })),
);
const TitleViewerModal = lazy(() =>
  import('./TitleViewerModal').then((m) => ({ default: m.TitleViewerModal })),
);
const LibraryModal = lazy(() =>
  import('./LibraryModal').then((m) => ({ default: m.LibraryModal })),
);
const ImportModal = lazy(() =>
  import('./ImportModal').then((m) => ({ default: m.ImportModal })),
);
const CatalogSearchModal = lazy(() =>
  import('./CatalogSearchModal').then((m) => ({ default: m.CatalogSearchModal })),
);
const WatchlistRoomModal = lazy(() =>
  import('./WatchlistRoomModal').then((m) => ({ default: m.WatchlistRoomModal })),
);

interface AppModalsProps {
  isGuest: boolean;
  userId: string | null;
  username: string | undefined;
  queryFlavor: QueryFlavor;
  isAdmin: boolean;
  accountWatchRegion: string | null;
  effectiveWatchRegion: string;
  effectiveSubscriptions: UserSubscription[];
  filterSubscriptionRegionLabel: string;
  filterMetadata: ReturnType<typeof import('../hooks/useAuth').useAuth>['metadata'];
  availableWatchlists?: readonly AutocompleteWatchlistOption[];
  seenSet: Set<string>;
  inProgressSet: Set<string>;
  modals: ReturnType<typeof useModalStack>;
  watchlistsState: ReturnType<typeof useWatchlists>;
  friendsState?: ReturnType<typeof useFriends>;
  activeWatchlist?: WatchlistResponse | null;
  itemsState: ReturnType<typeof useWatchlistItems>;
  roulette: ReturnType<typeof useRoulette>;
  membership: ReturnType<typeof useWatchlistMembershipActions>;
  detailsNav: ReturnType<typeof useDetailsNavigation>;
  router: ReturnType<typeof useAppRouter>;
  pwa: ReturnType<typeof usePwa>;
  resolveWatchlistName: (id: string | null) => string | null;
  onFlavorUpdated: (nextFlavor: QueryFlavor) => void;
  onWatchPreferencesUpdated: (region: string | null, subs: UserSubscription[]) => void;
  onOpenLibraryImport: () => void;
  onOpenSettingsImport: () => void;
  onClearCatalogQuery: () => void;
  onCloseCatalogModal: () => void;
  onReviewUpdated: (mediaId: string, summary: MediaReviewSummaryUpdate) => void;
  onNavigateToAdmin: () => void;
  onAccountRestored: () => Promise<void>;
  onSelectCatalogResult: (result: CatalogSearchItemResponse) => void;
  onUnauthorized?: () => void;
  onRegisterUndo?: (command: {
    label: string;
    undo: () => Promise<void>;
    redo: () => Promise<void>;
  }) => void;
}

export function AppModals({
  isGuest,
  userId,
  username,
  queryFlavor,
  isAdmin,
  accountWatchRegion,
  effectiveWatchRegion,
  effectiveSubscriptions,
  filterSubscriptionRegionLabel,
  filterMetadata,
  availableWatchlists,
  seenSet,
  inProgressSet,
  modals,
  watchlistsState,
  friendsState,
  activeWatchlist = null,
  itemsState,
  roulette,
  membership,
  detailsNav,
  router,
  pwa,
  resolveWatchlistName,
  onFlavorUpdated,
  onWatchPreferencesUpdated,
  onOpenLibraryImport,
  onOpenSettingsImport,
  onClearCatalogQuery,
  onCloseCatalogModal,
  onReviewUpdated,
  onNavigateToAdmin,
  onAccountRestored,
  onSelectCatalogResult,
  onUnauthorized,
  onRegisterUndo,
}: AppModalsProps) {
  const { t } = useI18n();

  return (
    <>
      {modals.libraryModalOpen && (
        <Suspense fallback={null}>
          <LibraryModal
            isGuest={isGuest}
            library={watchlistsState.library}
            watchlists={watchlistsState.watchlists}
            publicWatchlists={watchlistsState.publicWatchlists}
            virtualLists={watchlistsState.virtualLists}
            selectedWatchlistId={watchlistsState.selectedWatchlistId}
            onClose={modals.closeLibraryModal}
            onSelectWatchlist={(id) => {
              watchlistsState.setSelectedWatchlistId(id);
              roulette.setPicked(null);
              router.pushNav({ watchlistId: id }, { watchlistName: resolveWatchlistName(id) });
            }}
            onSelectPublicHit={(hit) => {
              watchlistsState.selectPublicHit(hit);
              roulette.setPicked(null);
              router.pushNav({ watchlistId: hit.id }, { watchlistName: hit.name });
            }}
            onPinWatchlist={membership.handlePinWatchlistWithUndo}
            onImportWatchlist={watchlistsState.importWatchlist}
            onCreateEmptyWatchlist={watchlistsState.createEmptyWatchlist}
            onUpdateWatchlistCsv={watchlistsState.previewCsvUpdate}
            onChangeVisibility={watchlistsState.changeVisibility}
            onRenameWatchlist={membership.handleRenameWatchlistWithUndo}
            onCloneWatchlist={watchlistsState.cloneWatchlist}
            onDeleteWatchlist={membership.handleDeleteWatchlistWithUndo}
            onSetWatchlistTags={membership.handleSetTagsWithUndo}
            onSubscribeByCode={watchlistsState.subscribeByCode}
            onSubscribePublic={watchlistsState.subscribePublic}
            onUnsubscribe={(id) => watchlistsState.unsubscribe(id, () => roulette.setPicked(null))}
            onLeaveSharedWatchlist={(id) =>
              watchlistsState.leaveDirectSharedWatchlist(id, () => roulette.setPicked(null))
            }
            onRefreshLibrary={watchlistsState.refreshWatchlists}
            friendsState={!isGuest ? friendsState : undefined}
            onOpenImport={!isGuest ? onOpenLibraryImport : undefined}
            initialTab={modals.libraryInitialTab}
            initialMixerPreset={modals.libraryMixerPreset}
            filter={itemsState.filter}
            quickSearch={itemsState.quickSearch}
            filterMetadata={filterMetadata}
            queryFlavor={queryFlavor}
            effectiveWatchRegion={filterSubscriptionRegionLabel}
            subscriptionCount={effectiveSubscriptions.length}
            availableWatchlists={availableWatchlists}
            onFilterChange={itemsState.setFilter}
            onFilterReset={itemsState.resetFilter}
            onOpenWatchSettings={modals.openAccountModal}
            onApplyWatchlistOperation={
              !isGuest ? membership.handleApplyWatchlistOperationWithUndo : undefined
            }
            onCreateLiveWatchlist={
              !isGuest ? membership.handleCreateLiveWatchlistWithUndo : undefined
            }
            onUpdateLiveWatchlist={!isGuest ? membership.handleUpdateLiveWatchlist : undefined}
            onSyncWatchlistLike={watchlistsState.syncWatchlistLike}
            closeDisabled={Boolean(modals.importModalSource)}
          />
        </Suspense>
      )}

      {modals.catalogModalOpen && (
        <Suspense fallback={null}>
          <CatalogSearchModal
            initialQuery={modals.catalogModalInitialQuery}
            searchRequest={modals.catalogSearchRequest}
            isGuest={isGuest}
            resolvingKey={membership.resolvingSearchKey}
            closeDisabled={Boolean(modals.detailsModalItem) || Boolean(modals.watchlistPickerTarget)}
            watchlists={watchlistsState.watchlists}
            publicWatchlists={watchlistsState.publicWatchlists}
            virtualLists={watchlistsState.virtualLists}
            selectedWatchlistId={watchlistsState.selectedWatchlistId}
            selectedOwnedWatchlist={membership.selectedOwnedWatchlist}
            watchlistOverrides={membership.catalogWatchlistOverrides}
            seenSet={seenSet}
            filter={itemsState.filter}
            metadata={filterMetadata}
            flavor={queryFlavor}
            effectiveWatchRegion={filterSubscriptionRegionLabel}
            subscriptionCount={effectiveSubscriptions.length}
            onFilterChange={itemsState.setFilter}
            onFilterReset={itemsState.resetFilter}
            onOpenWatchSettings={modals.openAccountModal}
            onToggleInActiveWatchlist={membership.handleToggleCatalogItemInWatchlist}
            onOpenWatchlistPicker={membership.handleOpenCatalogWatchlistPicker}
            onToggleSeen={membership.handleToggleCatalogItemSeen}
            onItemsChange={modals.setCatalogModalItems}
            onSelectResult={onSelectCatalogResult}
            onClearCatalogQuery={onClearCatalogQuery}
            onClose={onCloseCatalogModal}
          />
        </Suspense>
      )}

      {!isGuest && modals.watchlistPickerTarget && (
        <WatchlistMembershipModal
          key={modals.watchlistPickerTarget.mediaId}
          title={modals.watchlistPickerTarget.title}
          mediaId={modals.watchlistPickerTarget.mediaId}
          ownedWatchlists={membership.ownedWatchlists}
          containingWatchlistIds={
            membership.catalogWatchlistOverrides[modals.watchlistPickerTarget.mediaId] ??
            modals.watchlistPickerTarget.containingWatchlistIds
          }
          onSave={membership.handleSaveWatchlistMembershipWithUndo}
          onCreateEmptyWatchlist={watchlistsState.createEmptyWatchlist}
          onClose={() => modals.setWatchlistPickerTarget(null)}
        />
      )}

      {modals.roomModalOpen && activeWatchlist && (
        <Suspense fallback={null}>
          <WatchlistRoomModal
            watchlist={activeWatchlist}
            isGuest={isGuest}
            closeDisabled={Boolean(modals.detailsModalItem)}
            onClose={modals.closeRoomModal}
            onUnauthorized={onUnauthorized}
            onOpenTitle={detailsNav.handleOpenCinemathequeDetails}
            onWatchlistMutated={async () => {
              await watchlistsState.refreshWatchlists();
              await itemsState.loadItems();
            }}
            onRegisterUndo={!isGuest ? onRegisterUndo : undefined}
          />
        </Suspense>
      )}

      {modals.detailsModalItem && (
        <Suspense fallback={null}>
          <TitleViewerModal
            item={modals.detailsModalItem}
            seen={seenSet.has(modals.detailsModalItem.id)}
            inProgress={inProgressSet.has(modals.detailsModalItem.id)}
            isGuest={isGuest}
            watchRegion={effectiveWatchRegion}
            subscriptions={effectiveSubscriptions}
            onClose={detailsNav.handleCloseDetails}
            hasPrev={detailsNav.detailsHasPrev}
            hasNext={detailsNav.detailsHasNext}
            onPrev={
              detailsNav.detailsWatchlistIndex >= 0
                ? detailsNav.handlePrevWatchlistDetails
                : detailsNav.detailsCatalogIndex >= 0
                  ? detailsNav.handlePrevCatalogDetails
                  : undefined
            }
            onNext={
              detailsNav.detailsWatchlistIndex >= 0
                ? detailsNav.handleNextWatchlistDetails
                : detailsNav.detailsCatalogIndex >= 0
                  ? detailsNav.handleNextCatalogDetails
                  : undefined
            }
            prefetchIds={detailsNav.detailsPrefetchIds}
            onToggleSeen={detailsNav.handleDetailsToggleSeen}
            onToggleProgress={detailsNav.handleDetailsToggleProgress}
            onOpenReview={!isGuest ? modals.setReviewModalItem : undefined}
            onSelectTag={detailsNav.handleSelectTagFromViewer}
            onSearchCatalogField={detailsNav.handleSearchCatalogFieldFromViewer}
            ownedWatchlists={membership.ownedWatchlists}
            selectedOwnedWatchlist={membership.selectedOwnedWatchlist}
            onToggleInActiveWatchlist={membership.handleToggleItemInWatchlistWithUndo}
            onSaveWatchlistMembership={membership.handleSaveWatchlistMembershipWithUndo}
            onCreateEmptyWatchlist={watchlistsState.createEmptyWatchlist}
            contextWatchlist={
              modals.detailsModalSource === 'cinematheque' ||
              modals.detailsModalSource === 'pick_card'
                ? activeWatchlist
                : null
            }
          />
        </Suspense>
      )}

      {!isGuest && modals.reviewModalItem && (
        <Suspense fallback={null}>
          <ReviewModal
            item={modals.reviewModalItem}
            apiClient={api}
            onClose={() => modals.setReviewModalItem(null)}
            onUpdated={onReviewUpdated}
          />
        </Suspense>
      )}

      <Suspense fallback={null}>
        {modals.accountModalOpen && (isGuest || username !== undefined) && (
          <AccountModal
            key={userId ?? 'guest'}
            username={username ?? t('profile.guestLabel')}
            queryFlavor={queryFlavor}
            isAdmin={isAdmin}
            isGuest={isGuest}
            watchRegion={accountWatchRegion}
            subscriptions={effectiveSubscriptions}
            onFlavorUpdated={onFlavorUpdated}
            onWatchPreferencesUpdated={onWatchPreferencesUpdated}
            onOpenImport={!isGuest ? onOpenSettingsImport : undefined}
            closeDisabled={Boolean(modals.importModalSource)}
            onOpenAdmin={onNavigateToAdmin}
            onClose={modals.closeAccountModal}
            pwa={pwa}
          />
        )}

        {!isGuest && modals.importModalSource && (
          <ImportModal
            initialTab={modals.importModalSource}
            onImportWatchlist={watchlistsState.importWatchlist}
            onAccountRestored={onAccountRestored}
            onClose={modals.closeImportModal}
          />
        )}

        {!isGuest && watchlistsState.pendingUpdate && (
          <UpdateDiffModal
            watchlistName={watchlistsState.pendingUpdate.watchlistName}
            fileName={watchlistsState.pendingUpdate.file.name}
            preview={watchlistsState.pendingUpdate.preview}
            busy={watchlistsState.applyingUpdate}
            onCancel={watchlistsState.cancelCsvUpdate}
            onConfirm={(options) =>
              watchlistsState.confirmCsvUpdate(options, itemsState.loadItems)
            }
          />
        )}
      </Suspense>
    </>
  );
}
