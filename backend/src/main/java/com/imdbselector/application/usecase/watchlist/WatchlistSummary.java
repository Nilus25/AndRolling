package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.List;

public record WatchlistSummary(
        WatchlistId id,
        String name,
        int itemCount,
        Instant updatedAt,
        boolean owned,
        String ownerName,
        WatchlistVisibility visibility,
        String shareCode,
        boolean official,
        boolean pinned,
        List<Tag> tags,
        List<TagLink> tagLinks,
        boolean directlyShared,
        int directShareCount
) {
    public WatchlistSummary(
            WatchlistId id,
            String name,
            int itemCount,
            Instant updatedAt,
            boolean owned,
            String ownerName,
            WatchlistVisibility visibility,
            String shareCode,
            boolean official,
            boolean pinned,
            List<Tag> tags,
            List<TagLink> tagLinks
    ) {
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, pinned, tags, tagLinks, false, 0);
    }

    public WatchlistSummary(
            WatchlistId id,
            String name,
            int itemCount,
            Instant updatedAt,
            boolean owned,
            String ownerName,
            WatchlistVisibility visibility,
            String shareCode,
            boolean official
    ) {
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, false, List.of(), List.of(), false, 0);
    }

    public WatchlistSummary(
            WatchlistId id,
            String name,
            int itemCount,
            Instant updatedAt,
            boolean owned,
            String ownerName,
            WatchlistVisibility visibility,
            String shareCode,
            boolean official,
            boolean pinned,
            List<Tag> tags
    ) {
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, pinned, tags, List.of(), false, 0);
    }

    public static WatchlistSummary owned(Watchlist watchlist) {
        return from(watchlist, true, "You");
    }

    public static WatchlistSummary official(Watchlist watchlist) {
        return from(watchlist, false, SeedOfficialWatchlistsUseCase.OFFICIAL_CURATOR_USERNAME);
    }

    public static WatchlistSummary from(Watchlist watchlist, boolean owned, String ownerName) {
        return from(watchlist, owned, ownerName, false, List.of(), List.of());
    }

    public static WatchlistSummary from(
            Watchlist watchlist,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<Tag> tags
    ) {
        return from(watchlist, owned, ownerName, pinned, tags, List.of());
    }

    public static WatchlistSummary from(
            Watchlist watchlist,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<Tag> tags,
            List<TagLink> tagLinks
    ) {
        return new WatchlistSummary(
                watchlist.id(),
                watchlist.name(),
                watchlist.mediaItemIds().size(),
                watchlist.updatedAt(),
                owned,
                ownerName,
                watchlist.visibility(),
                owned ? watchlist.shareCode() : null,
                watchlist.official(),
                pinned,
                tags == null ? List.of() : List.copyOf(tags),
                tagLinks == null ? List.of() : List.copyOf(tagLinks)
        );
    }

    public static WatchlistSummary from(WatchlistSummaryProjection projection, boolean owned, String ownerName) {
        return from(projection, owned, ownerName, false, List.of(), List.of());
    }

    public static WatchlistSummary from(
            WatchlistSummaryProjection projection,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<Tag> tags
    ) {
        return from(projection, owned, ownerName, pinned, tags, List.of());
    }

    public static WatchlistSummary from(
            WatchlistSummaryProjection projection,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<Tag> tags,
            List<TagLink> tagLinks
    ) {
        return new WatchlistSummary(
                projection.id(),
                projection.name(),
                projection.itemCount(),
                projection.updatedAt(),
                owned,
                ownerName,
                projection.visibility(),
                owned ? projection.shareCode() : null,
                projection.official(),
                pinned,
                tags == null ? List.of() : List.copyOf(tags),
                tagLinks == null ? List.of() : List.copyOf(tagLinks),
                false,
                0
        );
    }

    public static WatchlistSummary from(
            WatchlistSummaryProjection projection,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<Tag> tags,
            List<TagLink> tagLinks,
            boolean directlyShared,
            int directShareCount
    ) {
        return new WatchlistSummary(
                projection.id(),
                projection.name(),
                projection.itemCount(),
                projection.updatedAt(),
                owned,
                ownerName,
                projection.visibility(),
                owned ? projection.shareCode() : null,
                projection.official(),
                pinned,
                tags == null ? List.of() : List.copyOf(tags),
                tagLinks == null ? List.of() : List.copyOf(tagLinks),
                directlyShared,
                directShareCount
        );
    }
}
