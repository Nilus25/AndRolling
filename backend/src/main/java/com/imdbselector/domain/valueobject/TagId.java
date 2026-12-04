package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.UUID;

public record TagId(UUID value) {
    public TagId {
        Objects.requireNonNull(value, "TagId must not be null");
    }

    public static TagId random() {
        return new TagId(UUID.randomUUID());
    }
}
