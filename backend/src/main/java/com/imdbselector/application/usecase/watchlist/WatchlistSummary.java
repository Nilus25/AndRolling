package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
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
        int directShareCount,
        boolean roomsEnabled,
        int pendingSuggestionCount,
        boolean canEdit,
        WatchlistShareRole directShareRole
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
            List<TagLink> tagLinks,
            boolean directlyShared,
            int directShareCount,
            boolean roomsEnabled,
            int pendingSuggestionCount
    ) {
        this(
                id,
                name,
                itemCount,
                updatedAt,
                owned,
                ownerName,
                visibility,
                shareCode,
                official,
                pinned,
                tags,
                tagLinks,
                directlyShared,
                directShareCount,
                roomsEnabled,
                pendingSuggestionCount,
                owned && !official,
                directlyShared ? WatchlistShareRole.VIEWER : null
        );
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
            List<Tag> tags,
            List<TagLink> tagLinks,
            boolean directlyShared,
            int directShareCount
    ) {
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, pinned, tags, tagLinks, directlyShared, directShareCount, true, 0);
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
            List<Tag> tags,
            List<TagLink> tagLinks
    ) {
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, pinned, tags, tagLinks, false, 0, true, 0);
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
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, false, List.of(), List.of(), false, 0, true, 0);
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
        this(id, name, itemCount, updatedAt, owned, ownerName, visibility, shareCode, official, pinned, tags, List.of(), false, 0, true, 0);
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
                tagLinks == null ? List.of() : List.copyOf(tagLinks),
                false,
                0,
                watchlist.roomsEnabled(),
                0,
                owned && !watchlist.official(),
                null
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
                0,
                projection.roomsEnabled(),
                0,
                owned && !projection.official(),
                null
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
        return from(projection, owned, ownerName, pinned, tags, tagLinks, directlyShared, directShareCount, 0);
    }

    public static WatchlistSummary from(
            WatchlistSummaryProjection projection,
            boolean owned,
            String ownerName,
            boolean pinned,
            List<Tag> tags,
            List<TagLink> tagLinks,
            boolean directlyShared,
            int directShareCount,
            int pendingSuggestionCount
    ) {
        return from(
                projection,
                owned,
                ownerName,
                pinned,
                tags,
                tagLinks,
                directlyShared,
                directShareCount,
                pendingSuggestionCount,
                owned && !projection.official(),
                directlyShared ? WatchlistShareRole.VIEWER : null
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
            int directShareCount,
            int pendingSuggestionCount,
            boolean canEdit,
            WatchlistShareRole directShareRole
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
                directShareCount,
                projection.roomsEnabled(),
                Math.max(0, pendingSuggestionCount),
                canEdit,
                directShareRole
        );
    }

    public WatchlistSummary withPendingSuggestionCount(int nextPendingSuggestionCount) {
        return new WatchlistSummary(
                id,
                name,
                itemCount,
                updatedAt,
                owned,
                ownerName,
                visibility,
                shareCode,
                official,
                pinned,
                tags,
                tagLinks,
                directlyShared,
                directShareCount,
                roomsEnabled,
                Math.max(0, nextPendingSuggestionCount),
                canEdit,
                directShareRole
        );
    }

    public WatchlistSummary withCollaboration(
            boolean nextCanEdit,
            WatchlistShareRole nextDirectShareRole,
            boolean nextDirectlyShared
    ) {
        return new WatchlistSummary(
                id,
                name,
                itemCount,
                updatedAt,
                owned,
                ownerName,
                visibility,
                shareCode,
                official,
                pinned,
                tags,
                tagLinks,
                nextDirectlyShared,
                directShareCount,
                roomsEnabled,
                pendingSuggestionCount,
                nextCanEdit,
                nextDirectShareRole
        );
    }
}
