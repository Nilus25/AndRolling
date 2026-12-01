package com.imdbselector.application.usecase.catalog;

import java.util.List;

public record WatchlistImportReport(
        int linkedCount,
        int newlyCatalogedCount,
        List<SkippedImportItem> skippedItems
) {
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
        return new WatchlistImportReport(0, 0, List.of());
    }
}
