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
        List<SkippedImportItem> skippedItems,
        String suggestedName
) {
    public WatchlistImportPreview(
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
        this(
                totalRows,
                matchedInCatalog,
                needsExternalLookup,
                hasPersonalData,
                watchStatusToAdd,
                ratingsToAdd,
                ratingsToUpdate,
                reviewsToAdd,
                skippedItems,
                null
        );
    }

    public WatchlistImportPreview {
        skippedItems = skippedItems == null ? List.of() : List.copyOf(skippedItems);
    }
}
