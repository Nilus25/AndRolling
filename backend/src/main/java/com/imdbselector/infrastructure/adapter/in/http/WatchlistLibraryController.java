package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.application.usecase.watchlist.CloneWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.GetPublicTagTreeUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.RestoreWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SearchPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase;
import com.imdbselector.application.usecase.watchlist.ToggleWatchlistLikeUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistMetadataUseCase;
import com.imdbselector.application.usecase.watchlist.WatchlistSummary;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTarget;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.in.http.dto.WatchlistDtos;
import io.javalin.Javalin;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class WatchlistLibraryController {
    private final GetWatchlistLibraryUseCase getLibrary;
    private final SearchPublicWatchlistsUseCase searchPublic;
    private final GetPublicTagTreeUseCase getPublicTagTree;
    private final ToggleWatchlistLikeUseCase toggleLike;
    private final UpdateWatchlistMetadataUseCase updateMetadata;
    private final RestoreWatchlistUseCase restoreWatchlist;
    private final CloneWatchlistUseCase cloneWatchlist;
    private final PinWatchlistUseCase pinWatchlist;
    private final SetWatchlistTagsUseCase setTags;
    private final AuthRequestContext authContext;

    public WatchlistLibraryController(
            GetWatchlistLibraryUseCase getLibrary,
            SearchPublicWatchlistsUseCase searchPublic,
            GetPublicTagTreeUseCase getPublicTagTree,
            ToggleWatchlistLikeUseCase toggleLike,
            UpdateWatchlistMetadataUseCase updateMetadata,
            RestoreWatchlistUseCase restoreWatchlist,
            CloneWatchlistUseCase cloneWatchlist,
            PinWatchlistUseCase pinWatchlist,
            SetWatchlistTagsUseCase setTags,
            AuthRequestContext authContext
    ) {
        this.getLibrary = Objects.requireNonNull(getLibrary);
        this.searchPublic = Objects.requireNonNull(searchPublic);
        this.getPublicTagTree = Objects.requireNonNull(getPublicTagTree);
        this.toggleLike = Objects.requireNonNull(toggleLike);
        this.updateMetadata = Objects.requireNonNull(updateMetadata);
        this.restoreWatchlist = Objects.requireNonNull(restoreWatchlist);
        this.cloneWatchlist = Objects.requireNonNull(cloneWatchlist);
        this.pinWatchlist = Objects.requireNonNull(pinWatchlist);
        this.setTags = Objects.requireNonNull(setTags);
        this.authContext = Objects.requireNonNull(authContext);
    }

    public void registerRoutes(Javalin app) {
        app.get("/api/watchlists/library", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            ctx.header("Cache-Control", "no-store");
            GetWatchlistLibraryUseCase.WatchlistLibrary library = getLibrary.execute(userId);
            ctx.json(WatchlistDtos.WatchlistLibraryResponse.from(library));
        });

        app.get("/api/watchlists/public/search", ctx -> {
            UserId userId = authContext.tryAuthenticatedUser(ctx).orElse(null);
            String q = ctx.queryParam("q");
            String tag = ctx.queryParam("tag");
            String sort = ctx.queryParam("sort");
            String cursor = ctx.queryParam("cursor");
            Integer limit = FilterCriteriaParser.parseOptionalInt("limit", ctx.queryParam("limit"));
            Integer offset = FilterCriteriaParser.parseOptionalInt("offset", ctx.queryParam("offset"));

            PublicWatchlistSearchPort.PublicWatchlistSearchPage page = searchPublic.execute(
                    userId, q, tag, sort, limit, offset, cursor);
            if (userId == null) {
                ctx.header("Cache-Control", "public, max-age=60");
            } else {
                ctx.header("Cache-Control", "no-store");
            }
            ctx.json(WatchlistDtos.PublicWatchlistSearchResponse.from(page));
        });

        app.get("/api/watchlists/public/tag-tree", ctx -> {
            List<WatchlistDtos.PublicTagTreeNodeResponse> tree = getPublicTagTree.execute().stream()
                    .map(WatchlistDtos.PublicTagTreeNodeResponse::from)
                    .toList();
            ctx.header("Cache-Control", "public, max-age=60");
            ctx.json(tree);
        });

        app.post("/api/watchlists/{watchlistId}/like", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            ToggleWatchlistLikeUseCase.ToggleWatchlistLikeResult result = toggleLike.execute(userId, watchlistId);
            ctx.header("Cache-Control", "no-store");
            ctx.json(WatchlistDtos.ToggleWatchlistLikeResponse.from(result));
        });

        app.get("/api/tags/watchlist", ctx -> {
            authContext.requireAuthenticatedUser(ctx);
            String query = ctx.queryParam("query");
            Integer limit = FilterCriteriaParser.parseOptionalInt("limit", ctx.queryParam("limit"));
            int effectiveLimit = limit == null ? 10 : limit;
            List<WatchlistDtos.WatchlistTagResponse> tags = setTags.searchAvailableTags(query, effectiveLimit).stream()
                    .map(WatchlistDtos.WatchlistTagResponse::from)
                    .toList();
            ctx.header("Cache-Control", "no-store");
            ctx.json(tags);
        });

        app.patch("/api/watchlists/{watchlistId}", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistDtos.UpdateWatchlistRequest req = ctx.bodyAsClass(WatchlistDtos.UpdateWatchlistRequest.class);
            if (req == null) {
                throw new IllegalArgumentException("Request body must not be null");
            }
            WatchlistVisibility visibility = null;
            if (req.visibility() != null) {
                if (req.visibility().isBlank()) {
                    throw new IllegalArgumentException("Visibility must not be blank");
                }
                visibility = parseVisibility(req.visibility());
            }
            boolean updateTags = req.tagSlugs() != null || req.tagLinks() != null;
            List<SetWatchlistTagsUseCase.TagLinkInput> tagLinks = req.tagLinks() == null
                    ? List.of()
                    : req.tagLinks().stream()
                            .filter(Objects::nonNull)
                            .map(link -> new SetWatchlistTagsUseCase.TagLinkInput(link.parentSlug(), link.childSlug()))
                            .toList();
            WatchlistSummary updated = updateMetadata.execute(
                    userId, watchlistId, req.name(), visibility, updateTags, req.tagSlugs(), tagLinks, req.roomsEnabled());
            ctx.header("Cache-Control", "no-store");
            ctx.json(WatchlistDtos.WatchlistResponse.from(updated));
        });

        app.post("/api/watchlists/{watchlistId}/restore", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            WatchlistSummary restored = restoreWatchlist.execute(userId, watchlistId);
            ctx.json(WatchlistDtos.WatchlistResponse.from(restored));
        });

        app.post("/api/watchlists/{watchlistId}/clone", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistTarget sourceTarget = WatchlistTarget.parse(ctx.pathParam("watchlistId"));
            WatchlistSummary cloned = cloneWatchlist.execute(userId, sourceTarget);
            ctx.status(201).json(WatchlistDtos.WatchlistResponse.from(cloned));
        });

        app.put("/api/watchlists/{watchlistId}/pin", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            pinWatchlist.pin(userId, watchlistId);
            ctx.status(204);
        });

        app.delete("/api/watchlists/{watchlistId}/pin", ctx -> {
            UserId userId = authContext.requireAuthenticatedUser(ctx);
            WatchlistId watchlistId = WatchlistId.fromString(ctx.pathParam("watchlistId"));
            pinWatchlist.unpin(userId, watchlistId);
            ctx.status(204);
        });
    }

    private static WatchlistVisibility parseVisibility(String raw) {
        try {
            return WatchlistVisibility.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid visibility value: " + raw);
        }
    }
}
