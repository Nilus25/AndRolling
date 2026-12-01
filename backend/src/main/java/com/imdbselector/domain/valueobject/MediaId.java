package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.UUID;

public record MediaId(UUID value) {
    public MediaId {
        Objects.requireNonNull(value, "MediaId must not be null");
    }

    public static MediaId random() {
        return new MediaId(UUID.randomUUID());
    }

    public static MediaId fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("MediaId string must not be blank");
        }
        return new MediaId(UUID.fromString(raw.trim()));
    }
}
