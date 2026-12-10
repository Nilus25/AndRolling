package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.MediaItem;

import java.util.Objects;

public record TitleRef(
        ImdbId imdbId,
        Long tmdbId,
        MediaType mediaType,
        String title,
        Integer year
) {
    public TitleRef {
        if (tmdbId != null && tmdbId <= 0) {
            throw new IllegalArgumentException("tmdbId must be positive: " + tmdbId);
        }
        title = title == null || title.isBlank() ? null : title.trim();
        if (year != null && (year < 1800 || year > 2200)) {
            year = null;
        }
    }

    public boolean hasIdentifier() {
        return imdbId != null || tmdbId != null;
    }

    public static TitleRef from(MediaItem item) {
        Objects.requireNonNull(item, "item must not be null");
        return new TitleRef(
                item.imdbId(),
                item.tmdbId(),
                item.mediaType(),
                item.title(),
                item.releaseYear() == null ? null : item.releaseYear().value()
        );
    }
}
