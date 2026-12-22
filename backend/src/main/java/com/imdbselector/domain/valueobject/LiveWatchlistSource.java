package com.imdbselector.domain.valueobject;

import java.util.Objects;

public sealed interface LiveWatchlistSource
        permits LiveWatchlistSource.Persisted, LiveWatchlistSource.Virtual, LiveWatchlistSource.Missing {

    record Persisted(WatchlistId watchlistId) implements LiveWatchlistSource {
        public Persisted {
            Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        }
    }

    record Virtual(VirtualWatchlistKind kind) implements LiveWatchlistSource {
        public Virtual {
            Objects.requireNonNull(kind, "kind must not be null");
        }
    }

    record Missing() implements LiveWatchlistSource {
    }

    LiveWatchlistSource MISSING = new Missing();

    static LiveWatchlistSource fromTarget(WatchlistTarget target) {
        Objects.requireNonNull(target, "target must not be null");
        return switch (target) {
            case WatchlistTarget.Persisted persisted -> new Persisted(persisted.id());
            case WatchlistTarget.Virtual virtual -> new Virtual(virtual.kind());
            case WatchlistTarget.Dynamic ignored ->
                    throw new IllegalArgumentException("Live-linked watchlists cannot reference another live-linked watchlist");
            case WatchlistTarget.Empty ignored ->
                    throw new IllegalArgumentException("Empty target cannot be used as a live watchlist source");
        };
    }
}
