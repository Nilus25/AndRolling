package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.port.out.CatalogSearchReadPort.MediaTypeFilter;
import com.imdbselector.application.usecase.catalog.BrowseMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.GetMediaDetailsUseCase;
import com.imdbselector.application.usecase.catalog.MediaDetailsView;
import com.imdbselector.application.usecase.catalog.ResolveTmdbMediaUseCase;
import com.imdbselector.application.usecase.catalog.SearchMediaCatalogUseCase;
import com.imdbselector.application.usecase.watchlist.SyncMediaWatchlistMembershipUseCase;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.infrastructure.adapter.in.http.dto.CatalogSearchDtos;
import com.imdbselector.infrastructure.adapter.in.http.dto.MediaDetailsDtos;
import io.javalin.Javalin;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class MediaController {
    private final GetMediaDetailsUseCase getMediaDetails;
    private final BrowseMediaCatalogUseCase browseMediaCatalog;
    private final SearchMediaCatalogUseCase searchMediaCatalog;
    private final ResolveTmdbMediaUseCase resolveTmdbMedia;
    private final SyncMediaWatchlistMembershipUseCase syncMediaWatchlists;
    private final AuthRequestContext authContext;
    private final ScoreSourcePreference scoreSourcePreference;

    public MediaController(
            GetMediaDetailsUseCase getMediaDetails,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(getMediaDetails, null, null, null, null, authContext, scoreSourcePreference);
    }

    public MediaController(
            GetMediaDetailsUseCase getMediaDetails,
            SearchMediaCatalogUseCase searchMediaCatalog,
            ResolveTmdbMediaUseCase resolveTmdbMedia,
            SyncMediaWatchlistMembershipUseCase syncMediaWatchlists,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(getMediaDetails, null, searchMediaCatalog, resolveTmdbMedia, syncMediaWatchlists, authContext, scoreSourcePreference);
    }

    public MediaController(
            GetMediaDetailsUseCase getMediaDetails,
            BrowseMediaCatalogUseCase browseMediaCatalog,
            SearchMediaCatalogUseCase searchMediaCatalog,
            ResolveTmdbMediaUseCase resolveTmdbMedia,
            SyncMediaWatchlistMembershipUseCase syncMediaWatchlists,
            AuthRequestContext authContext,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.getMediaDetails = Objects.requireNonNull(getMediaDetails, "getMediaDetails must not be null");
        this.browseMediaCatalog = browseMediaCatalog;
        this.searchMediaCatalog = searchMediaCatalog;
        this.resolveTmdbMedia = resolveTmdbMedia;
        this.syncMediaWatchlists = syncMediaWatchlists;
        this.authContext = Objects.requireNonNull(authContext, "authContext must not be null");
        this.scoreSourcePreference = Objects.requireNonNull(scoreSourcePreference, "scoreSourcePreference must not be null");
    }

    public void registerRoutes(Javalin app) {
        if (browseMediaCatalog != null) {
            app.get("/api/media/catalog", ctx -> {
                UserId actorId = authContext.tryAuthenticatedUser(ctx).orElse(null);
                if (actorId != null) {
                    ctx.header("Cache-Control", "no-store");
                }
                MediaTypeFilter typeFilter = MediaTypeFilter.fromParam(ctx.queryParam("type"));
                FilterCriteria filterCriteria = Boolean.parseBoolean(ctx.queryParam("applyFilters"))
                        ? FilterCriteriaParser.fromQueryParams(ctx)
                        : null;
                Integer offset = parseOptionalInt("offset", ctx.queryParam("offset"));
                Integer limit = parseOptionalInt("limit", ctx.queryParam("limit"));
                BrowseMediaCatalogUseCase.BrowseResponse response =
                        browseMediaCatalog.execute(actorId, typeFilter, filterCriteria, offset, limit);
                ctx.json(CatalogSearchDtos.CatalogBrowseResponse.from(response, scoreSourcePreference));
            });
        }

        if (searchMediaCatalog != null) {
            app.get("/api/media/search", ctx -> {
                UserId actorId = authContext.tryAuthenticatedUser(ctx).orElse(null);
                if (actorId != null) {
                    ctx.header("Cache-Control", "no-store");
                }
                String query = ctx.queryParam("q");
                MediaTypeFilter typeFilter = MediaTypeFilter.fromParam(ctx.queryParam("type"));
                FilterCriteria filterCriteria = Boolean.parseBoolean(ctx.queryParam("applyFilters"))
                        ? FilterCriteriaParser.fromQueryParams(ctx)
                        : null;
                boolean includeTmdb = Boolean.parseBoolean(ctx.queryParam("includeTmdb"));
                Integer offset = parseOptionalInt("offset", ctx.queryParam("offset"));
                Integer limit = parseOptionalInt("limit", ctx.queryParam("limit"));
                SearchMediaCatalogUseCase.SearchResponse response =
                        searchMediaCatalog.execute(actorId, query, typeFilter, filterCriteria, includeTmdb, offset, limit);
                ctx.json(CatalogSearchDtos.CatalogSearchResponse.from(response, scoreSourcePreference));
            });
        }

        if (resolveTmdbMedia != null) {
            app.post("/api/media/resolve-tmdb", ctx -> {
                UserId actorId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                CatalogSearchDtos.ResolveTmdbRequest request = ctx.bodyAsClass(CatalogSearchDtos.ResolveTmdbRequest.class);
                if (request == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                MediaType mediaType = request.mediaType() == null || request.mediaType().isBlank()
                        ? MediaType.MOVIE
                        : MediaType.fromLabel(request.mediaType());
                RegionCode region = parseOptionalRegion(request.region());
                MediaDetailsView details = resolveTmdbMedia.execute(actorId, request.tmdbId(), mediaType, region);
                ctx.json(MediaDetailsDtos.MediaDetailsResponse.from(details, scoreSourcePreference));
            });
        }

        if (syncMediaWatchlists != null) {
            app.put("/api/media/{mediaId}/watchlists", ctx -> {
                UserId actorId = authContext.requireAuthenticatedUser(ctx);
                ctx.header("Cache-Control", "no-store");
                MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
                CatalogSearchDtos.SyncMediaWatchlistsRequest request =
                        ctx.bodyAsClass(CatalogSearchDtos.SyncMediaWatchlistsRequest.class);
                if (request == null) {
                    throw new IllegalArgumentException("Request body must not be null");
                }
                Set<WatchlistId> desired = new LinkedHashSet<>();
                if (request.watchlistIds() != null) {
                    for (String rawId : request.watchlistIds()) {
                        if (rawId != null && !rawId.isBlank()) {
                            desired.add(WatchlistId.fromString(rawId.trim()));
                        }
                    }
                }
                List<WatchlistId> updated = syncMediaWatchlists.execute(actorId, mediaId, desired);
                List<String> responseIds = updated.stream().map(id -> id.value().toString()).toList();
                ctx.json(new CatalogSearchDtos.SyncMediaWatchlistsResponse(responseIds));
            });
        }

        app.get("/api/media/{mediaId}/details", ctx -> {
            UserId actorId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            MediaId mediaId = MediaId.fromString(ctx.pathParam("mediaId"));
            RegionCode region = parseOptionalRegion(ctx.queryParam("region"));
            if (actorId != null) {
                ctx.header("Cache-Control", "no-store");
            }
            MediaDetailsView details = getMediaDetails.execute(actorId, mediaId, region)
                    .orElseThrow(() -> new ResourceNotFoundException("Media item not found: " + mediaId.value()));
            ctx.json(MediaDetailsDtos.MediaDetailsResponse.from(details, scoreSourcePreference));
        });
    }

    private static RegionCode parseOptionalRegion(String rawRegion) {
        if (rawRegion == null || rawRegion.isBlank()) {
            return null;
        }
        return RegionCode.of(rawRegion);
    }

    private static Integer parseOptionalInt(String paramName, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(rawValue.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid " + paramName + " parameter");
        }
    }
}
