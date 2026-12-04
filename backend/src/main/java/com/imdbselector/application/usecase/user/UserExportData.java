package com.imdbselector.application.usecase.user;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.UserMediaRating;
import com.imdbselector.domain.model.Watchlist;

import java.time.Instant;
import java.util.List;

public record UserExportData(
        Instant exportedAt,
        User user,
        List<MediaItem> seenMovies,
        List<MediaItem> inProgressItems,
        List<OwnedWatchlistExport> ownedWatchlists,
        List<SubscribedWatchlistSummary> subscriptions,
        List<Review> reviews,
        List<UserMediaRating> ratings
) {
    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions
    ) {
        this(exportedAt, user, seenMovies, List.of(), ownedWatchlists, subscriptions, List.of(), List.of());
    }

    public UserExportData(
            Instant exportedAt,
            User user,
            List<MediaItem> seenMovies,
            List<MediaItem> inProgressItems,
            List<OwnedWatchlistExport> ownedWatchlists,
            List<SubscribedWatchlistSummary> subscriptions
    ) {
        this(exportedAt, user, seenMovies, inProgressItems, ownedWatchlists, subscriptions, List.of(), List.of());
    }
    public record OwnedWatchlistExport(
            Watchlist watchlist,
            List<MediaItem> items
    ) {
    }

    public record SubscribedWatchlistSummary(
            Watchlist watchlist,
            String ownerName
    ) {
    }
}
