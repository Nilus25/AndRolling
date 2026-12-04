package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record WatchlistTag(TagSlug slug, String label) {
    public WatchlistTag {
        Objects.requireNonNull(slug, "slug must not be null");
        Objects.requireNonNull(label, "label must not be null");
        label = label.trim();
        if (label.isEmpty()) {
            throw new IllegalArgumentException("Tag label must not be blank");
        }
    }
}
