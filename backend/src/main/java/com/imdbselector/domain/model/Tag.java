package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;

import java.util.Objects;

public record Tag(
        TagId id,
        TagSlug slug,
        String label,
        TagOrigin origin,
        Long tmdbKeywordId,
        boolean curated
) {
    public static final int MAX_LABEL_LENGTH = 64;

    public Tag(
            TagId id,
            TagSlug slug,
            String label,
            TagOrigin origin,
            Long tmdbKeywordId
    ) {
        this(id, slug, label, origin, tmdbKeywordId, false);
    }

    public Tag {
        Objects.requireNonNull(id, "TagId must not be null");
        Objects.requireNonNull(slug, "TagSlug must not be null");
        label = CatalogText.requireText(label, MAX_LABEL_LENGTH, "tag label");
        Objects.requireNonNull(origin, "TagOrigin must not be null");
        if (tmdbKeywordId != null && tmdbKeywordId <= 0) {
            throw new IllegalArgumentException("tmdbKeywordId must be positive");
        }
        if (origin == TagOrigin.USER && tmdbKeywordId != null) {
            throw new IllegalArgumentException("User tags cannot have a tmdbKeywordId");
        }
    }

    public static Tag systemSeed(long tmdbKeywordId, TagSlug slug, String label) {
        CatalogText.requirePositive(tmdbKeywordId, "tmdbKeywordId");
        return new Tag(TagId.random(), slug, label, TagOrigin.SYSTEM, tmdbKeywordId, false);
    }

    public static Tag curatedSystem(TagSlug slug, String label) {
        return new Tag(TagId.random(), slug, label, TagOrigin.SYSTEM, null, true);
    }

    public static Tag userCreated(TagSlug slug, String label) {
        return new Tag(TagId.random(), slug, label, TagOrigin.USER, null, false);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Tag that)) {
            return false;
        }
        return this.slug.equals(that.slug);
    }

    @Override
    public int hashCode() {
        return slug.hashCode();
    }
}
