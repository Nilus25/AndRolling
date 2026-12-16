package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.social.GetWatchlistCreatorReviewUseCase;
import com.imdbselector.application.usecase.social.WatchlistCreatorReview;
import com.imdbselector.application.usecase.watchlist.ExportWatchlistCsvUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ListPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistCsvExport;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.infrastructure.adapter.in.http.dto.SocialDtos;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class WatchlistBrowseController {
    private final ListPublicWatchlistsUseCase listPublic;
    private final GetWatchlistItemsUseCase getWatchlistItems;
    private final ExportWatchlistCsvUseCase exportWatchlistCsv;
    private final GetWatchlistCreatorReviewUseCase getWatchlistCreatorReview;
    private final AuthRequestContext authContext;
    private final ScoreSourcePreference scoreSourcePreference;

    public WatchlistBrowseController(
            ListPublicWatchlistsUseCase listPublic,
            GetWatchlistItemsUseCase getWatchlistItems,
            ExportWatchlistCsvUseCase exportWatchlistCsv,
            AuthRequestContext authContext
    ) {
        this(listPublic, getWatchlistItems, exportWatchlistCsv, null, authContext, ScoreSourcePreference.OMDB);
    }

    public WatchlistBrowseController(
            ListPublicWatchlistsUseCase listPublic,
            GetWatchlistItemsUseCase getWatchlistItems,
            ExportWatchlistCsvUseCase exportWatchlistCsv,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(listPublic, getWatchlistItems, exportWatchlistCsv, null, authContext, scoreSourcePreference);
    }

    public WatchlistBrowseController(
            ListPublicWatchlistsUseCase listPublic,
            GetWatchlistItemsUseCase getWatchlistItems,
            ExportWatchlistCsvUseCase exportWatchlistCsv,
            GetWatchlistCreatorReviewUseCase getWatchlistCreatorReview,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.listPublic = Objects.requireNonNull(listPublic);
        this.getWatchlistItems = Objects.requireNonNull(getWatchlistItems);
        this.exportWatchlistCsv = Objects.requireNonNull(exportWatchlistCsv);
        this.getWatchlistCreatorReview = getWatchlistCreatorReview;
        this.authContext = Objects.requireNonNull(authContext);
        this.scoreSourcePreference = Objects.requireNonNull(scoreSourcePreference);
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/watchlists/public", ctx -> {
            UserId userId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            boolean officialOnly = userId == null || Boolean.parseBoolean(ctx.queryParam("official"));
            List<WatchlistDtos.WatchlistResponse> list = listPublic.execute(userId, officialOnly).stream()
                    .map(WatchlistDtos.WatchlistResponse::from)
                    .toList();
            ctx.json(list);
        });

        app.get("/api/watchlists/{watchlistId}/items", ctx -> {
            UserId userId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            WatchlistTarget target = WatchlistTarget.parse(ctx.pathParam("watchlistId"));

            FilterCriteria criteria = FilterCriteriaParser.fromQueryParams(ctx);
            SortBy sortBy = SortBy.fromString(ctx.queryParam("sortBy"));
            SortDirection sortDir = SortDirection.fromString(ctx.queryParam("sortDir"), null);
            Integer pageParam = FilterCriteriaParser.parseOptionalInt("page", ctx.queryParam("page"));
            Integer sizeParam = FilterCriteriaParser.parseOptionalInt("size", ctx.queryParam("size"));
            int page = pageParam == null ? 0 : pageParam;
            int size = sizeParam == null ? GetWatchlistItemsUseCase.DEFAULT_PAGE_SIZE : sizeParam;

            PagedWatchlistItems result = getWatchlistItems.executePaged(
                    userId, target, criteria, sortBy, sortDir, page, size);
            ctx.json(WatchlistDtos.PagedWatchlistItemsResponse.from(result, scoreSourcePreference));
        });

        app.get("/api/watchlists/{watchlistId}/export", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistTarget target = WatchlistTarget.parse(ctx.pathParam("watchlistId"));

            FilterCriteria criteria = FilterCriteriaParser.fromQueryParams(ctx);
            SortBy sortBy = SortBy.fromString(ctx.queryParam("sortBy"));
            SortDirection sortDir = SortDirection.fromString(ctx.queryParam("sortDir"), null);

            WatchlistCsvExport export = exportWatchlistCsv.execute(userId, target, criteria, sortBy, sortDir);
            ctx.contentType("text/csv; charset=utf-8");
            ctx.header("Content-Disposition", "attachment; filename=\"" + export.filename() + "\"");
            ctx.header("Cache-Control", "no-store");
            ctx.result(export.csvBytes());
        });

        if (getWatchlistCreatorReview != null) {
            app.get("/api/watchlists/{watchlistId}/media/{mediaId}/creator-review", ctx -> {
                UserId userId = authContext.tryAuthenticatedUser(ctx).orElse(null);
                WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
                MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
                if (userId != null) {
                    ctx.header("Cache-Control", "no-store");
                }
                Optional<WatchlistCreatorReview> review = getWatchlistCreatorReview.execute(userId, watchlistId, mediaId);
                if (review.isEmpty()) {
                    ctx.status(204);
                } else {
                    ctx.json(SocialDtos.WatchlistCreatorReviewResponse.from(review.get()));
                }
            });
        }
    }
}
