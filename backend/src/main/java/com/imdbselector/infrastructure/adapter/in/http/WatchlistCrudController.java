package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase.ImportResult;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistDiff;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;

import java.io.InputStream;
import java.util.Objects;
import java.util.Set;

public final class WatchlistCrudController {
    private final ImportWatchlistUseCase importWatchlist;
    private final PreviewWatchlistUpdateUseCase previewWatchlistUpdate;
    private final UpdateWatchlistUseCase updateWatchlist;
    private final DeleteWatchlistUseCase deleteWatchlist;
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
        this.importWatchlist = Objects.requireNonNull(importWatchlist);
        this.previewWatchlistUpdate = Objects.requireNonNull(previewWatchlistUpdate);
        this.updateWatchlist = Objects.requireNonNull(updateWatchlist);
        this.deleteWatchlist = Objects.requireNonNull(deleteWatchlist);
        this.authContext = Objects.requireNonNull(authContext);
        if (maxUploadBytes <= 0) {
            throw new IllegalArgumentException("maxUploadBytes must be positive");
        }
        this.maxUploadBytes = maxUploadBytes;
    }

    public void registerRoutes(Javalin app) {
        app.post("/api/watchlists", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            String name = ctx.formParam("name");
            UploadedFile file = requireBoundedCsv(ctx);
            try (InputStream is = file.content()) {
                ImportResult result = importWatchlist.executeWithReport(userId, name, is);
                ctx.status(201).json(WatchlistDtos.WatchlistResponse.from(
                        WatchlistSummary.from(result.watchlist(), true, "You"), result.report()));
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
            try (InputStream is = file.content()) {
                ImportResult result = updateWatchlist.executeWithReport(
                        userId, watchlistId, is, excludeAddedIds, keepRemovedIds, markSeenIds);
                ctx.json(WatchlistDtos.WatchlistResponse.from(
                        WatchlistSummary.from(result.watchlist(), true, "You"), result.report()));
            }
        });

        app.delete("/api/watchlists/{watchlistId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            deleteWatchlist.execute(userId, watchlistId);
            ctx.status(204);
        });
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
