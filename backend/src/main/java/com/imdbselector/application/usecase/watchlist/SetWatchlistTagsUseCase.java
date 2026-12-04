package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTag;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class SetWatchlistTagsUseCase {
    public static final int MAX_TAGS_PER_WATCHLIST = 10;

    private final WatchlistRepository watchlistRepository;
    private final WatchlistTagRepository tagRepository;
    private final TransactionPort transactionPort;

    public SetWatchlistTagsUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository,
            TransactionPort transactionPort
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public List<WatchlistTag> execute(UserId actorId, WatchlistId watchlistId, List<String> rawSlugs) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        Set<TagSlug> uniqueSlugs = new LinkedHashSet<>();
        if (rawSlugs != null) {
            for (String raw : rawSlugs) {
                uniqueSlugs.add(TagSlug.of(raw));
            }
        }
        if (uniqueSlugs.size() > MAX_TAGS_PER_WATCHLIST) {
            throw new IllegalArgumentException("A watchlist can have at most " + MAX_TAGS_PER_WATCHLIST + " tags");
        }
        List<TagSlug> orderedSlugs = List.copyOf(uniqueSlugs);

        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            if (watchlist.official()) {
                throw new ForbiddenException("Official watchlist tags are managed by administrators");
            }
            tagRepository.replaceTags(watchlistId, orderedSlugs);
            return tagRepository.findTagsByWatchlistId(watchlistId);
        });
    }

    public List<WatchlistTag> searchAvailableTags(String query, int limit) {
        int boundedLimit = Math.max(1, Math.min(limit, 20));
        String normalized = query == null ? "" : query.trim();
        if (normalized.length() > 64) {
            throw new IllegalArgumentException("Tag search query must be at most 64 characters");
        }
        return tagRepository.searchAvailableTags(normalized, boundedLimit);
    }
}
