package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistTagHierarchy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SetWatchlistTagsUseCase {
    public static final int MAX_TAGS_PER_WATCHLIST = WatchlistTagHierarchy.MAX_TAGS_PER_WATCHLIST;

    public record TagLinkInput(String parentSlug, String childSlug) {
    }

    public record Result(List<Tag> tags, List<TagLink> tagLinks) {
    }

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

    public List<Tag> execute(UserId actorId, WatchlistId watchlistId, List<String> rawSlugs) {
        return executeWithLinks(actorId, watchlistId, rawSlugs, List.of()).tags();
    }

    public Result executeWithLinks(
            UserId actorId,
            WatchlistId watchlistId,
            List<String> rawSlugs,
            List<TagLinkInput> rawLinks
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        List<TagSlug> slugs = new ArrayList<>();
        if (rawSlugs != null) {
            for (String raw : rawSlugs) {
                slugs.add(TagSlug.of(raw));
            }
        }
        List<TagLink> links = new ArrayList<>();
        if (rawLinks != null) {
            for (TagLinkInput rawLink : rawLinks) {
                if (rawLink != null) {
                    links.add(new TagLink(TagSlug.of(rawLink.parentSlug()), TagSlug.of(rawLink.childSlug())));
                }
            }
        }
        WatchlistTagHierarchy hierarchy = new WatchlistTagHierarchy(slugs, links);

        return transactionPort.inTransaction(() -> {
            Watchlist watchlist = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            if (watchlist.official()) {
                throw new ForbiddenException("Official watchlist tags are managed by administrators");
            }
            tagRepository.replaceTags(watchlistId, hierarchy.tags(), hierarchy.links());
            return new Result(
                    tagRepository.findTagsByWatchlistId(watchlistId),
                    tagRepository.findTagLinksByWatchlistId(watchlistId)
            );
        });
    }

    public List<Tag> searchAvailableTags(String query, int limit) {
        int boundedLimit = Math.max(1, Math.min(limit, 200));
        String normalized = query == null ? "" : query.trim();
        if (normalized.length() > 64) {
            throw new IllegalArgumentException("Tag search query must be at most 64 characters");
        }
        return tagRepository.searchAvailableTags(normalized, boundedLimit);
    }
}
