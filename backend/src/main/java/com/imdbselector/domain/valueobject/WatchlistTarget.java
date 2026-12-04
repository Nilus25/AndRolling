package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.Optional;

public sealed interface WatchlistTarget permits WatchlistTarget.Persisted, WatchlistTarget.Virtual {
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

    static WatchlistTarget parse(String raw) {
        Objects.requireNonNull(raw, "Watchlist target must not be null");
        Optional<VirtualWatchlistKind> virtualKind = VirtualWatchlistKind.tryParse(raw);
        if (virtualKind.isPresent()) {
            return new Virtual(virtualKind.get());
        }
        return new Persisted(WatchlistId.fromString(raw));
    }
}
