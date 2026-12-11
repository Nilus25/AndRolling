package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.watchlist.BatchAddWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchRemoveWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.BatchWatchlistItemsResult;
import com.imdbselector.application.usecase.watchlist.ExecuteWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistOperationUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationCommand;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationPreview;
import com.imdbselector.application.usecase.watchlist.WatchlistOperationResult;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.OperationDestination;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;
import com.imdbselector.domain.valueobject.WatchlistOperationSpec;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public final class WatchlistOperationsController {
    private final PreviewWatchlistOperationUseCase previewOperation;
    private final ExecuteWatchlistOperationUseCase executeOperation;
    private final BatchAddWatchlistItemsUseCase batchAddItems;
    private final BatchRemoveWatchlistItemsUseCase batchRemoveItems;
    private final AuthRequestContext authContext;
    private final ScoreSourcePreference scoreSourcePreference;

    public WatchlistOperationsController(
            PreviewWatchlistOperationUseCase previewOperation,
            ExecuteWatchlistOperationUseCase executeOperation,
            BatchAddWatchlistItemsUseCase batchAddItems,
            BatchRemoveWatchlistItemsUseCase batchRemoveItems,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.previewOperation = Objects.requireNonNull(previewOperation);
        this.executeOperation = Objects.requireNonNull(executeOperation);
        this.batchAddItems = Objects.requireNonNull(batchAddItems);
        this.batchRemoveItems = Objects.requireNonNull(batchRemoveItems);
        this.authContext = Objects.requireNonNull(authContext);
        this.scoreSourcePreference = scoreSourcePreference == null ? ScoreSourcePreference.OMDB : scoreSourcePreference;
    }

    public void registerRoutes(Javalin app) {
        app.post("/api/watchlists/operations/preview", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            WatchlistDtos.WatchlistOperationRequest req =
                    ctx.bodyAsClass(WatchlistDtos.WatchlistOperationRequest.class);
            WatchlistOperationCommand command = toCommand(req);
            WatchlistOperationPreview preview = previewOperation.execute(userId, command);
            ctx.json(WatchlistDtos.WatchlistOperationPreviewResponse.from(preview, scoreSourcePreference));
        });

        app.post("/api/watchlists/operations/apply", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            WatchlistDtos.WatchlistOperationRequest req =
                    ctx.bodyAsClass(WatchlistDtos.WatchlistOperationRequest.class);
            WatchlistOperationCommand command = toCommand(req);
            WatchlistOperationResult result = executeOperation.execute(userId, command);
            ctx.status(result.createdNewWatchlist() ? 201 : 200)
                    .json(WatchlistDtos.WatchlistOperationApplyResponse.from(result));
        });

        app.post("/api/watchlists/{watchlistId}/items/batch-add", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistDtos.BatchWatchlistItemsRequest req =
                    ctx.bodyAsClass(WatchlistDtos.BatchWatchlistItemsRequest.class);
            List<MediaId> mediaIds = parseMediaIdList(req == null ? null : req.mediaIds());
            BatchWatchlistItemsResult result = batchAddItems.execute(userId, watchlistId, mediaIds);
            ctx.json(WatchlistDtos.BatchWatchlistItemsResponse.from(result));
        });

        app.post("/api/watchlists/{watchlistId}/items/batch-remove", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistDtos.BatchWatchlistItemsRequest req =
                    ctx.bodyAsClass(WatchlistDtos.BatchWatchlistItemsRequest.class);
            List<MediaId> mediaIds = parseMediaIdList(req == null ? null : req.mediaIds());
            BatchWatchlistItemsResult result = batchRemoveItems.execute(userId, watchlistId, mediaIds);
            ctx.json(WatchlistDtos.BatchWatchlistItemsResponse.from(result));
        });
    }

    private static WatchlistOperationCommand toCommand(WatchlistDtos.WatchlistOperationRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        if (req.mode() == null || req.mode().isBlank()) {
            throw new IllegalArgumentException("mode is required");
        }
        WatchlistOperationMode mode;
        try {
            mode = WatchlistOperationMode.valueOf(req.mode().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported operation mode: " + req.mode());
        }
        if (req.sourceA() == null || req.sourceA().isBlank()) {
            throw new IllegalArgumentException("sourceA is required");
        }
        WatchlistTarget sourceA = WatchlistTarget.parse(req.sourceA());
        WatchlistTarget sourceB = (req.sourceB() == null || req.sourceB().isBlank())
                ? null
                : WatchlistTarget.parse(req.sourceB());
        WatchlistOperationSpec spec = switch (mode) {
            case COPY -> new WatchlistOperationSpec.Copy(sourceA);
            case UNION, INTERSECTION, DIFFERENCE -> {
                if (sourceB == null) {
                    throw new IllegalArgumentException(mode + " requires sourceB");
                }
                yield new WatchlistOperationSpec.BinarySetOp(mode, sourceA, sourceB);
            }
            case FILTER_SLICE -> new WatchlistOperationSpec.FilterSlice(sourceA, toFilterCriteria(req.filter()));
        };

        boolean hasTargetId = req.targetWatchlistId() != null && !req.targetWatchlistId().isBlank();
        boolean hasNewName = req.newWatchlistName() != null && !req.newWatchlistName().isBlank();
        if (hasTargetId && hasNewName) {
            throw new IllegalArgumentException("Specify either targetWatchlistId or newWatchlistName, not both");
        }
        OperationDestination destination = null;
        if (hasTargetId) {
            destination = new OperationDestination.ExistingWatchlist(
                    WatchlistId.fromString(req.targetWatchlistId().trim()));
        } else if (hasNewName) {
            destination = new OperationDestination.NewWatchlist(WatchlistName.of(req.newWatchlistName()));
        }

        Set<MediaId> excludedIds = parseMediaIdSet(req.excludedMediaIds());
        return new WatchlistOperationCommand(spec, destination, excludedIds);
    }

    private static FilterCriteria toFilterCriteria(WatchlistDtos.FilterSliceRequest req) {
        if (req == null) {
            return FilterCriteria.unfiltered();
        }
        return FilterCriteriaParser.fromTypedValues(
                req.minRating(),
                req.maxRating(),
                req.minYear(),
                req.maxYear(),
                req.minRuntime(),
                req.maxRuntime(),
                req.minVotes(),
                req.maxVotes(),
                req.genres(),
                req.mediaTypes(),
                req.keywords(),
                req.excludeSeen(),
                req.startedOnly(),
                req.query(),
                req.quickSearch(),
                req.originCountries(),
                req.certifications(),
                req.originalLanguages(),
                req.minSeasons(),
                req.maxSeasons(),
                req.seriesStatuses(),
                req.excludeSequels(),
                req.onlyOnMySubscriptions(),
                req.watchRegion(),
                req.subscriptions()
        );
    }

    private static List<MediaId> parseMediaIdList(List<String> rawIds) {
        if (rawIds == null || rawIds.isEmpty()) {
            return List.of();
        }
        return rawIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(MediaId::fromString)
                .toList();
    }

    private static Set<MediaId> parseMediaIdSet(List<String> rawIds) {
        if (rawIds == null || rawIds.isEmpty()) {
            return Set.of();
        }
        Set<MediaId> ids = new LinkedHashSet<>(rawIds.size());
        for (String raw : rawIds) {
            if (raw != null && !raw.isBlank()) {
                ids.add(MediaId.fromString(raw.trim()));
            }
        }
        return Set.copyOf(ids);
    }
}
