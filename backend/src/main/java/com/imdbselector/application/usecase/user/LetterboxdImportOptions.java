package com.imdbselector.application.usecase.user;

import java.util.List;

public record LetterboxdImportOptions(
        boolean importWatched,
        boolean importRatings,
        boolean importDiaryAndReviews,
        boolean importWatchlist,
        String watchlistName,
        List<String> selectedListSlugs,
        boolean importListTags,
        boolean includeOrphaned,
        boolean overwriteConflicts
) {
    public static final String DEFAULT_WATCHLIST_NAME = "Letterboxd Watchlist";

    public LetterboxdImportOptions {
        watchlistName = watchlistName == null || watchlistName.isBlank()
                ? DEFAULT_WATCHLIST_NAME
                : watchlistName.trim();
        selectedListSlugs = selectedListSlugs == null ? null : List.copyOf(selectedListSlugs);
    }

    public static LetterboxdImportOptions defaults() {
        return new LetterboxdImportOptions(
                true,
                true,
                true,
                true,
                DEFAULT_WATCHLIST_NAME,
                null,
                false,
                false,
                false
        );
    }
}
