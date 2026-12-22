package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.LibrarySearchQuery;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.time.Instant;
import java.util.List;

public interface PublicWatchlistSearchPort {
    default PublicWatchlistSearchPage search(LibrarySearchQuery query) {
        return search(query, null);
    }

    PublicWatchlistSearchPage search(LibrarySearchQuery query, UserId viewerId);

    default PublicTagTreeData loadPublicTagTree() {
        return new PublicTagTreeData(List.of(), List.of());
    }

    record PublicWatchlistHit(
            WatchlistId id,
            String name,
            int itemCount,
            Instant updatedAt,
            UserId ownerUserId,
            String ownerName,
            boolean official,
            int subscriberCount,
            List<Tag> tags,
            int likeCount,
            boolean likedByMe,
            boolean liveLinked,
            LiveWatchlistOperator liveOperator,
            Instant createdAt
    ) {
        public PublicWatchlistHit {
            tags = tags == null ? List.of() : List.copyOf(tags);
            likeCount = Math.max(0, likeCount);
        }

        public PublicWatchlistHit(
                WatchlistId id,
                String name,
                int itemCount,
                Instant updatedAt,
                UserId ownerUserId,
                String ownerName,
                boolean official,
                int subscriberCount,
                List<Tag> tags
        ) {
            this(id, name, itemCount, updatedAt, ownerUserId, ownerName, official, subscriberCount, tags, 0, false, false, null, updatedAt);
        }

        public PublicWatchlistHit withItemCount(int nextItemCount) {
            return new PublicWatchlistHit(
                    id,
                    name,
                    Math.max(0, nextItemCount),
                    updatedAt,
                    ownerUserId,
                    ownerName,
                    official,
                    subscriberCount,
                    tags,
                    likeCount,
                    likedByMe,
                    liveLinked,
                    liveOperator,
                    createdAt
            );
        }
    }

    record PublicWatchlistSearchPage(
            List<PublicWatchlistHit> official,
            List<PublicWatchlistHit> community,
            boolean hasMore,
            String nextCursor
    ) {
        public PublicWatchlistSearchPage {
            official = official == null ? List.of() : List.copyOf(official);
            community = community == null ? List.of() : List.copyOf(community);
        }

        public PublicWatchlistSearchPage(
                List<PublicWatchlistHit> official,
                List<PublicWatchlistHit> community,
                boolean hasMore
        ) {
            this(official, community, hasMore, null);
        }
    }

    record PublicTagNodeCount(
            Tag tag,
            int watchlistCount
    ) {
    }

    record PublicTagEdge(
            TagSlug parentSlug,
            TagSlug childSlug,
            int edgeCount
    ) {
    }

    record PublicTagTreeData(
            List<PublicTagNodeCount> tags,
            List<PublicTagEdge> edges
    ) {
        public PublicTagTreeData {
            tags = tags == null ? List.of() : List.copyOf(tags);
            edges = edges == null ? List.of() : List.copyOf(edges);
        }
    }
}
