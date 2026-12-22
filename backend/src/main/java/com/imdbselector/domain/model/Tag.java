package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public record Tag(
        TagId id,
        TagSlug slug,
        String label,
        TagOrigin origin,
        Long tmdbKeywordId,
        boolean curated,
        boolean blocked
) {
    public static final int MAX_LABEL_LENGTH = 64;
    public static final int MIN_USER_LABEL_LENGTH = 2;
    public static final int MAX_USER_LABEL_LENGTH = 40;

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}]");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_SLUG_CHARS = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_HYPHENS = Pattern.compile("^-+|-+$");

    public Tag(
            TagId id,
            TagSlug slug,
            String label,
            TagOrigin origin,
            Long tmdbKeywordId
    ) {
        this(id, slug, label, origin, tmdbKeywordId, false, false);
    }

    public Tag(
            TagId id,
            TagSlug slug,
            String label,
            TagOrigin origin,
            Long tmdbKeywordId,
            boolean curated
    ) {
        this(id, slug, label, origin, tmdbKeywordId, curated, false);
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
        return new Tag(TagId.random(), slug, label, TagOrigin.SYSTEM, tmdbKeywordId, false, false);
    }

    public static Tag curatedSystem(TagSlug slug, String label) {
        return new Tag(TagId.random(), slug, label, TagOrigin.SYSTEM, null, true, false);
    }

    public static Tag userCreated(TagSlug slug, String label) {
        return new Tag(TagId.random(), slug, label, TagOrigin.USER, null, false, false);
    }

    public static Tag userCreated(String rawLabel) {
        String normalized = normalizeUserLabel(rawLabel);
        return userCreated(slugFromLabel(normalized), normalized);
    }

    public static String normalizeUserLabel(String rawLabel) {
        if (rawLabel == null) {
            throw new IllegalArgumentException("Tag label must not be blank");
        }
        String stripped = CONTROL_CHARS.matcher(rawLabel).replaceAll(" ");
        String collapsed = MULTI_WHITESPACE.matcher(stripped).replaceAll(" ").trim();
        if (collapsed.length() < MIN_USER_LABEL_LENGTH) {
            throw new IllegalArgumentException(
                    "Tag label must be at least " + MIN_USER_LABEL_LENGTH + " characters");
        }
        if (collapsed.length() > MAX_USER_LABEL_LENGTH) {
            throw new IllegalArgumentException(
                    "Tag label must be at most " + MAX_USER_LABEL_LENGTH + " characters");
        }
        int alnumCount = 0;
        for (int i = 0; i < collapsed.length(); i++) {
            if (Character.isLetterOrDigit(collapsed.charAt(i))) {
                alnumCount++;
            }
        }
        if (alnumCount < MIN_USER_LABEL_LENGTH) {
            throw new IllegalArgumentException(
                    "Tag label must contain at least " + MIN_USER_LABEL_LENGTH + " letters or digits");
        }
        return collapsed;
    }

    public static TagSlug slugFromLabel(String rawLabel) {
        if (rawLabel == null || rawLabel.isBlank()) {
            throw new IllegalArgumentException("Tag label must not be blank");
        }
        String decomposed = Normalizer.normalize(rawLabel, Normalizer.Form.NFD);
        String asciiFolded = COMBINING_MARKS.matcher(decomposed).replaceAll("");
        String slugRaw = NON_SLUG_CHARS.matcher(asciiFolded.toLowerCase(Locale.ROOT)).replaceAll("-");
        slugRaw = EDGE_HYPHENS.matcher(slugRaw).replaceAll("");
        if (slugRaw.isEmpty()) {
            throw new IllegalArgumentException("Tag label must contain alphanumeric characters");
        }
        if (slugRaw.length() > TagSlug.MAX_LENGTH) {
            slugRaw = EDGE_HYPHENS.matcher(slugRaw.substring(0, TagSlug.MAX_LENGTH)).replaceAll("");
        }
        if (slugRaw.isEmpty()) {
            throw new IllegalArgumentException("Tag label must contain alphanumeric characters");
        }
        return TagSlug.of(slugRaw);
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
