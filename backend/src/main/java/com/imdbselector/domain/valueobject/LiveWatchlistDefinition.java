package com.imdbselector.domain.valueobject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record LiveWatchlistDefinition(
        LiveWatchlistOperator operator,
        List<LiveWatchlistSource> sources
) {
    public LiveWatchlistDefinition {
        Objects.requireNonNull(operator, "operator must not be null");
        Objects.requireNonNull(sources, "sources must not be null");
        if (sources.size() < operator.minSources() || sources.size() > operator.maxSources()) {
            throw new IllegalArgumentException(
                    "Operator " + operator.name() + " requires between "
                            + operator.minSources() + " and " + operator.maxSources() + " sources");
        }
        Set<LiveWatchlistSource> seen = new HashSet<>();
        for (LiveWatchlistSource source : sources) {
            Objects.requireNonNull(source, "Live watchlist source must not be null");
            if (!(source instanceof LiveWatchlistSource.Missing) && !seen.add(source)) {
                throw new IllegalArgumentException("Live watchlist sources must be distinct");
            }
        }
        sources = List.copyOf(sources);
    }

    public void requireNoMissingSources() {
        for (LiveWatchlistSource source : sources) {
            if (source instanceof LiveWatchlistSource.Missing) {
                throw new IllegalArgumentException("Live watchlist sources must all reference existing watchlists");
            }
        }
    }

    public boolean containsVirtualSource() {
        for (LiveWatchlistSource source : sources) {
            if (source instanceof LiveWatchlistSource.Virtual) {
                return true;
            }
        }
        return false;
    }

    public boolean containsMissingSource() {
        for (LiveWatchlistSource source : sources) {
            if (source instanceof LiveWatchlistSource.Missing) {
                return true;
            }
        }
        return false;
    }

    public List<WatchlistId> persistedSourceIds() {
        List<WatchlistId> ids = new ArrayList<>();
        for (LiveWatchlistSource source : sources) {
            if (source instanceof LiveWatchlistSource.Persisted persisted) {
                ids.add(persisted.watchlistId());
            }
        }
        return List.copyOf(ids);
    }
}
