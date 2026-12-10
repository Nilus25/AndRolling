package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.usecase.catalog.WatchlistImportReport.SkippedImportItem;

import java.util.List;

public record WatchlistImportPreview(
        int totalRows,
        int matchedInCatalog,
        int needsExternalLookup,
        boolean hasPersonalData,
        int watchStatusToAdd,
        int ratingsToAdd,
        int ratingsToUpdate,
        int reviewsToAdd,
        List<SkippedImportItem> skippedItems
) {
    public WatchlistImportPreview {
        skippedItems = skippedItems == null ? List.of() : List.copyOf(skippedItems);
    }
}
