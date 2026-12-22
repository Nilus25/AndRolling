package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.watchlist.AddWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.CreateEmptyWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.CreateLiveWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase.ImportResult;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistImportUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.watchlist.RemoveWatchlistItemUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateLiveWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistImportPreview;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistDiff;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;

import java.io.InputStream;
import java.util.Objects;
import java.util.Set;

public final class WatchlistCrudController {
    private final ImportWatchlistUseCase importWatchlist;
    private final PreviewWatchlistImportUseCase previewWatchlistImport;
    private final PreviewWatchlistUpdateUseCase previewWatchlistUpdate;
    private final UpdateWatchlistUseCase updateWatchlist;
    private final DeleteWatchlistUseCase deleteWatchlist;
    private final CreateEmptyWatchlistUseCase createEmptyWatchlist;
    private final AddWatchlistItemUseCase addWatchlistItem;
    private final RemoveWatchlistItemUseCase removeWatchlistItem;
    private final CreateLiveWatchlistUseCase createLiveWatchlist;
    private final UpdateLiveWatchlistUseCase updateLiveWatchlist;
    private final AuthRequestContext authContext;
    private final long maxUploadBytes;

    public WatchlistCrudController(
            ImportWatchlistUseCase importWatchlist,
            PreviewWatchlistUpdateUseCase previewWatchlistUpdate,
            UpdateWatchlistUseCase updateWatchlist,
            DeleteWatchlistUseCase deleteWatchlist,
            AuthRequestContext authContext,
            long maxUploadBytes
    ) {
        this(importWatchlist, previewWatchlistUpdate, updateWatchlist, deleteWatchlist, null, null, null, authContext, maxUploadBytes);
    }

    public WatchlistCrudController(
            ImportWatchlistUseCase importWatchlist,
            PreviewWatchlistUpdateUseCase previewWatchlistUpdate,
            UpdateWatchlistUseCase updateWatchlist,
            DeleteWatchlistUseCase deleteWatchlist,
            CreateEmptyWatchlistUseCase createEmptyWatchlist,
            AddWatchlistItemUseCase addWatchlistItem,
            RemoveWatchlistItemUseCase removeWatchlistItem,
            AuthRequestContext authContext,
            long maxUploadBytes
    ) {
        this(
                importWatchlist,
                null,
                previewWatchlistUpdate,
                updateWatchlist,
                deleteWatchlist,
                createEmptyWatchlist,
                addWatchlistItem,
                removeWatchlistItem,
                authContext,
                maxUploadBytes
        );
    }

    public WatchlistCrudController(
            ImportWatchlistUseCase importWatchlist,
            PreviewWatchlistImportUseCase previewWatchlistImport,
            PreviewWatchlistUpdateUseCase previewWatchlistUpdate,
            UpdateWatchlistUseCase updateWatchlist,
            DeleteWatchlistUseCase deleteWatchlist,
            CreateEmptyWatchlistUseCase createEmptyWatchlist,
            AddWatchlistItemUseCase addWatchlistItem,
            RemoveWatchlistItemUseCase removeWatchlistItem,
            AuthRequestContext authContext,
            long maxUploadBytes
    ) {
        this(
                importWatchlist,
                previewWatchlistImport,
                previewWatchlistUpdate,
                updateWatchlist,
                deleteWatchlist,
                createEmptyWatchlist,
                addWatchlistItem,
                removeWatchlistItem,
                null,
                null,
                authContext,
                maxUploadBytes
        );
    }

    public WatchlistCrudController(
            ImportWatchlistUseCase importWatchlist,
            PreviewWatchlistImportUseCase previewWatchlistImport,
            PreviewWatchlistUpdateUseCase previewWatchlistUpdate,
            UpdateWatchlistUseCase updateWatchlist,
            DeleteWatchlistUseCase deleteWatchlist,
            CreateEmptyWatchlistUseCase createEmptyWatchlist,
            AddWatchlistItemUseCase addWatchlistItem,
            RemoveWatchlistItemUseCase removeWatchlistItem,
            CreateLiveWatchlistUseCase createLiveWatchlist,
            UpdateLiveWatchlistUseCase updateLiveWatchlist,
            AuthRequestContext authContext,
            long maxUploadBytes
    ) {
        this.importWatchlist = Objects.requireNonNull(importWatchlist);
        this.previewWatchlistImport = previewWatchlistImport;
        this.previewWatchlistUpdate = Objects.requireNonNull(previewWatchlistUpdate);
        this.updateWatchlist = Objects.requireNonNull(updateWatchlist);
        this.deleteWatchlist = Objects.requireNonNull(deleteWatchlist);
        this.createEmptyWatchlist = createEmptyWatchlist;
        this.addWatchlistItem = addWatchlistItem;
        this.removeWatchlistItem = removeWatchlistItem;
        this.createLiveWatchlist = createLiveWatchlist;
        this.updateLiveWatchlist = updateLiveWatchlist;
        this.authContext = Objects.requireNonNull(authContext);
        if (maxUploadBytes <= 0) {
            throw new IllegalArgumentException("maxUploadBytes must be positive");
        }
        this.maxUploadBytes = maxUploadBytes;
    }

    public void registerRoutes(Javalin app) {
        if (previewWatchlistImport != null) {
            app.post("/api/watchlists/import/preview", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                boolean applyPersonalData = parseBooleanOrDefault(ctx.formParam("applyPersonalData"), true);
                boolean overwriteConflicts = parseBooleanOrDefault(ctx.formParam("overwriteConflicts"), false);
                UploadedFile file = requireBoundedCsv(ctx);
                try (InputStream is = file.content()) {
                    WatchlistImportPreview preview = previewWatchlistImport.execute(
                            userId, is, applyPersonalData, overwriteConflicts);
                    ctx.json(WatchlistDtos.WatchlistImportPreviewResponse.from(preview));
                }
            });
        }

        if (createEmptyWatchlist != null) {
            app.post("/api/watchlists", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                WatchlistDtos.CreateWatchlistRequest request =
                        ctx.bodyAsClass(WatchlistDtos.CreateWatchlistRequest.class);
                if (request == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                WatchlistSummary created = createEmptyWatchlist.execute(userId, request.name());
                ctx.status(201).json(WatchlistDtos.WatchlistResponse.from(created));
            });
        }

        if (createLiveWatchlist != null) {
            app.post("/api/watchlists/live", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                WatchlistDtos.CreateLiveWatchlistRequest request =
                        ctx.bodyAsClass(WatchlistDtos.CreateLiveWatchlistRequest.class);
                if (request == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                LiveWatchlistOperator operator = LiveWatchlistOperator.fromString(request.operator());
                WatchlistVisibility visibility = request.visibility() == null || request.visibility().isBlank()
                        ? WatchlistVisibility.PRIVATE
                        : WatchlistVisibility.fromString(request.visibility());
                WatchlistSummary created = createLiveWatchlist.execute(
                        userId,
                        request.name(),
                        operator,
                        request.sources(),
                        visibility
                );
                ctx.status(201).json(WatchlistDtos.WatchlistResponse.from(created));
            });
        }

        if (updateLiveWatchlist != null) {
            app.patch("/api/watchlists/{watchlistId}/live", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                WatchlistDtos.UpdateLiveWatchlistRequest request =
                        ctx.bodyAsClass(WatchlistDtos.UpdateLiveWatchlistRequest.class);
                if (request == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                LiveWatchlistOperator operator = LiveWatchlistOperator.fromString(request.operator());
                WatchlistSummary updated = updateLiveWatchlist.execute(
                        userId,
                        watchlistId,
                        operator,
                        request.sources()
                );
                ctx.json(WatchlistDtos.WatchlistResponse.from(updated));
            });
        }

        app.post("/api/watchlists/import", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            String name = ctx.formParam("name");
            boolean applyPersonalData = parseBooleanOrDefault(ctx.formParam("applyPersonalData"), true);
            boolean overwriteConflicts = parseBooleanOrDefault(ctx.formParam("overwriteConflicts"), false);
            UploadedFile file = requireBoundedCsv(ctx);
            try (InputStream is = file.content()) {
                ImportResult result = importWatchlist.executeWithReport(
                        userId, name, is, applyPersonalData, overwriteConflicts);
                ctx.status(201).json(WatchlistDtos.WatchlistResponse.from(
                        WatchlistSummary.owned(result.watchlist()), result.report()));
            }
        });

        app.post("/api/watchlists/{watchlistId}/import/preview", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            UploadedFile file = requireBoundedCsv(ctx);
            try (InputStream is = file.content()) {
                WatchlistDiff diff = previewWatchlistUpdate.execute(userId, watchlistId, is);
                ctx.json(WatchlistDtos.WatchlistUpdatePreviewResponse.from(diff));
            }
        });

        app.put("/api/watchlists/{watchlistId}/import", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            UploadedFile file = requireBoundedCsv(ctx);
            Set<MediaId> excludeAddedIds = FilterCriteriaParser.parseMediaIdSet(ctx.formParam("excludeAddedIds"));
            Set<MediaId> keepRemovedIds = FilterCriteriaParser.parseMediaIdSet(ctx.formParam("keepRemovedIds"));
            Set<MediaId> markSeenIds = FilterCriteriaParser.parseMediaIdSet(ctx.formParam("markSeenIds"));
            boolean applyPersonalData = parseBooleanOrDefault(ctx.formParam("applyPersonalData"), true);
            boolean overwriteConflicts = parseBooleanOrDefault(ctx.formParam("overwriteConflicts"), false);
            try (InputStream is = file.content()) {
                ImportResult result = updateWatchlist.executeWithReport(
                        userId, watchlistId, is, excludeAddedIds, keepRemovedIds, markSeenIds,
                        applyPersonalData, overwriteConflicts);
                ctx.json(WatchlistDtos.WatchlistResponse.from(
                        WatchlistSummary.owned(result.watchlist()), result.report()));
            }
        });

        app.delete("/api/watchlists/{watchlistId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            deleteWatchlist.execute(userId, watchlistId);
            ctx.status(204);
        });

        if (addWatchlistItem != null) {
            app.post("/api/watchlists/{watchlistId}/items", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                WatchlistDtos.AddWatchlistItemRequest request =
                        ctx.bodyAsClass(WatchlistDtos.AddWatchlistItemRequest.class);
                if (request == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                MediaId mediaId = MediaId.fromString(request.mediaId());
                boolean added = addWatchlistItem.execute(userId, watchlistId, mediaId);
                ctx.json(new WatchlistDtos.AddWatchlistItemResponse(added));
            });
        }

        if (removeWatchlistItem != null) {
            app.delete("/api/watchlists/{watchlistId}/items/{mediaId}", ctx -> {
                UserId userId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
                removeWatchlistItem.execute(userId, watchlistId, mediaId);
                ctx.status(204);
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

    private static boolean parseBooleanOrDefault(String raw, boolean defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(raw.trim());
    }
}
