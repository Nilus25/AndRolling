package com.imdbselector.application.usecase.user;

import java.time.Instant;
import java.util.UUID;

public record LetterboxdImportJobStatus(
        UUID jobId,
        Phase phase,
        int processedTitles,
        int totalTitlesToResolve,
        String currentStepLabel,
        Instant startedAt,
        Instant updatedAt,
        LetterboxdImportReport report,
        String error
) {
    public enum Phase {
        QUEUED,
        RESOLVING_TITLES,
        APPLYING_ACTIVITY,
        CREATING_WATCHLISTS,
        COMPLETED,
        FAILED;

        public boolean isTerminal() {
            return this == COMPLETED || this == FAILED;
        }
    }
}
