package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.WatchlistSummaryProjection;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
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
        WatchlistShareRole directShareRole,
        boolean liveLinked,
        LiveWatchlistOperator liveOperator,
        List<LiveWatchlistResolver.LiveSourceView> liveSources,
        int unavailableSourceCount,
        int likeCount,
        boolean likedByMe
) {
    public WatchlistSummary {
        liveSources = liveSources == null ? List.of() : List.copyOf(liveSources);
        unavailableSourceCount = Math.max(0, unavailableSourceCount);
        likeCount = Math.max(0, likeCount);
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
            int directShareCount,
            boolean roomsEnabled,
            int pendingSuggestionCount,
            boolean canEdit,
            WatchlistShareRole directShareRole,
            boolean liveLinked,
            LiveWatchlistOperator liveOperator,
            List<LiveWatchlistResolver.LiveSourceView> liveSources,
            int unavailableSourceCount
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
                canEdit,
                directShareRole,
                liveLinked,
                liveOperator,
                liveSources,
                unavailableSourceCount,
                0,
                false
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
            int directShareCount,
            boolean roomsEnabled,
            int pendingSuggestionCount,
            boolean canEdit,
            WatchlistShareRole directShareRole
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
                canEdit,
                directShareRole,
                false,
                null,
                List.of(),
                0,
                0,
                false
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
                owned && !watchlist.official() && !watchlist.isLiveLinked(),
                null,
                watchlist.isLiveLinked(),
                watchlist.isLiveLinked() ? watchlist.liveDefinition().operator() : null,
                List.of(),
                0,
                0,
                false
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
                owned && !projection.official() && !projection.isLiveLinked(),
                null,
                projection.isLiveLinked(),
                projection.liveOperator(),
                List.of(),
                0,
                projection.likeCount(),
                false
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
                owned && !projection.official() && !projection.isLiveLinked(),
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
                canEdit && !projection.isLiveLinked(),
                directShareRole,
                projection.isLiveLinked(),
                projection.liveOperator(),
                List.of(),
                0,
                projection.likeCount(),
                false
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
                directShareRole,
                liveLinked,
                liveOperator,
                liveSources,
                unavailableSourceCount,
                likeCount,
                likedByMe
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
                nextCanEdit && !liveLinked,
                nextDirectShareRole,
                liveLinked,
                liveOperator,
                liveSources,
                unavailableSourceCount,
                likeCount,
                likedByMe
        );
    }

    public WatchlistSummary withLiveMetadata(
            LiveWatchlistOperator nextOperator,
            List<LiveWatchlistResolver.LiveSourceView> nextSources,
            int nextItemCount,
            int nextUnavailableSourceCount
    ) {
        return new WatchlistSummary(
                id,
                name,
                Math.max(0, nextItemCount),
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
                false,
                directShareRole,
                true,
                nextOperator,
                nextSources == null ? List.of() : List.copyOf(nextSources),
                Math.max(0, nextUnavailableSourceCount),
                likeCount,
                likedByMe
        );
    }

    public WatchlistSummary withLikes(int nextLikeCount, boolean nextLikedByMe) {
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
                pendingSuggestionCount,
                canEdit,
                directShareRole,
                liveLinked,
                liveOperator,
                liveSources,
                unavailableSourceCount,
                Math.max(0, nextLikeCount),
                nextLikedByMe
        );
    }
}
