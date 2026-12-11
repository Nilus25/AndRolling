package com.imdbselector.domain.valueobject;

import java.util.Objects;

public sealed interface OperationDestination
        permits OperationDestination.ExistingWatchlist,
                OperationDestination.NewWatchlist {

    record ExistingWatchlist(WatchlistId watchlistId) implements OperationDestination {
        public ExistingWatchlist {
            Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        }
    }

    record NewWatchlist(WatchlistName name) implements OperationDestination {
        public NewWatchlist {
            Objects.requireNonNull(name, "name must not be null");
        }
    }
}
