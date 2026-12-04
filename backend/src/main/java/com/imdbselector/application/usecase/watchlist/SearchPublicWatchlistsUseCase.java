package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.PublicWatchlistSearchPort;
import com.imdbselector.domain.valueobject.LibrarySearchQuery;
import com.imdbselector.domain.valueobject.TagSlug;

import java.util.Objects;

public final class SearchPublicWatchlistsUseCase {
    private final PublicWatchlistSearchPort searchPort;

    public SearchPublicWatchlistsUseCase(PublicWatchlistSearchPort searchPort) {
        this.searchPort = Objects.requireNonNull(searchPort);
    }

    public PublicWatchlistSearchPort.PublicWatchlistSearchPage execute(
            String rawQuery,
            String rawTagSlug,
            Integer limit,
            Integer offset
    ) {
        TagSlug tagSlug = (rawTagSlug == null || rawTagSlug.isBlank()) ? null : TagSlug.of(rawTagSlug);
        int effectiveLimit = limit == null ? LibrarySearchQuery.DEFAULT_LIMIT : limit;
        int effectiveOffset = offset == null ? 0 : offset;
        LibrarySearchQuery query = new LibrarySearchQuery(rawQuery, tagSlug, effectiveLimit, effectiveOffset);
        return searchPort.search(query);
    }
}
