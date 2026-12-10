package com.imdbselector.domain.valueobject;

public enum WatchlistOperationMode {
    COPY,
    UNION,
    INTERSECTION,
    DIFFERENCE,
    FILTER_SLICE;

    public boolean requiresSecondSource() {
        return this == UNION || this == INTERSECTION || this == DIFFERENCE;
    }
}
