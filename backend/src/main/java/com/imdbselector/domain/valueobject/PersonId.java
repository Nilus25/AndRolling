package com.imdbselector.domain.valueobject;

import java.util.Objects;
import java.util.UUID;

public record PersonId(UUID value) {
    public PersonId {
        Objects.requireNonNull(value, "PersonId must not be null");
    }

    public static PersonId random() {
        return new PersonId(UUID.randomUUID());
    }
}
