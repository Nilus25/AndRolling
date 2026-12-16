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
        int friendsAccepted,
        int friendRequestsSent,
        int friendsSkipped,
        int directSharesAdded,
        int directSharesSkipped,
        int roomCommentsAdded,
        int roomSuggestionsAdded,
        int roomVotesAdded,
        int roomItemsSkipped,
        List<TitleRef> unresolvedTitles
) {
    public AccountImportReport(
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
            int friendsAccepted,
            int friendRequestsSent,
            int friendsSkipped,
            int directSharesAdded,
            int directSharesSkipped,
            List<TitleRef> unresolvedTitles
    ) {
        this(
                dryRun,
                overwriteConflicts,
                preferencesWillUpdate,
                streamingSubscriptionsToAdd,
                watchlistsToCreate,
                watchlistsToMerge,
                watchlistsToOverwrite,
                watchStatusToAdd,
                watchStatusToUpdate,
                ratingsToAdd,
                ratingsToUpdate,
                reviewsToAdd,
                reviewsSkippedAsDuplicate,
                subscriptionsToAdd,
                pinsToAdd,
                pinsSkippedDueToLimit,
                tagVotesToApply,
                friendsAccepted,
                friendRequestsSent,
                friendsSkipped,
                directSharesAdded,
                directSharesSkipped,
                0,
                0,
                0,
                0,
                unresolvedTitles
        );
    }

    public AccountImportReport {
        unresolvedTitles = unresolvedTitles == null ? List.of() : List.copyOf(unresolvedTitles);
    }
}
