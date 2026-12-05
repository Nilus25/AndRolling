package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MediaItemResponse(
        UUID id,
        String imdbId,
        Long tmdbId,
        String title,
        String originalTitle,
        String director,
        Integer releaseYear,
        BigDecimal rating,
        Integer runtimeMinutes,
        Integer numVotes,
        BigDecimal imdbRating,
        Integer imdbVotes,
        BigDecimal tmdbRating,
        Integer tmdbVotes,
        Integer rtCriticScore,
        Integer metacriticScore,
        BigDecimal appRating,
        Integer appRatingCount,
        BigDecimal userRating,
        LocalDate lastWatchedAt,
        String posterPath,
        String backdropPath,
        String originalLanguage,
        String originCountry,
        String rated,
        String overview,
        String mediaType,
        String imdbUrl,
        List<String> genres
) {
    public static MediaItemResponse from(MediaItem item) {
        return from(item, ScoreSourcePreference.OMDB, null, null);
    }

    public static MediaItemResponse from(MediaItem item, ScoreSourcePreference preference) {
        return from(item, preference, null, null);
    }

    public static MediaItemResponse from(
            MediaItem item,
            ScoreSourcePreference preference,
            BigDecimal userRating,
            LocalDate lastWatchedAt
    ) {
        ScoreSourcePreference effectivePreference = preference == null ? ScoreSourcePreference.OMDB : preference;
        Rating effectiveRating = item.rating(effectivePreference);
        return new MediaItemResponse(
                item.id().value(),
                item.imdbId() == null ? null : item.imdbId().value(),
                item.tmdbId(),
                item.title(),
                item.originalTitle(),
                item.director(),
                item.releaseYear() == null ? null : item.releaseYear().value(),
                effectiveRating == null ? null : effectiveRating.value(),
                item.runtimeMinutes(),
                item.numVotes(effectivePreference),
                item.imdbRating() == null ? null : item.imdbRating().value(),
                item.imdbVotes(),
                item.tmdbRating() == null ? null : item.tmdbRating().value(),
                item.tmdbVotes(),
                item.rtCriticScore(),
                item.metacriticScore(),
                item.appRating(),
                item.appRatingCount(),
                userRating,
                lastWatchedAt,
                item.posterPath(),
                item.backdropPath(),
                item.originalLanguage(),
                item.originCountry(),
                item.rated(),
                item.overview(),
                item.mediaType().label(),
                item.imdbUrl(),
                item.genres().stream().map(Genre::label).sorted().toList()
        );
    }
}
