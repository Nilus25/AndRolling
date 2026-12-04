package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.UUID;

public record StudioId(UUID value) {
    public StudioId {
        Objects.requireNonNull(value, "StudioId must not be null");
    }

    public static StudioId random() {
        return new StudioId(UUID.randomUUID());
    }
}
