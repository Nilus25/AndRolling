package com.imdbselector.application.usecase.user;

import java.util.List;

public record LetterboxdImportPreview(
        int watchedCount,
        int ratingsCount,
        int diaryCount,
        int reviewsCount,
        int watchlistCount,
        int orphanedCount,
        List<DetectedList> detectedLists,
        int uniqueTitles,
        int matchedInCatalog,
        int needsExternalLookup,
        int externalLookupCap,
        List<String> warnings
) {
    public record DetectedList(
            String slug,
            String name,
            int itemCount,
            List<String> tags
    ) {
        public DetectedList {
            tags = tags == null ? List.of() : List.copyOf(tags);
        }
    }

    public LetterboxdImportPreview {
        detectedLists = detectedLists == null ? List.of() : List.copyOf(detectedLists);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
