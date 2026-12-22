package com.imdbselector.application.usecase.user;

import com.imdbselector.application.usecase.social.SendFriendRequestUseCase;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.TitleRef;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record UserBackupDocument(
        int schemaVersion,
        Instant exportedAt,
        String username,
        String friendCode,
        Preferences preferences,
        List<ProgressEntry> watchProgress,
        List<RatingEntry> ratings,
        List<ReviewEntry> reviews,
        List<WatchlistEntry> watchlists,
        List<SubscribedWatchlistEntry> subscribedWatchlists,
        List<TagVoteEntry> tagVotes,
        List<String> friends,
        List<DirectWatchlistShareEntry> directWatchlistShares,
        List<RoomCommentEntry> roomComments,
        List<RoomSuggestionEntry> roomSuggestions,
        List<RoomSuggestionVoteEntry> roomSuggestionVotes,
        List<LikedWatchlistEntry> likedWatchlists
) {
    public static final int SUPPORTED_SCHEMA_VERSION = 2;
    public static final int MAX_WATCHLISTS = 200;
    public static final int MAX_ENTRIES_PER_SECTION = 20_000;
    public static final int MAX_STREAMING_SUBSCRIPTIONS = 100;

    public UserBackupDocument(
            int schemaVersion,
            Instant exportedAt,
            String username,
            String friendCode,
            Preferences preferences,
            List<ProgressEntry> watchProgress,
            List<RatingEntry> ratings,
            List<ReviewEntry> reviews,
            List<WatchlistEntry> watchlists,
            List<SubscribedWatchlistEntry> subscribedWatchlists,
            List<TagVoteEntry> tagVotes,
            List<String> friends,
            List<DirectWatchlistShareEntry> directWatchlistShares,
            List<RoomCommentEntry> roomComments,
            List<RoomSuggestionEntry> roomSuggestions,
            List<RoomSuggestionVoteEntry> roomSuggestionVotes
    ) {
        this(
                schemaVersion,
                exportedAt,
                username,
                friendCode,
                preferences,
                watchProgress,
                ratings,
                reviews,
                watchlists,
                subscribedWatchlists,
                tagVotes,
                friends,
                directWatchlistShares,
                roomComments,
                roomSuggestions,
                roomSuggestionVotes,
                List.of()
        );
    }

    public UserBackupDocument(
            int schemaVersion,
            Instant exportedAt,
            String username,
            String friendCode,
            Preferences preferences,
            List<ProgressEntry> watchProgress,
            List<RatingEntry> ratings,
            List<ReviewEntry> reviews,
            List<WatchlistEntry> watchlists,
            List<SubscribedWatchlistEntry> subscribedWatchlists,
            List<TagVoteEntry> tagVotes,
            List<String> friends,
            List<DirectWatchlistShareEntry> directWatchlistShares
    ) {
        this(
                schemaVersion,
                exportedAt,
                username,
                friendCode,
                preferences,
                watchProgress,
                ratings,
                reviews,
                watchlists,
                subscribedWatchlists,
                tagVotes,
                friends,
                directWatchlistShares,
                List.of(),
                List.of(),
                List.of()
        );
    }

    public UserBackupDocument(
            int schemaVersion,
            Instant exportedAt,
            String username,
            Preferences preferences,
            List<ProgressEntry> watchProgress,
            List<RatingEntry> ratings,
            List<ReviewEntry> reviews,
            List<WatchlistEntry> watchlists,
            List<SubscribedWatchlistEntry> subscribedWatchlists,
            List<TagVoteEntry> tagVotes
    ) {
        this(
                schemaVersion,
                exportedAt,
                username,
                null,
                preferences,
                watchProgress,
                ratings,
                reviews,
                watchlists,
                subscribedWatchlists,
                tagVotes,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );
    }

    public UserBackupDocument {
        watchProgress = watchProgress == null ? List.of() : List.copyOf(watchProgress);
        ratings = ratings == null ? List.of() : List.copyOf(ratings);
        reviews = reviews == null ? List.of() : List.copyOf(reviews);
        watchlists = watchlists == null ? List.of() : List.copyOf(watchlists);
        subscribedWatchlists = subscribedWatchlists == null ? List.of() : List.copyOf(subscribedWatchlists);
        tagVotes = tagVotes == null ? List.of() : List.copyOf(tagVotes);
        friends = friends == null ? List.of() : List.copyOf(friends);
        directWatchlistShares = directWatchlistShares == null ? List.of() : List.copyOf(directWatchlistShares);
        roomComments = roomComments == null ? List.of() : List.copyOf(roomComments);
        roomSuggestions = roomSuggestions == null ? List.of() : List.copyOf(roomSuggestions);
        roomSuggestionVotes = roomSuggestionVotes == null ? List.of() : List.copyOf(roomSuggestionVotes);
        likedWatchlists = likedWatchlists == null ? List.of() : List.copyOf(likedWatchlists);
    }

    public void validateBounds() {
        if (schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported backup schemaVersion: " + schemaVersion);
        }
        if (watchlists.size() > MAX_WATCHLISTS) {
            throw new IllegalArgumentException("Backup exceeds maximum watchlist count of " + MAX_WATCHLISTS);
        }
        if (watchProgress.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException("Backup exceeds maximum watchProgress count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (ratings.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException("Backup exceeds maximum ratings count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (reviews.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException("Backup exceeds maximum reviews count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (subscribedWatchlists.size() > MAX_WATCHLISTS) {
            throw new IllegalArgumentException("Backup exceeds maximum subscribed watchlists count of " + MAX_WATCHLISTS);
        }
        if (tagVotes.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException("Backup exceeds maximum tagVotes count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (friends.size() > SendFriendRequestUseCase.MAX_FRIENDS) {
            throw new IllegalArgumentException(
                    "Backup exceeds maximum friends count of " + SendFriendRequestUseCase.MAX_FRIENDS);
        }
        if (directWatchlistShares.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException(
                    "Backup exceeds maximum directWatchlistShares count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (roomComments.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException(
                    "Backup exceeds maximum roomComments count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (roomSuggestions.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException(
                    "Backup exceeds maximum roomSuggestions count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (roomSuggestionVotes.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException(
                    "Backup exceeds maximum roomSuggestionVotes count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (likedWatchlists.size() > MAX_ENTRIES_PER_SECTION) {
            throw new IllegalArgumentException(
                    "Backup exceeds maximum likedWatchlists count of " + MAX_ENTRIES_PER_SECTION);
        }
        if (preferences != null && preferences.subscriptions() != null
                && preferences.subscriptions().size() > MAX_STREAMING_SUBSCRIPTIONS) {
            throw new IllegalArgumentException(
                    "Backup exceeds maximum streaming subscriptions count of " + MAX_STREAMING_SUBSCRIPTIONS);
        }
        int totalWatchlistItems = 0;
        for (WatchlistEntry watchlist : watchlists) {
            if (watchlist != null && watchlist.items() != null) {
                totalWatchlistItems += watchlist.items().size();
                if (totalWatchlistItems > MAX_ENTRIES_PER_SECTION) {
                    throw new IllegalArgumentException(
                            "Backup exceeds maximum total watchlist items count of " + MAX_ENTRIES_PER_SECTION);
                }
            }
        }
    }

    public record Preferences(
            String queryFlavor,
            String watchRegion,
            List<SubscriptionItem> subscriptions
    ) {
        public Preferences {
            subscriptions = subscriptions == null ? List.of() : List.copyOf(subscriptions);
        }
    }

    public record SubscriptionItem(
            int providerId,
            String regionCode
    ) {
    }

    public record ProgressEntry(
            TitleRef media,
            ProgressStatus status
    ) {
    }

    public record RatingEntry(
            TitleRef media,
            BigDecimal rating,
            Instant updatedAt
    ) {
    }

    public record ReviewEntry(
            TitleRef media,
            LocalDate watchedAt,
            BigDecimal rating,
            String reviewText,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record LiveSourceEntry(
            String kind,
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            String virtualKind
    ) {
    }

    public record WatchlistEntry(
            String name,
            String visibility,
            boolean pinned,
            List<String> tags,
            List<TagLinkEntry> tagLinks,
            List<TitleRef> items,
            Boolean roomsEnabled,
            String liveOperator,
            List<LiveSourceEntry> liveSources
    ) {
        public WatchlistEntry(
                String name,
                String visibility,
                boolean pinned,
                List<String> tags,
                List<TagLinkEntry> tagLinks,
                List<TitleRef> items
        ) {
            this(name, visibility, pinned, tags, tagLinks, items, Boolean.TRUE, null, List.of());
        }

        public WatchlistEntry(
                String name,
                String visibility,
                boolean pinned,
                List<String> tags,
                List<TagLinkEntry> tagLinks,
                List<TitleRef> items,
                Boolean roomsEnabled
        ) {
            this(name, visibility, pinned, tags, tagLinks, items, roomsEnabled, null, List.of());
        }

        public WatchlistEntry {
            tags = tags == null ? List.of() : List.copyOf(tags);
            tagLinks = tagLinks == null ? List.of() : List.copyOf(tagLinks);
            items = items == null ? List.of() : List.copyOf(items);
            liveSources = liveSources == null ? List.of() : List.copyOf(liveSources);
        }

        public boolean isLiveLinked() {
            return liveOperator != null && !liveOperator.isBlank();
        }

        public boolean effectiveRoomsEnabled() {
            return !Boolean.FALSE.equals(roomsEnabled);
        }
    }

    public record TagLinkEntry(
            String parentSlug,
            String childSlug
    ) {
    }

    public record SubscribedWatchlistEntry(
            UUID watchlistId,
            String name,
            String ownerName,
            boolean pinned
    ) {
    }

    public record TagVoteEntry(
            TitleRef media,
            String tagSlug,
            String tagLabel,
            short vote
    ) {
        public TagVoteEntry(TitleRef media, String tagSlug, short vote) {
            this(media, tagSlug, null, vote);
        }
    }

    public record DirectWatchlistShareEntry(
            String watchlistName,
            String recipientUsername,
            String role
    ) {
        public DirectWatchlistShareEntry(String watchlistName, String recipientUsername) {
            this(watchlistName, recipientUsername, null);
        }
    }

    public record RoomCommentEntry(
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            String body,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record RoomSuggestionEntry(
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            TitleRef media,
            String note,
            String status,
            Instant createdAt
    ) {
    }

    public record RoomSuggestionVoteEntry(
            UUID suggestionId,
            UUID watchlistId,
            TitleRef media
    ) {
    }

    public record LikedWatchlistEntry(
            UUID watchlistId,
            String watchlistName,
            String ownerName,
            Instant likedAt
    ) {
    }
}
