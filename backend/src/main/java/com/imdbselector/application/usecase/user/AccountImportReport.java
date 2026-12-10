package com.imdbselector.application.usecase.user;

import com.imdbselector.domain.valueobject.TitleRef;

import java.util.List;

public record AccountImportReport(
        boolean dryRun,
        boolean overwriteConflicts,
        boolean preferencesWillUpdate,
        int streamingSubscriptionsToAdd,
        int watchlistsToCreate,
        int watchlistsToMerge,
        int watchlistsToOverwrite,
        int watchStatusToAdd,
        int watchStatusToUpdate,
        int ratingsToAdd,
        int ratingsToUpdate,
        int reviewsToAdd,
        int reviewsSkippedAsDuplicate,
        int subscriptionsToAdd,
        int pinsToAdd,
        int pinsSkippedDueToLimit,
        int tagVotesToApply,
        List<TitleRef> unresolvedTitles
) {
    public AccountImportReport {
        unresolvedTitles = unresolvedTitles == null ? List.of() : List.copyOf(unresolvedTitles);
    }
}
