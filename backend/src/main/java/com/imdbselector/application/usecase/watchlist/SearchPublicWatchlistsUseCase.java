package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicWatchlistHit;
import com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicWatchlistSearchPage;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.domain.valueobject.LibrarySearchQuery;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.PublicSearchCursor;
import com.imdbselector.domain.valueobject.PublicWatchlistSort;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class SearchPublicWatchlistsUseCase {
    private final PublicWatchlistSearchPort searchPort;
    private final WatchlistRepository watchlistRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;

    public SearchPublicWatchlistsUseCase(PublicWatchlistSearchPort searchPort) {
        this(searchPort, null, null);
    }

    public SearchPublicWatchlistsUseCase(
            PublicWatchlistSearchPort searchPort,
            WatchlistRepository watchlistRepository,
            LiveWatchlistResolver liveWatchlistResolver
    ) {
        this.searchPort = Objects.requireNonNull(searchPort);
        this.watchlistRepository = watchlistRepository;
        this.liveWatchlistResolver = liveWatchlistResolver;
    }

    public PublicWatchlistSearchPage execute(
            String rawQuery,
            String rawTagSlug,
            Integer limit,
            Integer offset
    ) {
        return execute(null, rawQuery, rawTagSlug, null, limit, offset, null);
    }

    public PublicWatchlistSearchPage execute(
            UserId viewerId,
            String rawQuery,
            String rawTagSlug,
            String rawSort,
            Integer limit,
            Integer offset,
            String rawCursor
    ) {
        TagSlug tagSlug = (rawTagSlug == null || rawTagSlug.isBlank()) ? null : TagSlug.of(rawTagSlug);
        int effectiveLimit = limit == null ? LibrarySearchQuery.DEFAULT_LIMIT : limit;
        PublicWatchlistSort sort = PublicWatchlistSort.fromString(rawSort);
        PublicSearchCursor cursor = (rawCursor == null || rawCursor.isBlank())
                ? null
                : PublicSearchCursor.decode(rawCursor);
        int effectiveOffset = cursor != null ? 0 : (offset == null ? 0 : offset);
        LibrarySearchQuery query = new LibrarySearchQuery(rawQuery, tagSlug, effectiveLimit, effectiveOffset, sort, cursor);
        PublicWatchlistSearchPage page = searchPort.search(query, viewerId);
        return hydrateLiveCounts(page, viewerId);
    }

    private PublicWatchlistSearchPage hydrateLiveCounts(PublicWatchlistSearchPage page, UserId viewerId) {
        if (watchlistRepository == null || liveWatchlistResolver == null) {
            return page;
        }
        List<WatchlistId> liveIds = new ArrayList<>();
        for (PublicWatchlistHit hit : page.official()) {
            if (hit.liveLinked()) {
                liveIds.add(hit.id());
            }
        }
        for (PublicWatchlistHit hit : page.community()) {
            if (hit.liveLinked()) {
                liveIds.add(hit.id());
            }
        }
        if (liveIds.isEmpty()) {
            return page;
        }
        Map<WatchlistId, LiveWatchlistDefinition> definitions = watchlistRepository.findLiveDefinitionsByWatchlistIds(liveIds);
        if (definitions.isEmpty()) {
            return page;
        }
        Map<WatchlistId, LiveWatchlistResolver.ResolvedLiveWatchlist> resolvedById =
                liveWatchlistResolver.resolveBatch(definitions, viewerId);
        List<PublicWatchlistHit> hydratedOfficial = page.official().stream()
                .map(hit -> applyLiveCount(hit, definitions, resolvedById, viewerId))
                .toList();
        List<PublicWatchlistHit> hydratedCommunity = page.community().stream()
                .map(hit -> applyLiveCount(hit, definitions, resolvedById, viewerId))
                .toList();
        return new PublicWatchlistSearchPage(hydratedOfficial, hydratedCommunity, page.hasMore(), page.nextCursor());
    }

    private PublicWatchlistHit applyLiveCount(
            PublicWatchlistHit hit,
            Map<WatchlistId, LiveWatchlistDefinition> definitions,
            Map<WatchlistId, LiveWatchlistResolver.ResolvedLiveWatchlist> resolvedById,
            UserId viewerId
    ) {
        if (!hit.liveLinked()) {
            return hit;
        }
        LiveWatchlistDefinition definition = definitions.get(hit.id());
        LiveWatchlistResolver.ResolvedLiveWatchlist resolved = resolvedById.get(hit.id());
        if (definition == null || resolved == null) {
            return hit;
        }
        int itemCount = liveWatchlistResolver.countItems(resolved, definition, viewerId);
        return hit.withItemCount(itemCount);
    }
}
