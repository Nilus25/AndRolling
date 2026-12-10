package com.imdbselector.application.usecase.user;

import com.imdbselector.application.usecase.catalog.WatchlistImportReport.SkippedImportItem;

import java.util.List;

public record ImdbRatingsImportReport(
        boolean dryRun,
        boolean overwriteConflicts,
        int totalRows,
        int matchedInCatalog,
        int newlyCatalogedCount,
        int needsExternalLookup,
        int watchStatusToAdd,
        int ratingsToAdd,
        int ratingsToUpdate,
        int reviewsToAdd,
        int reviewsSkippedAsDuplicate,
        List<SkippedImportItem> skippedItems
) {
    public ImdbRatingsImportReport {
        skippedItems = skippedItems == null ? List.of() : List.copyOf(skippedItems);
    }
}
