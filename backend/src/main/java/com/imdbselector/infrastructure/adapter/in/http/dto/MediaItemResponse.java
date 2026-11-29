package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;

import java.math.BigDecimal;
import java.util.List;

public record MediaItemResponse(
        String imdbId,
        String title,
        String originalTitle,
        String director,
        Integer releaseYear,
        BigDecimal rating,
        Integer runtimeMinutes,
        Integer numVotes,
        String mediaType,
        String imdbUrl,
        List<String> genres
) {
    public static MediaItemResponse from(MediaItem item) {
        return new MediaItemResponse(
                item.imdbId().value(),
                item.title(),
                item.originalTitle(),
                item.director(),
                item.releaseYear() == null ? null : item.releaseYear().value(),
                item.rating() == null ? null : item.rating().value(),
                item.runtimeMinutes(),
                item.numVotes(),
                item.mediaType().label(),
                item.imdbUrl(),
                item.genres().stream().map(Genre::label).sorted().toList()
        );
    }
}
