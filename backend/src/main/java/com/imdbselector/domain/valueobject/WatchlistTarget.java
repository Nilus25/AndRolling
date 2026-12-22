package com.imdbselector.domain.valueobject;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public sealed interface WatchlistTarget
        permits WatchlistTarget.Persisted,
                WatchlistTarget.Virtual,
                WatchlistTarget.Dynamic,
                WatchlistTarget.Empty {

    WatchlistTarget EMPTY = new Empty();

    record Persisted(WatchlistId id) implements WatchlistTarget {
        public Persisted {
            Objects.requireNonNull(id, "WatchlistId must not be null");
        }
    }

    record Virtual(VirtualWatchlistKind kind) implements WatchlistTarget {
        public Virtual {
            Objects.requireNonNull(kind, "VirtualWatchlistKind must not be null");
        }
    }

    record Dynamic(LiveWatchlistOperator operator, List<WatchlistTarget> sources) implements WatchlistTarget {
        public Dynamic {
            Objects.requireNonNull(operator, "LiveWatchlistOperator must not be null");
            Objects.requireNonNull(sources, "sources must not be null");
            if (sources.isEmpty()) {
                throw new IllegalArgumentException("Dynamic WatchlistTarget requires at least one source");
            }
            for (WatchlistTarget source : sources) {
                Objects.requireNonNull(source, "Dynamic WatchlistTarget source must not be null");
                if (source instanceof Dynamic) {
                    throw new IllegalArgumentException("Nested dynamic WatchlistTargets are not supported");
                }
            }
            sources = List.copyOf(sources);
        }
    }

    record Empty() implements WatchlistTarget {
    }

    static WatchlistTarget parse(String raw) {
        Objects.requireNonNull(raw, "Watchlist target must not be null");
        Optional<VirtualWatchlistKind> virtualKind = VirtualWatchlistKind.tryParse(raw);
        if (virtualKind.isPresent()) {
            return new Virtual(virtualKind.get());
        }
        return new Persisted(WatchlistId.fromString(raw));
    }
}
