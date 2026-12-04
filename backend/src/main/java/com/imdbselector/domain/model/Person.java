package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.PersonId;

import java.util.Objects;

public record Person(
        PersonId id,
        long tmdbPersonId,
        String name,
        String profilePath
) {
    public Person {
        Objects.requireNonNull(id, "PersonId must not be null");
        CatalogText.requirePositive(tmdbPersonId, "tmdbPersonId");
        name = CatalogText.requireText(name, CatalogText.MAX_NAME_LENGTH, "person name");
        profilePath = CatalogText.trimToNull(profilePath, CatalogText.MAX_PATH_LENGTH);
    }

    public static Person discovered(long tmdbPersonId, String name, String profilePath) {
        return new Person(PersonId.random(), tmdbPersonId, name, profilePath);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Person that)) {
            return false;
        }
        return this.tmdbPersonId == that.tmdbPersonId;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(tmdbPersonId);
    }
}
