package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.MatchedStreamingOffer;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record WatchlistItemView(
        MediaItem item,
        boolean seen,
        boolean inProgress,
        BigDecimal userRating,
        LocalDate lastWatchedAt,
        List<MatchedStreamingOffer> matchedOffers,
        Instant addedAt
) {
    public WatchlistItemView {
        matchedOffers = matchedOffers == null ? List.of() : List.copyOf(matchedOffers);
    }

    public WatchlistItemView(
            MediaItem item,
            boolean seen,
            boolean inProgress,
            BigDecimal userRating,
            LocalDate lastWatchedAt,
            List<MatchedStreamingOffer> matchedOffers
    ) {
        this(item, seen, inProgress, userRating, lastWatchedAt, matchedOffers, null);
    }

    public WatchlistItemView(
            MediaItem item,
            boolean seen,
            boolean inProgress,
            BigDecimal userRating,
            LocalDate lastWatchedAt
    ) {
        this(item, seen, inProgress, userRating, lastWatchedAt, List.of(), null);
    }

    public WatchlistItemView(MediaItem item, boolean seen) {
        this(item, seen, false, null, null, List.of(), null);
    }

    public WatchlistItemView(MediaItem item, boolean seen, boolean inProgress) {
        this(item, seen, inProgress, null, null, List.of(), null);
    }
}
