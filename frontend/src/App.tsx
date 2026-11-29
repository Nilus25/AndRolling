import { Suspense, lazy, useCallback, useEffect, useRef, useState } from 'react';
import { Clapperboard, ListVideo } from 'lucide-react';
import { AuthPanel } from './components/AuthPanel';
import { FilterPanel } from './components/FilterPanel';
import { PickCard } from './components/PickCard';
import { ProfileBar } from './components/ProfileBar';
import { WatchlistBar } from './components/WatchlistBar';
import { WatchlistBrowser } from './components/WatchlistBrowser';
import { BrandHeader } from './components/ui/BrandHeader';
import { ErrorBanner } from './components/ui/ErrorBanner';
import { useAuth } from './hooks/useAuth';
import { useRoulette } from './hooks/useRoulette';
import { useWatchlistItems } from './hooks/useWatchlistItems';
import { useWatchlists } from './hooks/useWatchlists';

const AccountModal = lazy(() =>
  import('./components/AccountModal').then((m) => ({ default: m.AccountModal })),
);
const UpdateDiffModal = lazy(() =>
  import('./components/UpdateDiffModal').then((m) => ({ default: m.UpdateDiffModal })),
);

export function App() {
  const [error, setError] = useState<string | null>(null);
  const [accountModalOpen, setAccountModalOpen] = useState(false);
  const [mobileTab, setMobileTab] = useState<'roulette' | 'watchlist'>('roulette');

  const sessionLoadedRef = useRef<(loadedUserId: string) => Promise<void>>(async () => {});
  const unauthorizedRef = useRef<() => void>(() => {});
  const afterSpinRef = useRef<() => void>(() => {});

  const handleSessionLoaded = useCallback(async (loadedUserId: string) => {
    await sessionLoadedRef.current(loadedUserId);
  }, []);

  const handleUnauthorized = useCallback(() => {
    unauthorizedRef.current();
  }, []);

  const handleAfterSpinComplete = useCallback(() => {
    afterSpinRef.current();
  }, []);

  const auth = useAuth({
    onError: setError,
    onSessionLoaded: handleSessionLoaded,
  });

  const watchlistsState = useWatchlists({
    userId: auth.userId,
    onError: setError,
    onUnauthorized: handleUnauthorized,
  });

  const itemsState = useWatchlistItems({
    userId: auth.userId,
    selectedWatchlistId: watchlistsState.selectedWatchlistId,
    metadata: auth.metadata,
    onError: setError,
    onUnauthorized: handleUnauthorized,
    onMeUpdated: auth.refreshMe,
  });

  const roulette = useRoulette({
    selectedWatchlistId: watchlistsState.selectedWatchlistId,
    filter: itemsState.filter,
    onError: setError,
    onUnauthorized: handleUnauthorized,
    onAfterSpinComplete: handleAfterSpinComplete,
  });

  const { hydrateFilterForUser, resetItemsAndFilters } = itemsState;
  const { refreshWatchlists, resetWatchlists } = watchlistsState;
  const { clearLocalSession, refreshMe } = auth;
  const { resetRoulette } = roulette;

  useEffect(() => {
    sessionLoadedRef.current = async (loadedUserId: string) => {
      hydrateFilterForUser(loadedUserId);
      await refreshWatchlists();
    };
  }, [hydrateFilterForUser, refreshWatchlists]);

  useEffect(() => {
    unauthorizedRef.current = () => {
      clearLocalSession();
      resetWatchlists();
      resetItemsAndFilters();
      resetRoulette();
      setAccountModalOpen(false);
    };
  }, [clearLocalSession, resetItemsAndFilters, resetRoulette, resetWatchlists]);

  useEffect(() => {
    afterSpinRef.current = () => {
      void refreshMe();
    };
  }, [refreshMe]);

  const handleLogout = useCallback(async () => {
    await auth.logout();
    watchlistsState.resetWatchlists();
    itemsState.resetItemsAndFilters();
    roulette.resetRoulette();
    setAccountModalOpen(false);
  }, [auth, itemsState, roulette, watchlistsState]);

  const handleMarkLastSeen = useCallback(
    async (imdbId: string) => {
      await itemsState.toggleSeen(imdbId, false);
      auth.setLastGeneratedPrompt(null);
    },
    [auth, itemsState],
  );

  if (!auth.authChecked) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-[#090118] text-sm font-bold text-[#FF8DC7]">
        Loading Cinema Roulette...
      </div>
    );
  }

  if (!auth.userDetails) {
    return (
      <AuthPanel
        onLogin={auth.login}
        onRegister={auth.register}
        onClearError={auth.clearAuthError}
        error={auth.authError}
      />
    );
  }

  const seenSet = new Set(auth.userDetails.seenItems.map((item) => item.imdbId));
  const pickedIsSeen = roulette.picked ? seenSet.has(roulette.picked.imdbId) : false;

  return (
    <div className="min-h-screen bg-[#090118] pb-20 lg:pb-8">
      <BrandHeader compact />

      <main className="mx-auto max-w-7xl px-4 py-5 space-y-5">
        {error && <ErrorBanner message={error} onDismiss={() => setError(null)} />}

        <div className="grid gap-5 lg:grid-cols-12 lg:items-start">
          <aside className="space-y-4 lg:col-span-4 xl:col-span-3">
            <ProfileBar
              username={auth.userDetails.name}
              onOpenAccount={() => setAccountModalOpen(true)}
              onLogout={handleLogout}
              lastGeneratedPrompt={auth.lastGeneratedPrompt}
              recentSeen={auth.userDetails.seenItems.slice(0, 4)}
              onMarkLastSeen={handleMarkLastSeen}
              onDismissPrompt={() => auth.setLastGeneratedPrompt(null)}
              stats={{
                totalSeen: auth.userDetails.seenItems.length,
                seenInWatchlist: Math.max(0, itemsState.totalItems - itemsState.unseenCount),
                watchlistTotal: itemsState.totalItems,
                topGenre: itemsState.topGenre,
              }}
            />

            <WatchlistBar
              watchlists={watchlistsState.watchlists}
              publicWatchlists={watchlistsState.publicWatchlists}
              selectedWatchlistId={watchlistsState.selectedWatchlistId}
              onSelectWatchlist={(id) => {
                watchlistsState.setSelectedWatchlistId(id);
                roulette.setPicked(null);
              }}
              onImportWatchlist={watchlistsState.importWatchlist}
              onUpdateWatchlistCsv={watchlistsState.previewCsvUpdate}
              onChangeVisibility={watchlistsState.changeVisibility}
              onSubscribeByCode={watchlistsState.subscribeByCode}
              onSubscribePublic={watchlistsState.subscribePublic}
              onUnsubscribe={(id) => watchlistsState.unsubscribe(id, () => roulette.setPicked(null))}
              onDeleteWatchlist={(id) =>
                watchlistsState.deleteWatchlist(id, () => roulette.setPicked(null))
              }
              stats={
                watchlistsState.selectedWatchlistId
                  ? {
                      total: itemsState.totalItems,
                      unseenCount: itemsState.unseenCount,
                      avgRating:
                        itemsState.avgRating !== null ? itemsState.avgRating.toFixed(1) : null,
                      topGenre: itemsState.topGenre,
                    }
                  : null
              }
            />
          </aside>

          <div className="space-y-4 lg:col-span-8 xl:col-span-9">
            <FilterPanel
              metadata={auth.metadata}
              filter={itemsState.filter}
              flavor={auth.userDetails.queryFlavor}
              onChange={itemsState.setFilter}
              onReset={itemsState.resetFilter}
            />

            <section className={mobileTab === 'roulette' ? 'block' : 'hidden lg:block'}>
              <PickCard
                hasWatchlist={Boolean(watchlistsState.selectedWatchlistId)}
                queryValid={itemsState.queryValidation.valid}
                candidates={roulette.reelCandidates}
                candidateCount={
                  itemsState.filter.excludeSeen ? itemsState.unseenCount : itemsState.totalItems
                }
                loading={roulette.picking}
                spinning={roulette.reelSpinning}
                spinKey={roulette.reelSpinKey}
                reelWinner={roulette.reelWinner}
                picked={roulette.picked}
                pickedIsSeen={pickedIsSeen}
                spinHistory={roulette.spinHistory}
                onPick={roulette.spin}
                onSpinComplete={roulette.handleSpinComplete}
                onSelectFromHistory={roulette.selectFromHistory}
                onToggleSeen={itemsState.toggleSeen}
              />
            </section>

            <section className={mobileTab === 'watchlist' ? 'block' : 'hidden lg:block'}>
              <WatchlistBrowser
                items={itemsState.items}
                totalItems={itemsState.totalItems}
                hasMore={itemsState.hasMore}
                loading={itemsState.loadingItems}
                loadingMore={itemsState.loadingMore}
                sortBy={itemsState.sortBy}
                sortDir={itemsState.sortDir}
                quickSearch={itemsState.quickSearch}
                listResetKey={itemsState.listResetKey}
                onQuickSearchChange={itemsState.setQuickSearch}
                onChangeSort={itemsState.changeSort}
                onLoadMore={itemsState.loadMoreItems}
                onToggleSeen={itemsState.toggleSeen}
              />
            </section>
          </div>
        </div>
      </main>

      <nav
        aria-label="Mobile sections"
        className="fixed bottom-0 inset-x-0 z-30 flex border-t-2 border-[#B5179E]/70 bg-[#0D031F]/95 backdrop-blur-md lg:hidden"
      >
        <button
          type="button"
          onClick={() => setMobileTab('roulette')}
          aria-current={mobileTab === 'roulette' ? 'page' : undefined}
          className={`flex-1 flex flex-col items-center justify-center gap-0.5 py-2.5 text-[11px] font-bold transition ${
            mobileTab === 'roulette' ? 'text-[#39FF14]' : 'text-[#FF8DC7]/70'
          }`}
        >
          <Clapperboard className="h-4 w-4" aria-hidden="true" />
          <span>Roulette</span>
        </button>
        <button
          type="button"
          onClick={() => setMobileTab('watchlist')}
          aria-current={mobileTab === 'watchlist' ? 'page' : undefined}
          className={`flex-1 flex flex-col items-center justify-center gap-0.5 py-2.5 text-[11px] font-bold transition ${
            mobileTab === 'watchlist' ? 'text-[#00E5FF]' : 'text-[#FF8DC7]/70'
          }`}
        >
          <ListVideo className="h-4 w-4" aria-hidden="true" />
          <span>Watchlist ({itemsState.totalItems})</span>
        </button>
      </nav>

      <Suspense fallback={null}>
        {accountModalOpen && (
          <AccountModal
            key={auth.userDetails.queryFlavor}
            username={auth.userDetails.name}
            queryFlavor={auth.userDetails.queryFlavor}
            onFlavorUpdated={auth.updateQueryFlavorLocal}
            onClose={() => setAccountModalOpen(false)}
          />
        )}

        {watchlistsState.pendingUpdate && (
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
    </div>
  );
}

export default App;
