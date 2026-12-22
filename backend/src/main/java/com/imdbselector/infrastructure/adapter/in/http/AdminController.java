package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.port.out.CommunityTagRepository;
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
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase.SyncReport;
import com.imdbselector.application.usecase.room.ResolveWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.telemetry.GetTelemetrySummaryUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase.ImportResult;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase.TagLinkInput;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.telemetry.TelemetrySummary;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistDiff;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;
import com.imdbselector.infrastructure.adapter.in.http.dto.AdminDtos;
import com.imdbselector.infrastructure.adapter.in.http.dto.TelemetryDtos;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistRoomDtos;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class AdminController {
    private static final Logger log = LoggerFactory.getLogger(AdminController.class);

    private final GetAdminOverviewUseCase getOverview;
    private final ListUsersAdminUseCase listUsers;
    private final UpdateUserRoleAdminUseCase updateUserRole;
    private final ResetUserPasswordAdminUseCase resetUserPassword;
    private final DeleteUserAdminUseCase deleteUser;
    private final ListOfficialWatchlistsAdminUseCase listOfficialWatchlists;
    private final CreateOfficialWatchlistUseCase createOfficialWatchlist;
    private final PreviewOfficialWatchlistUpdateUseCase previewOfficialUpdate;
    private final UpdateOfficialWatchlistUseCase updateOfficialWatchlist;
    private final RenameOfficialWatchlistUseCase renameOfficialWatchlist;
    private final SetOfficialWatchlistTagsAdminUseCase setOfficialWatchlistTags;
    private final ListCuratedTagsAdminUseCase listCuratedTags;
    private final AddCuratedTagAdminUseCase addCuratedTag;
    private final SetTagCuratedAdminUseCase setTagCurated;
    private final DeleteOfficialWatchlistUseCase deleteOfficialWatchlist;
    private final ReseedOfficialWatchlistsUseCase reseedOfficialWatchlists;
    private final TriggerCatalogSyncAdminUseCase triggerCatalogSync;
    private final GetTelemetrySummaryUseCase getTelemetrySummary;
    private final ListRoomModerationItemsAdminUseCase listRoomModeration;
    private final ModerateRoomCommentAdminUseCase moderateRoomComment;
    private final ModerateRoomSuggestionAdminUseCase moderateRoomSuggestion;
    private final ListCommunityTagsAdminUseCase listCommunityTags;
    private final UnlinkTitleTagAdminUseCase unlinkTitleTag;
    private final SetTagBlockedAdminUseCase setTagBlocked;
    private final DeleteCommunityTagAdminUseCase deleteCommunityTag;
    private final MergeCommunityTagsAdminUseCase mergeCommunityTags;
    private final AuthRequestContext authContext;
    private final long maxUploadBytes;

    public AdminController(
            GetAdminOverviewUseCase getOverview,
            ListUsersAdminUseCase listUsers,
            UpdateUserRoleAdminUseCase updateUserRole,
            ResetUserPasswordAdminUseCase resetUserPassword,
            DeleteUserAdminUseCase deleteUser,
            ListOfficialWatchlistsAdminUseCase listOfficialWatchlists,
            CreateOfficialWatchlistUseCase createOfficialWatchlist,
            PreviewOfficialWatchlistUpdateUseCase previewOfficialUpdate,
            UpdateOfficialWatchlistUseCase updateOfficialWatchlist,
            RenameOfficialWatchlistUseCase renameOfficialWatchlist,
            SetOfficialWatchlistTagsAdminUseCase setOfficialWatchlistTags,
            ListCuratedTagsAdminUseCase listCuratedTags,
            AddCuratedTagAdminUseCase addCuratedTag,
            SetTagCuratedAdminUseCase setTagCurated,
            DeleteOfficialWatchlistUseCase deleteOfficialWatchlist,
            ReseedOfficialWatchlistsUseCase reseedOfficialWatchlists,
            TriggerCatalogSyncAdminUseCase triggerCatalogSync,
            GetTelemetrySummaryUseCase getTelemetrySummary,
            ListRoomModerationItemsAdminUseCase listRoomModeration,
            ModerateRoomCommentAdminUseCase moderateRoomComment,
            ModerateRoomSuggestionAdminUseCase moderateRoomSuggestion,
            AuthRequestContext authContext,
            long maxUploadBytes
    ) {
        this(
                getOverview,
                listUsers,
                updateUserRole,
                resetUserPassword,
                deleteUser,
                listOfficialWatchlists,
                createOfficialWatchlist,
                previewOfficialUpdate,
                updateOfficialWatchlist,
                renameOfficialWatchlist,
                setOfficialWatchlistTags,
                listCuratedTags,
                addCuratedTag,
                setTagCurated,
                deleteOfficialWatchlist,
                reseedOfficialWatchlists,
                triggerCatalogSync,
                getTelemetrySummary,
                listRoomModeration,
                moderateRoomComment,
                moderateRoomSuggestion,
                null,
                null,
                null,
                null,
                null,
                authContext,
                maxUploadBytes
        );
    }

    public AdminController(
            GetAdminOverviewUseCase getOverview,
            ListUsersAdminUseCase listUsers,
            UpdateUserRoleAdminUseCase updateUserRole,
            ResetUserPasswordAdminUseCase resetUserPassword,
            DeleteUserAdminUseCase deleteUser,
            ListOfficialWatchlistsAdminUseCase listOfficialWatchlists,
            CreateOfficialWatchlistUseCase createOfficialWatchlist,
            PreviewOfficialWatchlistUpdateUseCase previewOfficialUpdate,
            UpdateOfficialWatchlistUseCase updateOfficialWatchlist,
            RenameOfficialWatchlistUseCase renameOfficialWatchlist,
            SetOfficialWatchlistTagsAdminUseCase setOfficialWatchlistTags,
            ListCuratedTagsAdminUseCase listCuratedTags,
            AddCuratedTagAdminUseCase addCuratedTag,
            SetTagCuratedAdminUseCase setTagCurated,
            DeleteOfficialWatchlistUseCase deleteOfficialWatchlist,
            ReseedOfficialWatchlistsUseCase reseedOfficialWatchlists,
            TriggerCatalogSyncAdminUseCase triggerCatalogSync,
            GetTelemetrySummaryUseCase getTelemetrySummary,
            ListRoomModerationItemsAdminUseCase listRoomModeration,
            ModerateRoomCommentAdminUseCase moderateRoomComment,
            ModerateRoomSuggestionAdminUseCase moderateRoomSuggestion,
            ListCommunityTagsAdminUseCase listCommunityTags,
            UnlinkTitleTagAdminUseCase unlinkTitleTag,
            SetTagBlockedAdminUseCase setTagBlocked,
            DeleteCommunityTagAdminUseCase deleteCommunityTag,
            MergeCommunityTagsAdminUseCase mergeCommunityTags,
            AuthRequestContext authContext,
            long maxUploadBytes
    ) {
        this.getOverview = Objects.requireNonNull(getOverview);
        this.listUsers = Objects.requireNonNull(listUsers);
        this.updateUserRole = Objects.requireNonNull(updateUserRole);
        this.resetUserPassword = Objects.requireNonNull(resetUserPassword);
        this.deleteUser = Objects.requireNonNull(deleteUser);
        this.listOfficialWatchlists = Objects.requireNonNull(listOfficialWatchlists);
        this.createOfficialWatchlist = Objects.requireNonNull(createOfficialWatchlist);
        this.previewOfficialUpdate = Objects.requireNonNull(previewOfficialUpdate);
        this.updateOfficialWatchlist = Objects.requireNonNull(updateOfficialWatchlist);
        this.renameOfficialWatchlist = Objects.requireNonNull(renameOfficialWatchlist);
        this.setOfficialWatchlistTags = Objects.requireNonNull(setOfficialWatchlistTags);
        this.listCuratedTags = Objects.requireNonNull(listCuratedTags);
        this.addCuratedTag = Objects.requireNonNull(addCuratedTag);
        this.setTagCurated = Objects.requireNonNull(setTagCurated);
        this.deleteOfficialWatchlist = Objects.requireNonNull(deleteOfficialWatchlist);
        this.reseedOfficialWatchlists = Objects.requireNonNull(reseedOfficialWatchlists);
        this.triggerCatalogSync = Objects.requireNonNull(triggerCatalogSync);
        this.getTelemetrySummary = Objects.requireNonNull(getTelemetrySummary);
        this.listRoomModeration = Objects.requireNonNull(listRoomModeration);
        this.moderateRoomComment = Objects.requireNonNull(moderateRoomComment);
        this.moderateRoomSuggestion = Objects.requireNonNull(moderateRoomSuggestion);
        this.listCommunityTags = listCommunityTags;
        this.unlinkTitleTag = unlinkTitleTag;
        this.setTagBlocked = setTagBlocked;
        this.deleteCommunityTag = deleteCommunityTag;
        this.mergeCommunityTags = mergeCommunityTags;
        this.authContext = Objects.requireNonNull(authContext);
        if (maxUploadBytes <= 0) {
            throw new IllegalArgumentException("maxUploadBytes must be positive");
        }
        this.maxUploadBytes = maxUploadBytes;
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/admin/overview", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            ctx.json(AdminDtos.AdminOverviewResponse.from(getOverview.execute(actorId)));
        });

        app.get("/api/admin/users", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            List<AdminDtos.AdminUserResponse> users = listUsers.execute(actorId).stream()
                    .map(AdminDtos.AdminUserResponse::from)
                    .toList();
            ctx.json(users);
        });

        app.patch("/api/admin/users/{userId}/role", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            UserId targetId = UserId.fromString(ctx.pathParam("userId"));
            AdminDtos.UpdateUserRoleRequest req = ctx.bodyAsClass(AdminDtos.UpdateUserRoleRequest.class);
            if (req == null || req.role() == null || req.role().isBlank()) {
                throw new IllegalArgumentException("Role must not be blank");
            }
            UserRole newRole = UserRole.fromString(req.role());
            updateUserRole.execute(actorId, targetId, newRole);
            log.info("Admin action: actor={} action=UPDATE_USER_ROLE target={} role={}",
                    actorId.value(), targetId.value(), newRole.name());
            ctx.status(204);
        });

        app.post("/api/admin/users/{userId}/password", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            UserId targetId = UserId.fromString(ctx.pathParam("userId"));
            AdminDtos.ResetUserPasswordRequest req = ctx.bodyAsClass(AdminDtos.ResetUserPasswordRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            resetUserPassword.execute(actorId, targetId, req.newPassword());
            log.info("Admin action: actor={} action=RESET_USER_PASSWORD target={}",
                    actorId.value(), targetId.value());
            ctx.status(204);
        });

        app.delete("/api/admin/users/{userId}", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            UserId targetId = UserId.fromString(ctx.pathParam("userId"));
            deleteUser.execute(actorId, targetId);
            log.info("Admin action: actor={} action=DELETE_USER target={}",
                    actorId.value(), targetId.value());
            ctx.status(204);
        });

        app.get("/api/admin/official-watchlists", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            List<WatchlistDtos.WatchlistResponse> items = listOfficialWatchlists.execute(actorId).stream()
                    .map(WatchlistDtos.WatchlistResponse::from)
                    .toList();
            ctx.json(items);
        });

        app.post("/api/admin/official-watchlists", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            String name = ctx.formParam("name");
            UploadedFile file = requireBoundedCsv(ctx);
            try (InputStream is = file.content()) {
                ImportResult result = createOfficialWatchlist.executeWithReport(actorId, name, is);
                log.info("Admin action: actor={} action=CREATE_OFFICIAL_WATCHLIST target={}",
                        actorId.value(), result.watchlist().id().value());
                ctx.status(201).json(WatchlistDtos.WatchlistResponse.from(
                        WatchlistSummary.official(result.watchlist()),
                        result.report()));
            }
        });

        app.post("/api/admin/official-watchlists/{watchlistId}/import/preview", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            UploadedFile file = requireBoundedCsv(ctx);
            try (InputStream is = file.content()) {
                WatchlistDiff diff = previewOfficialUpdate.execute(actorId, watchlistId, is);
                ctx.json(WatchlistDtos.WatchlistUpdatePreviewResponse.from(diff));
            }
        });

        app.put("/api/admin/official-watchlists/{watchlistId}/import", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            UploadedFile file = requireBoundedCsv(ctx);
            Set<MediaId> excludeAddedIds = FilterCriteriaParser.parseMediaIdSet(ctx.formParam("excludeAddedIds"));
            Set<MediaId> keepRemovedIds = FilterCriteriaParser.parseMediaIdSet(ctx.formParam("keepRemovedIds"));
            try (InputStream is = file.content()) {
                ImportResult result = updateOfficialWatchlist.executeWithReport(
                        actorId, watchlistId, is, excludeAddedIds, keepRemovedIds);
                log.info("Admin action: actor={} action=UPDATE_OFFICIAL_WATCHLIST target={}",
                        actorId.value(), result.watchlist().id().value());
                ctx.json(WatchlistDtos.WatchlistResponse.from(
                        WatchlistSummary.official(result.watchlist()),
                        result.report()));
            }
        });

        app.patch("/api/admin/official-watchlists/{watchlistId}", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            AdminDtos.RenameWatchlistRequest req = ctx.bodyAsClass(AdminDtos.RenameWatchlistRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            Watchlist renamed = renameOfficialWatchlist.execute(actorId, watchlistId, req.name());
            log.info("Admin action: actor={} action=RENAME_OFFICIAL_WATCHLIST target={}",
                    actorId.value(), renamed.id().value());
            ctx.json(WatchlistDtos.WatchlistResponse.from(WatchlistSummary.official(renamed)));
        });

        app.put("/api/admin/official-watchlists/{watchlistId}/tags", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistDtos.SetWatchlistTagsRequest req = ctx.bodyAsClass(WatchlistDtos.SetWatchlistTagsRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            List<TagLinkInput> links = req.tagLinks() == null
                    ? List.of()
                    : req.tagLinks().stream()
                            .filter(Objects::nonNull)
                            .map(link -> new TagLinkInput(link.parentSlug(), link.childSlug()))
                            .toList();
            WatchlistSummary updated = setOfficialWatchlistTags.execute(actorId, watchlistId, req.tagSlugs(), links);
            log.info("Admin action: actor={} action=SET_OFFICIAL_WATCHLIST_TAGS target={} tagCount={}",
                    actorId.value(), watchlistId.value(), updated.tags().size());
            ctx.json(WatchlistDtos.WatchlistResponse.from(updated));
        });

        app.get("/api/admin/tags/curated", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            List<WatchlistDtos.WatchlistTagResponse> tags = listCuratedTags.execute(actorId).stream()
                    .map(WatchlistDtos.WatchlistTagResponse::from)
                    .toList();
            ctx.json(tags);
        });

        app.post("/api/admin/tags", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            AdminDtos.CreateAdminTagRequest req = ctx.bodyAsClass(AdminDtos.CreateAdminTagRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            boolean curated = Boolean.TRUE.equals(req.curated());
            Tag created = addCuratedTag.execute(actorId, req.label(), curated);
            log.info("Admin action: actor={} action=CREATE_TAG slug={} curated={}",
                    actorId.value(), created.slug().value(), created.curated());
            ctx.status(201).json(WatchlistDtos.WatchlistTagResponse.from(created));
        });

        app.patch("/api/admin/tags/{slug}/curated", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            String slug = ctx.pathParam("slug");
            AdminDtos.SetTagCuratedRequest req = ctx.bodyAsClass(AdminDtos.SetTagCuratedRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            Tag updated = setTagCurated.execute(actorId, slug, req.curated());
            log.info("Admin action: actor={} action=SET_TAG_CURATED slug={} curated={}",
                    actorId.value(), updated.slug().value(), updated.curated());
            ctx.json(WatchlistDtos.WatchlistTagResponse.from(updated));
        });

        app.delete("/api/admin/official-watchlists/{watchlistId}", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            deleteOfficialWatchlist.execute(actorId, watchlistId);
            log.info("Admin action: actor={} action=DELETE_OFFICIAL_WATCHLIST target={}",
                    actorId.value(), watchlistId.value());
            ctx.status(204);
        });

        app.post("/api/admin/official-watchlists/reseed", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            reseedOfficialWatchlists.execute(actorId);
            log.info("Admin action: actor={} action=RESEED_OFFICIAL_WATCHLISTS", actorId.value());
            List<WatchlistDtos.WatchlistResponse> items = listOfficialWatchlists.execute(actorId).stream()
                    .map(WatchlistDtos.WatchlistResponse::from)
                    .toList();
            ctx.json(items);
        });

        app.post("/api/admin/catalog/sync", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            SyncReport report = triggerCatalogSync.execute(actorId);
            log.info("Admin action: actor={} action=SYNC_MEDIA_CATALOG backfilled={} discovered={} omdbEnriched={}",
                    actorId.value(), report.backfilledCount(), report.discoveredCount(), report.omdbEnrichedCount());
            ctx.json(AdminDtos.CatalogSyncReportResponse.from(report));
        });

        app.get("/api/admin/telemetry/summary", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            String range = ctx.queryParam("range");
            String route = ctx.queryParam("route");
            String device = ctx.queryParam("device");
            TelemetrySummary summary = getTelemetrySummary.execute(actorId, range, route, device);
            ctx.header("Cache-Control", "no-store");
            ctx.json(TelemetryDtos.TelemetrySummaryResponse.from(summary));
        });

        app.get("/api/admin/rooms/moderation", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            String rawWatchlistId = ctx.queryParam("watchlistId");
            WatchlistId optionalWatchlistId = (rawWatchlistId == null || rawWatchlistId.isBlank())
                    ? null
                    : WatchlistId.fromString(rawWatchlistId);
            String rawStatus = ctx.queryParam("status");
            SuggestionStatus optionalStatus = (rawStatus == null || rawStatus.isBlank() || "ALL".equalsIgnoreCase(rawStatus.trim()))
                    ? null
                    : SuggestionStatus.fromString(rawStatus);
            Integer limit = FilterCriteriaParser.parseOptionalInt("limit", ctx.queryParam("limit"));
            Integer offset = FilterCriteriaParser.parseOptionalInt("offset", ctx.queryParam("offset"));
            ListRoomModerationItemsAdminUseCase.ModerationQueueResult result = listRoomModeration.execute(
                    actorId,
                    optionalWatchlistId,
                    optionalStatus,
                    limit == null ? ListRoomModerationItemsAdminUseCase.DEFAULT_LIMIT : limit,
                    offset == null ? 0 : offset
            );
            ctx.header("Cache-Control", "no-store");
            ctx.json(AdminDtos.AdminRoomModerationResponse.from(result));
        });

        app.delete("/api/admin/rooms/comments/{commentId}", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistCommentId commentId = WatchlistCommentId.fromString(ctx.pathParam("commentId"));
            moderateRoomComment.delete(actorId, commentId);
            log.info("Admin action: actor={} action=DELETE_ROOM_COMMENT target={}",
                    actorId.value(), commentId.value());
            ctx.status(204);
        });

        app.delete("/api/admin/rooms/suggestions/{suggestionId}", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistSuggestionId suggestionId = WatchlistSuggestionId.fromString(ctx.pathParam("suggestionId"));
            moderateRoomSuggestion.delete(actorId, suggestionId);
            log.info("Admin action: actor={} action=DELETE_ROOM_SUGGESTION target={}",
                    actorId.value(), suggestionId.value());
            ctx.status(204);
        });

        app.patch("/api/admin/rooms/suggestions/{suggestionId}", ctx -> {
            UserId actorId = authContext.requireAuthenticatedUser(ctx);
            WatchlistSuggestionId suggestionId = WatchlistSuggestionId.fromString(ctx.pathParam("suggestionId"));
            AdminDtos.ModerateSuggestionRequest req = ctx.bodyAsClass(AdminDtos.ModerateSuggestionRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            ResolveWatchlistSuggestionUseCase.Action action =
                    ResolveWatchlistSuggestionUseCase.Action.fromString(req.action());
            ResolveWatchlistSuggestionUseCase.ResolutionResult result =
                    moderateRoomSuggestion.resolveOfficial(actorId, suggestionId, action);
            log.info("Admin action: actor={} action=MODERATE_OFFICIAL_SUGGESTION target={} resolution={}",
                    actorId.value(), suggestionId.value(), action.name());
            ctx.json(WatchlistRoomDtos.ResolveSuggestionResponse.from(result));
        });

        if (listCommunityTags != null) {
            app.get("/api/admin/community-tags", ctx -> {
                UserId actorId = authContext.requireAuthenticatedUser(ctx);
                String source = ctx.queryParam("source");
                String status = ctx.queryParam("status");
                String query = ctx.queryParam("q");
                Integer limit = FilterCriteriaParser.parseOptionalInt("limit", ctx.queryParam("limit"));
                Integer offset = FilterCriteriaParser.parseOptionalInt("offset", ctx.queryParam("offset"));
                CommunityTagRepository.AdminModerationPage page = listCommunityTags.execute(
                        actorId, source, status, query, limit, offset);
                ctx.header("Cache-Control", "no-store");
                ctx.json(AdminDtos.AdminCommunityTagsResponse.from(page));
            });
        }

        if (unlinkTitleTag != null) {
            app.delete("/api/admin/community-tags/titles/{mediaId}/{slug}", ctx -> {
                UserId actorId = authContext.requireAuthenticatedUser(ctx);
                MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
                String slug = ctx.pathParam("slug");
                unlinkTitleTag.execute(actorId, mediaId, slug);
                log.info("Admin action: actor={} action=UNLINK_TITLE_TAG mediaId={} slug={}",
                        actorId.value(), mediaId.value(), slug);
                ctx.status(204);
            });
        }

        if (setTagBlocked != null) {
            app.patch("/api/admin/community-tags/{slug}/block", ctx -> {
                UserId actorId = authContext.requireAuthenticatedUser(ctx);
                String slug = ctx.pathParam("slug");
                AdminDtos.SetTagBlockedRequest req = ctx.bodyAsClass(AdminDtos.SetTagBlockedRequest.class);
                if (req == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                Tag updated = setTagBlocked.execute(actorId, slug, req.blocked());
                log.info("Admin action: actor={} action=SET_TAG_BLOCKED slug={} blocked={}",
                        actorId.value(), updated.slug().value(), updated.blocked());
                ctx.json(WatchlistDtos.WatchlistTagResponse.from(updated));
            });
        }

        if (deleteCommunityTag != null) {
            app.delete("/api/admin/community-tags/{slug}", ctx -> {
                UserId actorId = authContext.requireAuthenticatedUser(ctx);
                String slug = ctx.pathParam("slug");
                deleteCommunityTag.execute(actorId, slug);
                log.info("Admin action: actor={} action=DELETE_TAG slug={}",
                        actorId.value(), slug);
                ctx.status(204);
            });
        }

        if (mergeCommunityTags != null) {
            app.post("/api/admin/community-tags/merge", ctx -> {
                UserId actorId = authContext.requireAuthenticatedUser(ctx);
                AdminDtos.MergeTagsRequest req = ctx.bodyAsClass(AdminDtos.MergeTagsRequest.class);
                if (req == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                CommunityTagRepository.MergeTagsResult result = mergeCommunityTags.execute(
                        actorId, req.sourceSlug(), req.targetSlug());
                log.info("Admin action: actor={} action=MERGE_TAG source={} target={} movedTitles={} movedVotes={}",
                        actorId.value(),
                        result.sourceSlug().value(),
                        result.targetSlug().value(),
                        result.movedTitleLinks(),
                        result.movedVotes());
                ctx.json(AdminDtos.AdminMergeTagsResponse.from(result));
            });
        }
    }

    private UploadedFile requireBoundedCsv(Context ctx) {
        UploadedFile file = ctx.uploadedFile("file");
        if (file == null) {
            throw new IllegalArgumentException("Missing CSV file part 'file'");
        }
        if (file.size() > maxUploadBytes) {
            throw new IllegalArgumentException("CSV file exceeds maximum allowed size");
        }
        return file;
    }
}
