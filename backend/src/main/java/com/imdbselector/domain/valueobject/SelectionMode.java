package com.imdbselector.domain.valueobject;

import java.util.Set;

public sealed interface SelectionMode permits SelectionMode.Random, SelectionMode.NotSeen {

    record Random() implements SelectionMode {
    }

    record NotSeen(Set<MediaId> seenMediaIds) implements SelectionMode {
        public NotSeen {
            seenMediaIds = seenMediaIds == null ? Set.of() : Set.copyOf(seenMediaIds);
        }
    }
}
