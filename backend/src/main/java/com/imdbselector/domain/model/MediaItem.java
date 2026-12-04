package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public record MediaItem(
        MediaId id,
        ImdbId imdbId,
        Long tmdbId,
        String title,
        String originalTitle,
        String director,
        ReleaseYear releaseYear,
        Rating imdbRating,
        Integer imdbVotes,
        Rating tmdbRating,
        Integer tmdbVotes,
        Integer rtCriticScore,
        Integer metacriticScore,
        Integer runtimeMinutes,
        MediaType mediaType,
        String posterPath,
        String originalLanguage,
        String originCountry,
        String rated,
        String overview,
        String imdbUrl,
        Set<Genre> genres,
        MetadataSource source,
        Instant omdbEnrichedAt,
        BigDecimal appRating,
        int appRatingCount,
        String backdropPath,
        String tagline,
        YoutubeTrailerKey trailer,
        BigDecimal popularity,
        SeriesRun seriesRun,
        String awardsText,
        FranchisePlacement franchise,
        Instant tmdbEnrichedAt,
        Instant tmdbExpiresAt
) {
    public static final int MAX_TITLE_LENGTH = 512;
    public static final int MAX_DIRECTOR_LENGTH = 1000;
    public static final int MAX_RUNTIME_MINUTES = 5_000;
    public static final int MAX_VOTES = 100_000_000;
    public static final int MAX_POSTER_PATH_LENGTH = 128;
    public static final int MAX_LANGUAGE_LENGTH = 16;
    public static final int MAX_ORIGIN_COUNTRY_LENGTH = 128;
    public static final int MAX_RATED_LENGTH = 32;
    public static final int MAX_OVERVIEW_LENGTH = 10_000;
    public static final int MAX_BACKDROP_PATH_LENGTH = CatalogText.MAX_PATH_LENGTH;
    public static final int MAX_TAGLINE_LENGTH = 500;
    public static final int MAX_AWARDS_LENGTH = 500;

    public MediaItem {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(mediaType, "mediaType must not be null");
        if (tmdbId != null && tmdbId <= 0) {
            throw new IllegalArgumentException("tmdbId must be positive");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title must not be blank");
        }
        title = title.trim();
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new IllegalArgumentException("title exceeds max length " + MAX_TITLE_LENGTH);
        }
        originalTitle = trimOrNull(originalTitle, MAX_TITLE_LENGTH, "originalTitle");
        director = director == null ? "" : director.trim();
        if (director.length() > MAX_DIRECTOR_LENGTH) {
            throw new IllegalArgumentException("director exceeds max length " + MAX_DIRECTOR_LENGTH);
        }
        validateRange(runtimeMinutes, 0, MAX_RUNTIME_MINUTES, "runtimeMinutes");
        validateRange(imdbVotes, 0, MAX_VOTES, "imdbVotes");
        validateRange(tmdbVotes, 0, MAX_VOTES, "tmdbVotes");
        validateRange(rtCriticScore, 0, 100, "rtCriticScore");
        validateRange(metacriticScore, 0, 100, "metacriticScore");
        posterPath = trimOrNull(posterPath, MAX_POSTER_PATH_LENGTH, "posterPath");
        originalLanguage = trimOrNull(originalLanguage, MAX_LANGUAGE_LENGTH, "originalLanguage");
        originCountry = trimOrNull(originCountry, MAX_ORIGIN_COUNTRY_LENGTH, "originCountry");
        rated = trimOrNull(rated, MAX_RATED_LENGTH, "rated");
        overview = trimOrNull(overview, MAX_OVERVIEW_LENGTH, "overview");
        imdbUrl = (imdbUrl == null || imdbUrl.isBlank())
                ? (imdbId != null ? "https://www.imdb.com/title/" + imdbId.value() + "/" : null)
                : validateImdbUrl(imdbUrl.trim());
        genres = (genres == null || genres.isEmpty())
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(genres));
        source = source == null ? MetadataSource.CSV : source;
        if (appRatingCount < 0) {
            throw new IllegalArgumentException("appRatingCount must not be negative");
        }
        if (appRatingCount == 0) {
            appRating = null;
        } else if (appRating != null) {
            appRating = appRating.setScale(2, RoundingMode.HALF_UP);
        }
        backdropPath = CatalogText.trimToNull(backdropPath, MAX_BACKDROP_PATH_LENGTH);
        tagline = CatalogText.trimToNull(tagline, MAX_TAGLINE_LENGTH);
        if (popularity != null && popularity.signum() < 0) {
            popularity = BigDecimal.ZERO;
        }
        awardsText = CatalogText.trimToNull(awardsText, MAX_AWARDS_LENGTH);
        if (tmdbExpiresAt != null && tmdbEnrichedAt != null && tmdbExpiresAt.isBefore(tmdbEnrichedAt)) {
            tmdbExpiresAt = tmdbEnrichedAt;
        }
    }

    public MediaItem(
            MediaId id,
            ImdbId imdbId,
            Long tmdbId,
            String title,
            String originalTitle,
            String director,
            ReleaseYear releaseYear,
            Rating imdbRating,
            Integer imdbVotes,
            Rating tmdbRating,
            Integer tmdbVotes,
            Integer rtCriticScore,
            Integer metacriticScore,
            Integer runtimeMinutes,
            MediaType mediaType,
            String posterPath,
            String originalLanguage,
            String originCountry,
            String rated,
            String overview,
            String imdbUrl,
            Set<Genre> genres,
            MetadataSource source,
            Instant omdbEnrichedAt,
            BigDecimal appRating,
            int appRatingCount
    ) {
        this(
                id,
                imdbId,
                tmdbId,
                title,
                originalTitle,
                director,
                releaseYear,
                imdbRating,
                imdbVotes,
                tmdbRating,
                tmdbVotes,
                rtCriticScore,
                metacriticScore,
                runtimeMinutes,
                mediaType,
                posterPath,
                originalLanguage,
                originCountry,
                rated,
                overview,
                imdbUrl,
                genres,
                source,
                omdbEnrichedAt,
                appRating,
                appRatingCount,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    public MediaItem(
            MediaId id,
            ImdbId imdbId,
            Long tmdbId,
            String title,
            String originalTitle,
            String director,
            ReleaseYear releaseYear,
            Rating imdbRating,
            Integer imdbVotes,
            Rating tmdbRating,
            Integer tmdbVotes,
            Integer rtCriticScore,
            Integer metacriticScore,
            Integer runtimeMinutes,
            MediaType mediaType,
            String posterPath,
            String originalLanguage,
            String originCountry,
            String rated,
            String overview,
            String imdbUrl,
            Set<Genre> genres,
            MetadataSource source,
            Instant omdbEnrichedAt
    ) {
        this(
                id,
                imdbId,
                tmdbId,
                title,
                originalTitle,
                director,
                releaseYear,
                imdbRating,
                imdbVotes,
                tmdbRating,
                tmdbVotes,
                rtCriticScore,
                metacriticScore,
                runtimeMinutes,
                mediaType,
                posterPath,
                originalLanguage,
                originCountry,
                rated,
                overview,
                imdbUrl,
                genres,
                source,
                omdbEnrichedAt,
                null,
                0
        );
    }

    public MediaItem(
            MediaId id,
            ImdbId imdbId,
            Long tmdbId,
            String title,
            String originalTitle,
            String director,
            ReleaseYear releaseYear,
            Rating imdbRating,
            Integer imdbVotes,
            Rating tmdbRating,
            Integer tmdbVotes,
            Integer rtCriticScore,
            Integer metacriticScore,
            Integer runtimeMinutes,
            MediaType mediaType,
            String posterPath,
            String originalLanguage,
            String overview,
            String imdbUrl,
            Set<Genre> genres,
            MetadataSource source,
            Instant omdbEnrichedAt
    ) {
        this(
                id,
                imdbId,
                tmdbId,
                title,
                originalTitle,
                director,
                releaseYear,
                imdbRating,
                imdbVotes,
                tmdbRating,
                tmdbVotes,
                rtCriticScore,
                metacriticScore,
                runtimeMinutes,
                mediaType,
                posterPath,
                originalLanguage,
                null,
                null,
                overview,
                imdbUrl,
                genres,
                source,
                omdbEnrichedAt
        );
    }

    public MediaItem(
            MediaId id,
            ImdbId imdbId,
            String title,
            String originalTitle,
            String director,
            ReleaseYear releaseYear,
            Rating rating,
            Integer runtimeMinutes,
            Integer numVotes,
            MediaType mediaType,
            String imdbUrl,
            Set<Genre> genres,
            MetadataSource source
    ) {
        this(
                id,
                imdbId,
                null,
                title,
                originalTitle,
                director,
                releaseYear,
                rating,
                numVotes,
                null,
                null,
                null,
                null,
                runtimeMinutes,
                mediaType,
                null,
                null,
                null,
                imdbUrl,
                genres,
                source,
                null
        );
    }

    public MediaItem(
            MediaId id,
            ImdbId imdbId,
            String title,
            String director,
            ReleaseYear releaseYear,
            Rating rating,
            MediaType mediaType,
            String imdbUrl,
            Set<Genre> genres,
            MetadataSource source
    ) {
        this(
                id,
                imdbId,
                title,
                null,
                director,
                releaseYear,
                rating,
                null,
                null,
                mediaType,
                imdbUrl,
                genres,
                source
        );
    }

    public Rating rating() {
        return rating(ScoreSourcePreference.OMDB);
    }

    public Rating rating(ScoreSourcePreference preference) {
        if (preference == ScoreSourcePreference.ANDROLLING) {
            if (appRatingCount > 0 && appRating != null) {
                return new Rating(appRating);
            }
            return tmdbRating != null ? tmdbRating : imdbRating;
        }
        if (preference == ScoreSourcePreference.TMDB) {
            return tmdbRating != null ? tmdbRating : imdbRating;
        }
        return imdbRating != null ? imdbRating : tmdbRating;
    }

    public Integer numVotes() {
        return numVotes(ScoreSourcePreference.OMDB);
    }

    public Integer numVotes(ScoreSourcePreference preference) {
        if (preference == ScoreSourcePreference.ANDROLLING) {
            if (appRatingCount > 0) {
                return appRatingCount;
            }
            return tmdbVotes != null ? tmdbVotes : imdbVotes;
        }
        if (preference == ScoreSourcePreference.TMDB) {
            return tmdbVotes != null ? tmdbVotes : imdbVotes;
        }
        return imdbVotes != null ? imdbVotes : tmdbVotes;
    }

    public boolean matches(FilterCriteria criteria) {
        return matches(criteria, false, ScoreSourcePreference.OMDB);
    }

    public boolean matches(FilterCriteria criteria, boolean seen) {
        return matches(criteria, seen, ScoreSourcePreference.OMDB);
    }

    public boolean matches(FilterCriteria criteria, boolean seen, ScoreSourcePreference preference) {
        return matches(criteria, seen, false, preference);
    }

    public boolean matches(FilterCriteria criteria, boolean seen, boolean inProgress, ScoreSourcePreference preference) {
        return matches(criteria, seen, inProgress, false, preference);
    }

    public boolean matches(
            FilterCriteria criteria,
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference preference
    ) {
        FilterCriteria effective = criteria == null ? FilterCriteria.unfiltered() : criteria;
        ScoreSourcePreference effectivePreference = preference == null ? ScoreSourcePreference.OMDB : preference;
        return matchesRating(effective, effectivePreference)
                && matchesYear(effective)
                && matchesRuntime(effective)
                && matchesVotes(effective, effectivePreference)
                && matchesGenres(effective)
                && matchesMediaTypes(effective)
                && matchesKeywords(effective)
                && matchesQuickSearch(effective)
                && matchesStarted(effective, inProgress)
                && matchesQuery(effective, seen, inProgress, rated, effectivePreference);
    }

    private boolean matchesRating(FilterCriteria criteria, ScoreSourcePreference preference) {
        if (criteria.minRating() == null && criteria.maxRating() == null) {
            return true;
        }
        Rating effectiveRating = rating(preference);
        if (effectiveRating == null) {
            return false;
        }
        if (criteria.minRating() != null && effectiveRating.compareTo(criteria.minRating()) < 0) {
            return false;
        }
        return criteria.maxRating() == null || effectiveRating.compareTo(criteria.maxRating()) <= 0;
    }

    private boolean matchesYear(FilterCriteria criteria) {
        if (criteria.minYear() == null && criteria.maxYear() == null) {
            return true;
        }
        if (releaseYear == null) {
            return false;
        }
        if (criteria.minYear() != null && releaseYear.compareTo(criteria.minYear()) < 0) {
            return false;
        }
        return criteria.maxYear() == null || releaseYear.compareTo(criteria.maxYear()) <= 0;
    }

    private boolean matchesRuntime(FilterCriteria criteria) {
        if (criteria.minRuntime() == null && criteria.maxRuntime() == null) {
            return true;
        }
        if (runtimeMinutes == null) {
            return false;
        }
        if (criteria.minRuntime() != null && runtimeMinutes < criteria.minRuntime()) {
            return false;
        }
        return criteria.maxRuntime() == null || runtimeMinutes <= criteria.maxRuntime();
    }

    private boolean matchesVotes(FilterCriteria criteria, ScoreSourcePreference preference) {
        if (criteria.minVotes() == null && criteria.maxVotes() == null) {
            return true;
        }
        Integer effectiveVotes = numVotes(preference);
        if (effectiveVotes == null) {
            return false;
        }
        if (criteria.minVotes() != null && effectiveVotes < criteria.minVotes()) {
            return false;
        }
        return criteria.maxVotes() == null || effectiveVotes <= criteria.maxVotes();
    }

    private boolean matchesGenres(FilterCriteria criteria) {
        return criteria.genres().isEmpty() || genres.stream().anyMatch(criteria.genres()::contains);
    }

    private boolean matchesMediaTypes(FilterCriteria criteria) {
        return criteria.mediaTypes().isEmpty() || criteria.mediaTypes().contains(mediaType);
    }

    private boolean matchesKeywords(FilterCriteria criteria) {
        if (criteria.keywords().isEmpty()) {
            return true;
        }
        return criteria.keywords().stream()
                .map(k -> k.toLowerCase(Locale.ROOT))
                .anyMatch(this::containsLowerNeedle);
    }

    private boolean matchesQuickSearch(FilterCriteria criteria) {
        if (criteria.quickSearch() == null || criteria.quickSearch().isBlank()) {
            return true;
        }
        return containsLowerNeedle(criteria.quickSearch().toLowerCase(Locale.ROOT));
    }

    private boolean containsLowerNeedle(String needleLower) {
        return title.toLowerCase(Locale.ROOT).contains(needleLower)
                || (originalTitle != null && originalTitle.toLowerCase(Locale.ROOT).contains(needleLower))
                || director.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private boolean matchesStarted(FilterCriteria criteria, boolean inProgress) {
        return !criteria.startedOnly() || inProgress;
    }

    private boolean matchesQuery(
            FilterCriteria criteria,
            boolean seen,
            boolean inProgress,
            boolean rated,
            ScoreSourcePreference preference
    ) {
        return criteria.compiledQuery() == null
                || criteria.compiledQuery().evaluate(this, seen, inProgress, rated, preference);
    }

    private static String trimOrNull(String raw, int maxLength, String fieldName) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " exceeds max length " + maxLength);
        }
        return trimmed;
    }

    private static void validateRange(Integer value, int min, int max, String fieldName) {
        if (value != null && (value < min || value > max)) {
            throw new IllegalArgumentException(fieldName + " must be between " + min + " and " + max);
        }
    }

    private static String validateImdbUrl(String candidate) {
        URI parsed = URI.create(candidate);
        String scheme = parsed.getScheme();
        String host = parsed.getHost();
        if (scheme == null || (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http"))) {
            throw new IllegalArgumentException("imdbUrl must use http or https scheme");
        }
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("imdbUrl must include a valid host");
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (!lowerHost.equals("imdb.com") && !lowerHost.endsWith(".imdb.com")) {
            throw new IllegalArgumentException("imdbUrl host must be an imdb.com domain");
        }
        return candidate;
    }
}
