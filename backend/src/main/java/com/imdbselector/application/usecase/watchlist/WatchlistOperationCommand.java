package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistOperationMode;
import com.imdbselector.domain.valueobject.WatchlistTarget;

import java.util.Objects;
import java.util.Set;

public record WatchlistOperationCommand(
        WatchlistOperationMode mode,
        WatchlistTarget sourceA,
        WatchlistTarget sourceB,
        FilterCriteria filterCriteria,
        WatchlistId targetWatchlistId,
        String newWatchlistName,
        Set<MediaId> excludedMediaIds
) {
    public WatchlistOperationCommand {
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(sourceA, "sourceA must not be null");
        if (mode.requiresSecondSource() && sourceB == null) {
            throw new IllegalArgumentException("sourceB is required for " + mode.name());
        }
        excludedMediaIds = excludedMediaIds == null ? Set.of() : Set.copyOf(excludedMediaIds);
    }
}
