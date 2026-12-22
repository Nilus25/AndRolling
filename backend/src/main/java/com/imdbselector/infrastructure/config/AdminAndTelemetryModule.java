package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.admin.AddCuratedTagAdminUseCase;
import com.imdbselector.application.usecase.admin.CreateOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.DeleteCommunityTagAdminUseCase;
import com.imdbselector.application.usecase.admin.DeleteOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.DeleteUserAdminUseCase;
import com.imdbselector.application.usecase.admin.GetAdminOverviewUseCase;
import com.imdbselector.application.usecase.admin.ListCommunityTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.ListCuratedTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.ListOfficialWatchlistsAdminUseCase;
import com.imdbselector.application.usecase.admin.ListRoomModerationItemsAdminUseCase;
import com.imdbselector.application.usecase.admin.ListUsersAdminUseCase;
import com.imdbselector.application.usecase.admin.MergeCommunityTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.ModerateRoomCommentAdminUseCase;
import com.imdbselector.application.usecase.admin.ModerateRoomSuggestionAdminUseCase;
import com.imdbselector.application.usecase.admin.PreviewOfficialWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.admin.RenameOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.ReseedOfficialWatchlistsUseCase;
import com.imdbselector.application.usecase.admin.ResetUserPasswordAdminUseCase;
import com.imdbselector.application.usecase.admin.SetOfficialWatchlistTagsAdminUseCase;
import com.imdbselector.application.usecase.admin.SetTagBlockedAdminUseCase;
import com.imdbselector.application.usecase.admin.SetTagCuratedAdminUseCase;
import com.imdbselector.application.usecase.admin.TriggerCatalogSyncAdminUseCase;
import com.imdbselector.application.usecase.admin.UnlinkTitleTagAdminUseCase;
import com.imdbselector.application.usecase.admin.UpdateOfficialWatchlistUseCase;
import com.imdbselector.application.usecase.admin.UpdateUserRoleAdminUseCase;
import com.imdbselector.application.usecase.telemetry.GetTelemetrySummaryUseCase;
import com.imdbselector.application.usecase.telemetry.PruneTelemetryUseCase;
import com.imdbselector.application.usecase.telemetry.RecordTelemetryEventUseCase;
import com.imdbselector.application.usecase.telemetry.RecordWebVitalUseCase;
import com.imdbselector.infrastructure.adapter.in.http.AdminController;
import com.imdbselector.infrastructure.adapter.in.http.AuthRequestContext;
import com.imdbselector.infrastructure.adapter.in.http.TelemetryController;
import io.javalin.Javalin;

record AdminAndTelemetryModule(
        GetAdminOverviewUseCase getAdminOverview,
        ListUsersAdminUseCase listUsersAdmin,
        UpdateUserRoleAdminUseCase updateUserRoleAdmin,
        ResetUserPasswordAdminUseCase resetUserPasswordAdmin,
        DeleteUserAdminUseCase deleteUserAdmin,
        ListOfficialWatchlistsAdminUseCase listOfficialWatchlistsAdmin,
        CreateOfficialWatchlistUseCase createOfficialWatchlist,
        PreviewOfficialWatchlistUpdateUseCase previewOfficialWatchlistUpdate,
        UpdateOfficialWatchlistUseCase updateOfficialWatchlist,
        RenameOfficialWatchlistUseCase renameOfficialWatchlist,
        SetOfficialWatchlistTagsAdminUseCase setOfficialWatchlistTagsAdmin,
        ListCuratedTagsAdminUseCase listCuratedTagsAdmin,
        AddCuratedTagAdminUseCase addCuratedTagAdmin,
        SetTagCuratedAdminUseCase setTagCuratedAdmin,
        DeleteOfficialWatchlistUseCase deleteOfficialWatchlist,
        ReseedOfficialWatchlistsUseCase reseedOfficialWatchlists,
        TriggerCatalogSyncAdminUseCase triggerCatalogSync,
        RecordTelemetryEventUseCase recordTelemetryEvent,
        RecordWebVitalUseCase recordWebVital,
        GetTelemetrySummaryUseCase getTelemetrySummary,
        PruneTelemetryUseCase pruneTelemetry,
        ListRoomModerationItemsAdminUseCase listRoomModeration,
        ModerateRoomCommentAdminUseCase moderateRoomComment,
        ModerateRoomSuggestionAdminUseCase moderateRoomSuggestion,
        ListCommunityTagsAdminUseCase listCommunityTags,
        UnlinkTitleTagAdminUseCase unlinkTitleTag,
        SetTagBlockedAdminUseCase setTagBlocked,
        DeleteCommunityTagAdminUseCase deleteCommunityTag,
        MergeCommunityTagsAdminUseCase mergeCommunityTags
) {
    static AdminAndTelemetryModule create(
            InfrastructureModule infra,
            AuthAndUserModule authModule,
            WatchlistModule watchlistModule,
            CatalogAndSeoModule catalogModule,
            RoomModule roomModule
    ) {
        return new AdminAndTelemetryModule(
                new GetAdminOverviewUseCase(infra.userRepo(), infra.watchlistRepo(), infra.mediaRepo()),
                new ListUsersAdminUseCase(infra.userRepo()),
                new UpdateUserRoleAdminUseCase(infra.userRepo(), infra.txManager()),
                new ResetUserPasswordAdminUseCase(infra.userRepo(), infra.passwordHasher(), infra.txManager()),
                new DeleteUserAdminUseCase(infra.userRepo(), authModule.deleteUser(), infra.txManager()),
                new ListOfficialWatchlistsAdminUseCase(infra.userRepo(), infra.watchlistRepo(), infra.tagRepo()),
                new CreateOfficialWatchlistUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.mediaRepo(),
                        infra.csvParser(), infra.catalogLookup(), infra.txManager(), infra.clock()),
                new PreviewOfficialWatchlistUpdateUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.mediaRepo(),
                        infra.csvParser(), infra.catalogLookup()),
                new UpdateOfficialWatchlistUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.mediaRepo(),
                        infra.csvParser(), infra.catalogLookup(), infra.txManager(), infra.clock()),
                new RenameOfficialWatchlistUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.txManager(), infra.clock()),
                new SetOfficialWatchlistTagsAdminUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.tagRepo(), infra.txManager()),
                new ListCuratedTagsAdminUseCase(infra.userRepo(), infra.tagRepo()),
                new AddCuratedTagAdminUseCase(infra.userRepo(), infra.tagRepo(), infra.txManager()),
                new SetTagCuratedAdminUseCase(infra.userRepo(), infra.tagRepo(), infra.txManager()),
                new DeleteOfficialWatchlistUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.subscriptionRepo(), infra.roomRepo(), infra.likeRepo(), infra.txManager()),
                new ReseedOfficialWatchlistsUseCase(infra.userRepo(), watchlistModule.seedOfficialWatchlists()),
                new TriggerCatalogSyncAdminUseCase(infra.userRepo(), catalogModule.syncMediaCatalog()),
                new RecordTelemetryEventUseCase(infra.telemetryRepo(), infra.clock()),
                new RecordWebVitalUseCase(infra.telemetryRepo(), infra.clock()),
                new GetTelemetrySummaryUseCase(infra.userRepo(), infra.telemetryRepo(), infra.clock()),
                new PruneTelemetryUseCase(infra.telemetryRepo(), infra.clock()),
                new ListRoomModerationItemsAdminUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.roomRepo(), infra.mediaRepo()),
                new ModerateRoomCommentAdminUseCase(infra.userRepo(), infra.roomRepo(), infra.txManager()),
                new ModerateRoomSuggestionAdminUseCase(
                        infra.userRepo(), infra.watchlistRepo(), infra.roomRepo(), roomModule.resolveSuggestion(), infra.txManager()),
                new ListCommunityTagsAdminUseCase(infra.userRepo(), infra.communityTagRepo()),
                new UnlinkTitleTagAdminUseCase(infra.userRepo(), infra.communityTagRepo(), infra.txManager()),
                new SetTagBlockedAdminUseCase(infra.userRepo(), infra.communityTagRepo(), infra.txManager()),
                new DeleteCommunityTagAdminUseCase(infra.userRepo(), infra.communityTagRepo(), infra.txManager()),
                new MergeCommunityTagsAdminUseCase(infra.userRepo(), infra.communityTagRepo(), infra.txManager())
        );
    }

    void registerRoutes(Javalin app, AuthRequestContext authContext, SecuritySettings settings) {
        new TelemetryController(recordTelemetryEvent, recordWebVital).registerRoutes(app);
        new AdminController(
                getAdminOverview,
                listUsersAdmin,
                updateUserRoleAdmin,
                resetUserPasswordAdmin,
                deleteUserAdmin,
                listOfficialWatchlistsAdmin,
                createOfficialWatchlist,
                previewOfficialWatchlistUpdate,
                updateOfficialWatchlist,
                renameOfficialWatchlist,
                setOfficialWatchlistTagsAdmin,
                listCuratedTagsAdmin,
                addCuratedTagAdmin,
                setTagCuratedAdmin,
                deleteOfficialWatchlist,
                reseedOfficialWatchlists,
                triggerCatalogSync,
                getTelemetrySummary,
                listRoomModeration,
                moderateRoomComment,
                moderateRoomSuggestion,
                listCommunityTags,
                unlinkTitleTag,
                setTagBlocked,
                deleteCommunityTag,
                mergeCommunityTags,
                authContext,
                settings.maxUploadBytes()
        ).registerRoutes(app);
    }
}
