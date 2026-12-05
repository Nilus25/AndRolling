package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.catalog.GetFilterMetadataUseCase;
import com.imdbselector.application.usecase.catalog.ListWatchProvidersUseCase;
import com.imdbselector.application.usecase.watchlist.ExportWatchlistCsvUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.ListAccessibleWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.ListPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.PagedWatchlistItems;
import com.imdbselector.application.usecase.watchlist.WatchlistCsvExport;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SortBy;
import com.imdbselector.domain.valueobject.SortDirection;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;

import java.util.List;
import java.util.Objects;

public final class WatchlistBrowseController {
    private final ListAccessibleWatchlistsUseCase listAccessible;
    private final ListPublicWatchlistsUseCase listPublic;
    private final GetWatchlistItemsUseCase getWatchlistItems;
    private final ExportWatchlistCsvUseCase exportWatchlistCsv;
    private final GetFilterMetadataUseCase getFilterMetadata;
    private final ListWatchProvidersUseCase listWatchProviders;
    private final AuthRequestContext authContext;
    private final ScoreSourcePreference scoreSourcePreference;

    public WatchlistBrowseController(
            ListAccessibleWatchlistsUseCase listAccessible,
            ListPublicWatchlistsUseCase listPublic,
            GetWatchlistItemsUseCase getWatchlistItems,
            ExportWatchlistCsvUseCase exportWatchlistCsv,
            GetFilterMetadataUseCase getFilterMetadata,
            AuthRequestContext authContext
    ) {
        this(
                listAccessible,
                listPublic,
                getWatchlistItems,
                exportWatchlistCsv,
                getFilterMetadata,
                authContext,
                ScoreSourcePreference.OMDB
        );
    }

    public WatchlistBrowseController(
            ListAccessibleWatchlistsUseCase listAccessible,
            ListPublicWatchlistsUseCase listPublic,
            GetWatchlistItemsUseCase getWatchlistItems,
            ExportWatchlistCsvUseCase exportWatchlistCsv,
            GetFilterMetadataUseCase getFilterMetadata,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(
                listAccessible,
                listPublic,
                getWatchlistItems,
                exportWatchlistCsv,
                getFilterMetadata,
                null,
                authContext,
                scoreSourcePreference
        );
    }

    public WatchlistBrowseController(
            ListAccessibleWatchlistsUseCase listAccessible,
            ListPublicWatchlistsUseCase listPublic,
            GetWatchlistItemsUseCase getWatchlistItems,
            ExportWatchlistCsvUseCase exportWatchlistCsv,
            GetFilterMetadataUseCase getFilterMetadata,
            ListWatchProvidersUseCase listWatchProviders,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.listAccessible = Objects.requireNonNull(listAccessible);
        this.listPublic = Objects.requireNonNull(listPublic);
        this.getWatchlistItems = Objects.requireNonNull(getWatchlistItems);
        this.exportWatchlistCsv = Objects.requireNonNull(exportWatchlistCsv);
        this.getFilterMetadata = Objects.requireNonNull(getFilterMetadata);
        this.listWatchProviders = listWatchProviders;
        this.authContext = Objects.requireNonNull(authContext);
        this.scoreSourcePreference = Objects.requireNonNull(scoreSourcePreference);
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/metadata/filters", ctx -> ctx.json(getFilterMetadata.execute()));
        app.get("/api/metadata/watch-providers", ctx -> {
            if (listWatchProviders == null) {
                ctx.json(List.of());
                return;
            }
            String rawRegion = ctx.queryParam("region");
            RegionCode region = (rawRegion == null || rawRegion.isBlank()) ? null : RegionCode.of(rawRegion);
            ctx.json(listWatchProviders.execute(region));
        });

        app.get("/api/watchlists", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            List<WatchlistDtos.WatchlistResponse> list = listAccessible.execute(userId).stream()
                    .map(WatchlistDtos.WatchlistResponse::from)
                    .toList();
            ctx.json(list);
        });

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
    }
}
