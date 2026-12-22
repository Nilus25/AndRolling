package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.room.SetWatchlistRoomsEnabledUseCase;
import com.imdbselector.application.usecase.selection.SelectRandomMediaUseCase;
import com.imdbselector.application.usecase.watchlist.AccessibleWatchlistReferenceResolver;
import com.imdbselector.application.usecase.watchlist.AddWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.BatchAddWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchRemoveWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ChangeWatchlistVisibilityUseCase;
import com.imdbselector.application.usecase.watchlist.CloneWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.CreateEmptyWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.CreateLiveWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ExecuteWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.ExportWatchlistCsvUseCase;
import com.imdbselector.application.usecase.watchlist.GetPublicTagTreeUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ListAccessibleWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.ListPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.LiveWatchlistResolver;
import com.imdbselector.application.usecase.watchlist.PatchWatchlistItemsUseCase;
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
import com.imdbselector.application.usecase.watchlist.ToggleWatchlistLikeUseCase;
import com.imdbselector.application.usecase.watchlist.UnsubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateLiveWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistMetadataUseCase;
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
        GetPublicTagTreeUseCase getPublicTagTree,
        ToggleWatchlistLikeUseCase toggleWatchlistLike,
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
        PatchWatchlistItemsUseCase patchWatchlistItems,
        UpdateWatchlistMetadataUseCase updateWatchlistMetadata,
        SelectRandomMediaUseCase selectRandomMedia,
        SeedOfficialWatchlistsUseCase seedOfficialWatchlists,
        CreateLiveWatchlistUseCase createLiveWatchlist,
        UpdateLiveWatchlistUseCase updateLiveWatchlist,
        LiveWatchlistResolver liveWatchlistResolver,
        AccessibleWatchlistReferenceResolver listReferenceResolver
) {
    static WatchlistModule create(InfrastructureModule infra) {
        CatalogSettings catalog = infra.catalogSettings();
        CinemaRoulette roulette = new CinemaRoulette();
        LiveWatchlistResolver liveWatchlistResolver = new LiveWatchlistResolver(
                infra.watchlistRepo(),
                infra.friendshipRepo(),
                infra.directShareRepo(),
                infra.virtualReadAdapter(),
                infra.userRepo(),
                infra.watchlistQueryAdapter());
        AccessibleWatchlistReferenceResolver listReferenceResolver = new AccessibleWatchlistReferenceResolver(
                infra.watchlistRepo(),
                infra.watchlistRepo(),
                infra.subscriptionRepo(),
                infra.friendshipRepo(),
                infra.directShareRepo(),
                liveWatchlistResolver);
        GetWatchlistItemsUseCase getWatchlistItems = new GetWatchlistItemsUseCase(
                infra.watchlistRepo(),
                infra.subscriptionRepo(),
                infra.friendshipRepo(),
                infra.directShareRepo(),
                infra.mediaRepo(),
                infra.userRepo(),
                infra.reviewRepo(),
                infra.virtualReadAdapter(),
                infra.mediaFilterLookupAdapter(),
                infra.watchlistQueryAdapter(),
                infra.catalogSearchReadAdapter(),
                liveWatchlistResolver,
                listReferenceResolver,
                catalog.defaultWatchRegion(),
                catalog.scoreSource());

        RenameWatchlistUseCase renameWatchlist = new RenameWatchlistUseCase(
                infra.watchlistRepo(), infra.pinRepo(), infra.tagRepo(), infra.userRepo(),
                infra.txManager(), infra.clock());
        ChangeWatchlistVisibilityUseCase changeVisibility = new ChangeWatchlistVisibilityUseCase(
                infra.watchlistRepo(), infra.txManager(), infra.clock());
        SetWatchlistTagsUseCase setTags = new SetWatchlistTagsUseCase(
                infra.watchlistRepo(), infra.tagRepo(), infra.txManager());
        BatchAddWatchlistItemsUseCase batchAddItems = new BatchAddWatchlistItemsUseCase(
                infra.watchlistRepo(), infra.friendshipRepo(), infra.directShareRepo(),
                infra.mediaRepo(), infra.txManager(), infra.clock());
        BatchRemoveWatchlistItemsUseCase batchRemoveItems = new BatchRemoveWatchlistItemsUseCase(
                infra.watchlistRepo(), infra.friendshipRepo(), infra.directShareRepo(),
                infra.txManager(), infra.clock());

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
                new AddWatchlistItemUseCase(
                        infra.watchlistRepo(), infra.friendshipRepo(), infra.directShareRepo(),
                        infra.mediaRepo(), infra.txManager(), infra.clock()),
                new RemoveWatchlistItemUseCase(
                        infra.watchlistRepo(), infra.friendshipRepo(), infra.directShareRepo(),
                        infra.txManager(), infra.clock()),
                new SyncMediaWatchlistMembershipUseCase(
                        infra.watchlistRepo(), infra.friendshipRepo(), infra.directShareRepo(),
                        infra.mediaRepo(), infra.txManager(), infra.clock()),
                changeVisibility,
                new SubscribeWatchlistUseCase(infra.watchlistRepo(), infra.subscriptionRepo()),
                new UnsubscribeWatchlistUseCase(infra.subscriptionRepo()),
                new ListAccessibleWatchlistsUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.userRepo(),
                        infra.pinRepo(), infra.tagRepo(), infra.friendshipRepo(), infra.directShareRepo(),
                        infra.watchlistRepo(), liveWatchlistResolver, infra.likeRepo()),
                new ListPublicWatchlistsUseCase(
                        infra.watchlistRepo(), infra.userRepo(), infra.tagRepo(), infra.likeRepo()),
                getWatchlistItems,
                new ExportWatchlistCsvUseCase(getWatchlistItems, infra.csvWriter()),
                new GetWatchlistLibraryUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.pinRepo(),
                        infra.tagRepo(), infra.virtualReadAdapter(), infra.userRepo(),
                        infra.friendshipRepo(), infra.directShareRepo(), infra.roomRepo(),
                        infra.watchlistRepo(), liveWatchlistResolver, infra.likeRepo()),
                new SearchPublicWatchlistsUseCase(
                        infra.publicSearchAdapter(), infra.watchlistRepo(), liveWatchlistResolver),
                new GetPublicTagTreeUseCase(infra.publicSearchAdapter()),
                new ToggleWatchlistLikeUseCase(
                        infra.watchlistRepo(), infra.likeRepo(), infra.txManager(), infra.clock()),
                renameWatchlist,
                new RestoreWatchlistUseCase(
                        infra.watchlistRepo(), infra.pinRepo(), infra.tagRepo(), infra.userRepo(),
                        infra.txManager(), infra.clock()),
                new CloneWatchlistUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.friendshipRepo(),
                        infra.directShareRepo(), infra.virtualReadAdapter(),
                        infra.userRepo(), liveWatchlistResolver, infra.txManager(), infra.clock()),
                new PinWatchlistUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.pinRepo(),
                        infra.friendshipRepo(), infra.directShareRepo(),
                        infra.txManager(), infra.clock()),
                setTags,
                new PurgeDeletedWatchlistsUseCase(
                        infra.watchlistRepo(), infra.subscriptionRepo(), infra.pinRepo(), infra.tagRepo(),
                        infra.directShareRepo(), infra.roomRepo(), infra.likeRepo(), infra.txManager(), infra.clock(),
                        Duration.ofDays(EnvParsers.resolvePositiveLong("WATCHLIST_RETENTION_DAYS", 30L))),
                new PreviewWatchlistOperationUseCase(
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.virtualReadAdapter(),
                        infra.watchlistQueryAdapter(),
                        infra.mediaRepo(),
                        infra.userRepo(),
                        infra.reviewRepo(),
                        infra.mediaFilterLookupAdapter(),
                        liveWatchlistResolver,
                        listReferenceResolver,
                        catalog.defaultWatchRegion(),
                        catalog.scoreSource()),
                new ExecuteWatchlistOperationUseCase(
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.virtualReadAdapter(),
                        infra.watchlistQueryAdapter(),
                        infra.mediaRepo(),
                        infra.userRepo(),
                        infra.reviewRepo(),
                        infra.mediaFilterLookupAdapter(),
                        liveWatchlistResolver,
                        listReferenceResolver,
                        infra.txManager(),
                        infra.clock(),
                        catalog.defaultWatchRegion(),
                        catalog.scoreSource()),
                batchAddItems,
                batchRemoveItems,
                new PatchWatchlistItemsUseCase(batchAddItems, batchRemoveItems, infra.txManager()),
                new UpdateWatchlistMetadataUseCase(
                        infra.watchlistRepo(), infra.pinRepo(), infra.tagRepo(), infra.userRepo(),
                        renameWatchlist, changeVisibility, setTags,
                        new SetWatchlistRoomsEnabledUseCase(infra.watchlistRepo(), infra.userRepo(), infra.txManager(), infra.clock()),
                        infra.roomRepo(),
                        liveWatchlistResolver,
                        infra.txManager()),
                new SelectRandomMediaUseCase(
                        infra.watchlistRepo(),
                        infra.subscriptionRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.mediaRepo(),
                        infra.userRepo(),
                        infra.reviewRepo(),
                        infra.virtualReadAdapter(),
                        infra.mediaFilterLookupAdapter(),
                        liveWatchlistResolver,
                        listReferenceResolver,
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
                        infra.clock()),
                new CreateLiveWatchlistUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.userRepo(),
                        liveWatchlistResolver,
                        infra.txManager(),
                        infra.clock()),
                new UpdateLiveWatchlistUseCase(
                        infra.watchlistRepo(),
                        infra.friendshipRepo(),
                        infra.directShareRepo(),
                        infra.pinRepo(),
                        infra.tagRepo(),
                        infra.userRepo(),
                        liveWatchlistResolver,
                        infra.txManager(),
                        infra.clock()),
                liveWatchlistResolver,
                listReferenceResolver
        );
    }

    void registerRoutes(
            Javalin app,
            AuthRequestContext authContext,
            SecuritySettings settings,
            CatalogAndSeoModule catalogModule,
            SocialModule socialModule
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
                createLiveWatchlist,
                updateLiveWatchlist,
                authContext,
                settings.maxUploadBytes()
        ).registerRoutes(app);
        new WatchlistSharingController(
                subscribeWatchlist,
                unsubscribeWatchlist,
                socialModule.listDirectShares(),
                socialModule.shareWithFriend(),
                socialModule.revokeDirectShare(),
                authContext
        ).registerRoutes(app);
        new WatchlistBrowseController(
                listPublic,
                getWatchlistItems,
                exportWatchlistCsv,
                socialModule.getWatchlistCreatorReview(),
                authContext,
                catalogModule.scoreSource()
        ).registerRoutes(app);
        new WatchlistLibraryController(
                getLibrary,
                searchPublic,
                getPublicTagTree,
                toggleWatchlistLike,
                updateWatchlistMetadata,
                restoreWatchlist,
                cloneWatchlist,
                pinWatchlist,
                setTags,
                authContext
        ).registerRoutes(app);
        new WatchlistOperationsController(
                previewWatchlistOperation,
                executeWatchlistOperation,
                patchWatchlistItems,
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
