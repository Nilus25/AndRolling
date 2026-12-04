package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record TagLink(TagSlug parentSlug, TagSlug childSlug) {
    public TagLink {
        Objects.requireNonNull(parentSlug, "parentSlug must not be null");
        Objects.requireNonNull(childSlug, "childSlug must not be null");
        if (parentSlug.equals(childSlug)) {
            throw new IllegalArgumentException("A tag cannot be its own parent");
        }
    }
}
