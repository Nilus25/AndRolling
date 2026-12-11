package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.OperationDestination;
import com.imdbselector.domain.valueobject.WatchlistOperationSpec;

import java.util.Objects;
import java.util.Set;

public record WatchlistOperationCommand(
        WatchlistOperationSpec spec,
        OperationDestination destination,
        Set<MediaId> excludedMediaIds
) {
    public WatchlistOperationCommand {
        Objects.requireNonNull(spec, "spec must not be null");
        excludedMediaIds = excludedMediaIds == null ? Set.of() : Set.copyOf(excludedMediaIds);
    }
}
