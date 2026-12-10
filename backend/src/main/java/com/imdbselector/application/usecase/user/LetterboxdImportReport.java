package com.imdbselector.application.usecase.user;

import java.util.List;

public record LetterboxdImportReport(
        int matchedInCatalog,
        int newlyCataloged,
        int resolvedViaBoxdIt,
        int seenAdded,
        int ratingsAdded,
        int ratingsUpdated,
        int reviewsAdded,
        int reviewsSkippedAsDuplicate,
        int reviewsTruncated,
        int watchlistsCreated,
        int watchlistsUpdated,
        int watchlistItemsLinked,
        List<UnresolvedTitle> unresolvedTitles,
        List<String> warnings
) {
    public record UnresolvedTitle(String title, Integer year, String reason) {
    }

    public LetterboxdImportReport {
        unresolvedTitles = unresolvedTitles == null ? List.of() : List.copyOf(unresolvedTitles);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
