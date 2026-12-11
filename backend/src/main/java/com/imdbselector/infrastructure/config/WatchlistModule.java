package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.watchlist.AddWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.BatchAddWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchRemoveWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ChangeWatchlistVisibilityUseCase;
import com.imdbselector.application.usecase.watchlist.CloneWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.CreateEmptyWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ExecuteWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.ExportWatchlistCsvUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ListAccessibleWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.ListPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistImportUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.watchlist.PurgeDeletedWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.RemoveWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.RenameWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.RestoreWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SearchPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.SeedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase;
import com.imdbselector.application.usecase.watchlist.SubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SyncMediaWatchlistMembershipUseCase;
import com.imdbselector.application.usecase.watchlist.UnsubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.domain.model.CinemaRoulette;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.SelectionController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistBrowseController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistCrudController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistLibraryController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistOperationsController;
import com.imdbselector.infrastructure.adapter.in.http.WatchlistSharingController;
import io.javalin.Javalin;

import java.time.Duration;

record WatchlistModule(
        ImportWatchlistUseCase importWatchlist,
        PreviewWatchlistImportUseCase previewWatchlistImport,
        PreviewWatchlistUpdateUseCase previewWatchlistUpdate,
        UpdateWatchlistUseCase updateWatchlist,
        DeleteWatchlistUseCase deleteWatchlist,
        CreateEmptyWatchlistUseCase createEmptyWatchlist,
        AddWatchlistItemUseCase addWatchlistItem,
        RemoveWatchlistItemUseCase removeWatchlistItem,
        SyncMediaWatchlistMembershipUseCase syncMediaWatchlists,
        ChangeWatchlistVisibilityUseCase changeVisibility,
        SubscribeWatchlistUseCase subscribeWatchlist,
        UnsubscribeWatchlistUseCase unsubscribeWatchlist,
        ListAccessibleWatchlistsUseCase listAccessible,
        ListPublicWatchlistsUseCase listPublic,
        GetWatchlistItemsUseCase getWatchlistItems,
        ExportWatchlistCsvUseCase exportWatchlistCsv,
        GetWatchlistLibraryUseCase getLibrary,
        SearchPublicWatchlistsUseCase searchPublic,
        RenameWatchlistUseCase renameWatchlist,
        RestoreWatchlistUseCase restoreWatchlist,
        CloneWatchlistUseCase cloneWatchlist,
        PinWatchlistUseCase pinWatchlist,
        SetWatchlistTagsUseCase setTags,
        PurgeDeletedWatchlistsUseCase purgeDeletedWatchlists,
        PreviewWatchlistOperationUseCase previewWatchlistOperation,
        ExecuteWatchlistOperationUseCase executeWatchlistOperation,
        BatchAddWatchlistItemsUseCase batchAddWatchlistItems,
        BatchRemoveWatchlistItemsUseCase batchRemoveWatchlistItems,
        SelectRandomMediaUseCase selectRandomMedia,
        SeedOfficialWatchlistsUseCase seedOfficialWatchlists
) {
    static WatchlistModule create(InfrastructureModule infra) {
        CatalogSettings catalog = infra.catalogSettings();
        CinemaRoulette roulette = new CinemaRoulette();
        GetWatchlistItemsUseCase getWatchlistItems = new GetWatchlistItemsUseCase(
                infra.watchlistRepo(),
                infra.subscriptionRepo(),
                infra.mediaRepo(),
                infra.userRepo(),
                infra.reviewRepo(),
                infra.virtualReadAdapter(),
                infra.mediaFilterLookupAdapter(),
                infra.watchlistQueryAdapter(),
                infra.catalogSearchReadAdapter(),
                catalog.defaultWatchRegion(),
                catalog.scoreSource());

        return new WatchlistModule(
                new ImportWatchlistUseCase(
                        infra.watchlistRepo(), infra.mediaRepo(), infra.csvParser(),
                        infra.catalogLookup(), infra.enrichmentRepo(), infra.userRepo(), infra.reviewRepo(),
                        infra.txManager(), infra.clock()),
                new PreviewWatchlistImportUseCase(
                        infra.userRepo(), infra.mediaRepo(), infra.reviewRepo(), infra.csvParser(), infra.clock()),
                new PreviewWatchlistUpdateUseCase(
                        infra.watchlistRepo(), infra.mediaRepo(), infra.csvParser(), infra.catalogLookup()),
                new UpdateWatchlistUseCase(
                        infra.watchlistRepo(), infra.mediaRepo(), infra.userRepo(), infra.reviewRepo(),
                        infra.csvParser(), infra.catalogLookup(), infra.enrichmentRepo(),
                        infra.txManager(), infra.clock()),
                new DeleteWatchlistUseCase(infra.watchlistRepo(), infra.subscriptionRepo(), infra.txManager(), infra.clock()),
                new CreateEmptyWatchlistUseCase(infra.watchlistRepo(), infra.txManager(), infra.clock()),
                new AddWatchlistItemUseCase(infra.watchlistRepo(), infra.mediaRepo(), infra.txManager(), infra.clock()),
                new RemoveWatchlistItemUseCase(infra.watchlistRepo(), infra.txManager(), infra.clock()),
                new SyncMediaWatchlistMembershipUseCase(infra.watchlistRepo(), infra.mediaRepo(), infra.txManager(), infra.clock()),
                new ChangeWatchlistVisibilityUseCase(infra.watchlistRepo(), infra.txManager(), infra.clock()),
                new SubscribeWatchlistUseCase(infra.watchlistRepo(), infra.subscriptionRepo()),
                new UnsubscribeWatchlistUseCase(infra.subscriptionRepo()),
                new ListAccessibleWatchlistsUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.userRepo(), infra.pinRepo(), infra.tagRepo()),
                new ListPublicWatchlistsUseCase(infra.watchlistRepo(), infra.userRepo(), infra.tagRepo()),
                getWatchlistItems,
                new ExportWatchlistCsvUseCase(getWatchlistItems, infra.csvWriter()),
                new GetWatchlistLibraryUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.pinRepo(),
                        infra.tagRepo(), infra.virtualReadAdapter(), infra.userRepo()),
                new SearchPublicWatchlistsUseCase(infra.publicSearchAdapter()),
                new RenameWatchlistUseCase(
                        infra.watchlistRepo(), infra.pinRepo(), infra.tagRepo(), infra.userRepo(),
                        infra.txManager(), infra.clock()),
                new RestoreWatchlistUseCase(
                        infra.watchlistRepo(), infra.pinRepo(), infra.tagRepo(), infra.userRepo(),
                        infra.txManager(), infra.clock()),
                new CloneWatchlistUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.virtualReadAdapter(),
                        infra.userRepo(), infra.txManager(), infra.clock()),
                new PinWatchlistUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.pinRepo(),
                        infra.txManager(), infra.clock()),
                new SetWatchlistTagsUseCase(infra.watchlistRepo(), infra.tagRepo(), infra.txManager()),
                new PurgeDeletedWatchlistsUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.pinRepo(), infra.tagRepo(),
                        infra.txManager(), infra.clock(),
                        Duration.ofDays(EnvParsers.resolvePositiveLong("WATCHLIST_RETENTION_DAYS", 30L))),
                new PreviewWatchlistOperationUseCase(
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.virtualReadAdapter(),
                        infra.watchlistQueryAdapter(),
                        infra.mediaRepo(),
                        infra.userRepo(),
                        infra.reviewRepo(),
                        infra.mediaFilterLookupAdapter(),
                        catalog.defaultWatchRegion(),
                        catalog.scoreSource()),
                new ExecuteWatchlistOperationUseCase(
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.virtualReadAdapter(),
                        infra.watchlistQueryAdapter(),
                        infra.mediaRepo(),
                        infra.userRepo(),
                        infra.reviewRepo(),
                        infra.mediaFilterLookupAdapter(),
                        infra.txManager(),
                        infra.clock(),
                        catalog.defaultWatchRegion(),
                        catalog.scoreSource()),
                new BatchAddWatchlistItemsUseCase(infra.watchlistRepo(), infra.mediaRepo(), infra.txManager(), infra.clock()),
                new BatchRemoveWatchlistItemsUseCase(infra.watchlistRepo(), infra.txManager(), infra.clock()),
                new SelectRandomMediaUseCase(
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.mediaRepo(),
                        infra.userRepo(),
                        infra.reviewRepo(),
                        infra.virtualReadAdapter(),
                        infra.mediaFilterLookupAdapter(),
                        catalog.defaultWatchRegion(),
                        infra.txManager(),
                        roulette,
                        infra.clock(),
                        catalog.scoreSource()),
                new SeedOfficialWatchlistsUseCase(
                        infra.userRepo(),
                        infra.watchlistRepo(),
                        infra.mediaRepo(),
                        infra.csvParser(),
                        infra.officialCatalogSource(),
                        infra.catalogLookup(),
                        infra.externalCatalogConfigured(),
                        infra.txManager(),
                        infra.clock())
        );
    }

    void registerRoutes(
            Javalin app,
            AuthRequestContext authContext,
            SecuritySettings settings,
            CatalogAndSeoModule catalogModule
    ) {
        new WatchlistCrudController(
                importWatchlist,
                previewWatchlistImport,
                previewWatchlistUpdate,
                updateWatchlist,
                deleteWatchlist,
                createEmptyWatchlist,
                addWatchlistItem,
                removeWatchlistItem,
                authContext,
                settings.maxUploadBytes()
        ).registerRoutes(app);
        new WatchlistSharingController(
                changeVisibility,
                subscribeWatchlist,
                unsubscribeWatchlist,
                authContext
        ).registerRoutes(app);
        new WatchlistBrowseController(
                listAccessible,
                listPublic,
                getWatchlistItems,
                exportWatchlistCsv,
                catalogModule.getFilterMetadata(),
                catalogModule.listWatchProviders(),
                authContext,
                catalogModule.scoreSource()
        ).registerRoutes(app);
        new WatchlistLibraryController(
                getLibrary,
                searchPublic,
                renameWatchlist,
                restoreWatchlist,
                cloneWatchlist,
                pinWatchlist,
                setTags,
                authContext
        ).registerRoutes(app);
        new WatchlistOperationsController(
                previewWatchlistOperation,
                executeWatchlistOperation,
                batchAddWatchlistItems,
                batchRemoveWatchlistItems,
                authContext,
                catalogModule.scoreSource()
        ).registerRoutes(app);
        new SelectionController(
                selectRandomMedia,
                authContext,
                catalogModule.scoreSource()
        ).registerRoutes(app);
    }
}
