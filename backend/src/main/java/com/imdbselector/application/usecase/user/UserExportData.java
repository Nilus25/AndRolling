package com.imdbselector.application.usecase.user;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserTagVote;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record UserExportData(
        Instant exportedAt,
        User user,
        List<MediaItem> seenMovies,
        List<MediaItem> inProgressItems,
        List<OwnedWatchlistExport> ownedWatchlists,
        List<SubscribedWatchlistSummary> subscriptions,
        List<Review> reviews,
        List<UserMediaRating> ratings,
        List<UserTagVote> tagVotes,
        Map<MediaId, MediaItem> mediaById,
        List<String> friendUsernames,
        List<DirectShareExport> directWatchlistShares,
        List<RoomCommentExport> roomComments,
        List<RoomSuggestionExport> roomSuggestions,
        List<RoomSuggestionVoteExport> roomSuggestionVotes,
        List<LikedWatchlistExport> likedWatchlists
) {
    public UserExportData {
        seenMovies = seenMovies == null ? List.of() : List.copyOf(seenMovies);
        inProgressItems = inProgressItems == null ? List.of() : List.copyOf(inProgressItems);
        ownedWatchlists = ownedWatchlists == null ? List.of() : List.copyOf(ownedWatchlists);
        subscriptions = subscriptions == null ? List.of() : List.copyOf(subscriptions);
        reviews = reviews == null ? List.of() : List.copyOf(reviews);
        ratings = ratings == null ? List.of() : List.copyOf(ratings);
        tagVotes = tagVotes == null ? List.of() : List.copyOf(tagVotes);
        mediaById = mediaById == null ? Map.of() : Map.copyOf(mediaById);
        friendUsernames = friendUsernames == null ? List.of() : List.copyOf(friendUsernames);
        directWatchlistShares = directWatchlistShares == null ? List.of() : List.copyOf(directWatchlistShares);
        roomComments = roomComments == null ? List.of() : List.copyOf(roomComments);
        roomSuggestions = roomSuggestions == null ? List.of() : List.copyOf(roomSuggestions);
        roomSuggestionVotes = roomSuggestionVotes == null ? List.of() : List.copyOf(roomSuggestionVotes);
        likedWatchlists = likedWatchlists == null ? List.of() : List.copyOf(likedWatchlists);
    }

    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<MediaItem> inProgressItems,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions,
            List<Review> reviews,
            List<UserMediaRating> ratings,
            List<UserTagVote> tagVotes,
            Map<MediaId, MediaItem> mediaById,
            List<String> friendUsernames,
            List<DirectShareExport> directWatchlistShares,
            List<RoomCommentExport> roomComments,
            List<RoomSuggestionExport> roomSuggestions,
            List<RoomSuggestionVoteExport> roomSuggestionVotes
    ) {
        this(
                exportedAt,
                user,
                seenMovies,
                inProgressItems,
                ownedWatchlists,
                subscriptions,
                reviews,
                ratings,
                tagVotes,
                mediaById,
                friendUsernames,
                directWatchlistShares,
                roomComments,
                roomSuggestions,
                roomSuggestionVotes,
                List.of()
        );
    }

    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<MediaItem> inProgressItems,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions,
            List<Review> reviews,
            List<UserMediaRating> ratings,
            List<UserTagVote> tagVotes,
            Map<MediaId, MediaItem> mediaById,
            List<String> friendUsernames,
            List<DirectShareExport> directWatchlistShares
    ) {
        this(
                exportedAt,
                user,
                seenMovies,
                inProgressItems,
                ownedWatchlists,
                subscriptions,
                reviews,
                ratings,
                tagVotes,
                mediaById,
                friendUsernames,
                directWatchlistShares,
                List.of(),
                List.of(),
                List.of()
        );
    }

    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions
    ) {
        this(exportedAt, user, seenMovies, List.of(), ownedWatchlists, subscriptions, List.of(), List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<MediaItem> inProgressItems,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions
    ) {
        this(exportedAt, user, seenMovies, inProgressItems, ownedWatchlists, subscriptions, List.of(), List.of(), List.of(), Map.of(), List.of(), List.of());
    }

    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<MediaItem> inProgressItems,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions,
            List<Review> reviews,
            List<UserMediaRating> ratings
    ) {
        this(exportedAt, user, seenMovies, inProgressItems, ownedWatchlists, subscriptions, reviews, ratings, List.of(), Map.of(), List.of(), List.of());
    }

    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<MediaItem> inProgressItems,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions,
            List<Review> reviews,
            List<UserMediaRating> ratings,
            List<UserTagVote> tagVotes,
            Map<MediaId, MediaItem> mediaById
    ) {
        this(exportedAt, user, seenMovies, inProgressItems, ownedWatchlists, subscriptions, reviews, ratings, tagVotes, mediaById, List.of(), List.of());
    }

    public record LiveSourceExport(
            String kind,
            WatchlistId watchlistId,
            String watchlistName,
            String ownerName,
            VirtualWatchlistKind virtualKind
    ) {
    }

    public record OwnedWatchlistExport(
            Watchlist watchlist,
            List<MediaItem> items,
            boolean pinned,
            List<TagSlug> tags,
            List<TagLink> tagLinks,
            LiveWatchlistOperator liveOperator,
            List<LiveSourceExport> liveSources
    ) {
        public OwnedWatchlistExport(Watchlist watchlist, List<MediaItem> items) {
            this(watchlist, items, false, List.of(), List.of(), null, List.of());
        }

        public OwnedWatchlistExport(
                Watchlist watchlist,
                List<MediaItem> items,
                boolean pinned,
                List<TagSlug> tags,
                List<TagLink> tagLinks
        ) {
            this(watchlist, items, pinned, tags, tagLinks, null, List.of());
        }

        public OwnedWatchlistExport {
            items = items == null ? List.of() : List.copyOf(items);
            tags = tags == null ? List.of() : List.copyOf(tags);
            tagLinks = tagLinks == null ? List.of() : List.copyOf(tagLinks);
            liveSources = liveSources == null ? List.of() : List.copyOf(liveSources);
        }
    }

    public record SubscribedWatchlistSummary(
            Watchlist watchlist,
            String ownerName,
            boolean pinned
    ) {
        public SubscribedWatchlistSummary(Watchlist watchlist, String ownerName) {
            this(watchlist, ownerName, false);
        }
    }

    public record DirectShareExport(
            String watchlistName,
            String recipientUsername,
            WatchlistShareRole role
    ) {
        public DirectShareExport(String watchlistName, String recipientUsername) {
            this(watchlistName, recipientUsername, WatchlistShareRole.VIEWER);
        }

        public DirectShareExport {
            role = role == null ? WatchlistShareRole.VIEWER : role;
        }
    }

    public record RoomCommentExport(
            WatchlistId watchlistId,
            String watchlistName,
            String ownerName,
            String body,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record RoomSuggestionExport(
            WatchlistId watchlistId,
            String watchlistName,
            String ownerName,
            MediaId mediaId,
            String note,
            SuggestionStatus status,
            Instant createdAt
    ) {
    }

    public record RoomSuggestionVoteExport(
            WatchlistSuggestionId suggestionId,
            WatchlistId watchlistId,
            MediaId mediaId
    ) {
    }

    public record LikedWatchlistExport(
            WatchlistId watchlistId,
            String watchlistName,
            String ownerName,
            Instant likedAt
    ) {
    }
}
