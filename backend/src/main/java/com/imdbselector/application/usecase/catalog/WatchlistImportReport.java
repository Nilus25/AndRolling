package com.imdbselector.application.usecase.catalog;

import java.util.List;

public record WatchlistImportReport(
        int linkedCount,
        int newlyCatalogedCount,
        List<SkippedImportItem> skippedItems,
        int seenApplied,
        int ratingsApplied,
        int reviewsAdded
) {
    public WatchlistImportReport(
            int linkedCount,
            int newlyCatalogedCount,
            List<SkippedImportItem> skippedItems
    ) {
        this(linkedCount, newlyCatalogedCount, skippedItems, 0, 0, 0);
    }

    public WatchlistImportReport withPersonalData(int seenApplied, int ratingsApplied, int reviewsAdded) {
        return new WatchlistImportReport(
                linkedCount,
                newlyCatalogedCount,
                skippedItems,
                seenApplied,
                ratingsApplied,
                reviewsAdded
        );
    }

    public enum SkipReason {
        INVALID_IMDB_ID,
        UNSUPPORTED_MEDIA_TYPE,
        NOT_FOUND,
        LOOKUP_CAP_REACHED,
        PROVIDER_UNAVAILABLE
    }

    public record SkippedImportItem(
            String imdbId,
            String title,
            String rawType,
            SkipReason reason
    ) {
    }

    public static WatchlistImportReport empty() {
        return new WatchlistImportReport(0, 0, List.of(), 0, 0, 0);
    }
}
