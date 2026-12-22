package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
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
    public static final Set<String> COMMON_CERTIFICATIONS = Set.of(
            "G", "PG", "PG-13", "R", "NC-17",
            "TV-Y", "TV-Y7", "TV-G", "TV-PG", "TV-14", "TV-MA"
    );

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

    public static Builder builder(MediaId id, String title, MediaType mediaType) {
        return new Builder(id, title, mediaType);
    }

    public Rating rating() {
        return rating(ScoreSourcePreference.OMDB);
    }

    public Rating rating(ScoreSourcePreference preference) {
        ScoreSourcePreference effective = preference == null ? ScoreSourcePreference.OMDB : preference;
        return effective.resolveRating(this);
    }

    public Integer numVotes() {
        return numVotes(ScoreSourcePreference.OMDB);
    }

    public Integer numVotes(ScoreSourcePreference preference) {
        ScoreSourcePreference effective = preference == null ? ScoreSourcePreference.OMDB : preference;
        return effective.resolveVotes(this);
    }

    public boolean matches(FilterCriteria criteria, MediaEvaluationContext context) {
        FilterCriteria effective = criteria == null ? FilterCriteria.unfiltered() : criteria;
        MediaEvaluationContext effectiveContext = context == null ? MediaEvaluationContext.anonymous() : context;
        if (effective.excludeSeen() && effectiveContext.seen()) {
            return false;
        }
        ScoreSourcePreference effectivePreference = effectiveContext.scorePreference();
        MediaFilterSignals effectiveSignals = effectiveContext.signals();
        return matchesRating(effective, effectivePreference)
                && matchesYear(effective)
                && matchesRuntime(effective)
                && matchesVotes(effective, effectivePreference)
                && matchesGenres(effective)
                && matchesMediaTypes(effective)
                && matchesOriginCountries(effective)
                && matchesCertifications(effective)
                && matchesOriginalLanguages(effective)
                && matchesSeasons(effective)
                && matchesSeriesStatuses(effective)
                && matchesSequels(effective, effectiveSignals)
                && matchesSubscriptions(effective, effectiveSignals)
                && matchesKeywords(effective, effectiveSignals)
                && matchesQuickSearch(effective, effectiveSignals)
                && matchesStarted(effective, effectiveContext.inProgress())
                && matchesIncludedLists(effective, effectiveContext)
                && matchesExcludedLists(effective, effectiveContext)
                && matchesQuery(effective, effectiveContext);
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

    private boolean matchesKeywords(FilterCriteria criteria, MediaFilterSignals signals) {
        if (criteria.keywords().isEmpty()) {
            return true;
        }
        return criteria.keywords().stream()
                .map(k -> k.toLowerCase(Locale.ROOT))
                .anyMatch(needle -> containsLowerNeedle(needle, signals));
    }

    private boolean matchesQuickSearch(FilterCriteria criteria, MediaFilterSignals signals) {
        if (criteria.quickSearch() == null || criteria.quickSearch().isBlank()) {
            return true;
        }
        return containsLowerNeedle(criteria.quickSearch().toLowerCase(Locale.ROOT), signals);
    }

    private boolean containsLowerNeedle(String needleLower, MediaFilterSignals signals) {
        return title.toLowerCase(Locale.ROOT).contains(needleLower)
                || (originalTitle != null && originalTitle.toLowerCase(Locale.ROOT).contains(needleLower))
                || director.toLowerCase(Locale.ROOT).contains(needleLower)
                || (tagline != null && tagline.toLowerCase(Locale.ROOT).contains(needleLower))
                || (awardsText != null && awardsText.toLowerCase(Locale.ROOT).contains(needleLower))
                || signals.matchesUnifiedKeyword(needleLower);
    }

    private boolean matchesOriginCountries(FilterCriteria criteria) {
        if (criteria.originCountries().isEmpty()) {
            return true;
        }
        if (originCountry == null || originCountry.isBlank()) {
            return false;
        }
        for (String token : originCountry.split(",")) {
            if (criteria.originCountries().contains(token.trim().toUpperCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesCertifications(FilterCriteria criteria) {
        if (criteria.certifications().isEmpty()) {
            return true;
        }
        boolean isUnrated = rated == null || rated.isBlank() || "unrated".equalsIgnoreCase(rated) || "n/a".equalsIgnoreCase(rated);
        for (String target : criteria.certifications()) {
            if ("Unrated".equalsIgnoreCase(target) && isUnrated) {
                return true;
            }
            if ("Other".equalsIgnoreCase(target) && !isUnrated && !isCommonCertification(rated)) {
                return true;
            }
            if (!isUnrated && rated.equalsIgnoreCase(target)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isCommonCertification(String cert) {
        return COMMON_CERTIFICATIONS.contains(cert.trim().toUpperCase(Locale.ROOT));
    }

    private boolean matchesOriginalLanguages(FilterCriteria criteria) {
        if (criteria.originalLanguages().isEmpty()) {
            return true;
        }
        return originalLanguage != null
                && criteria.originalLanguages().contains(originalLanguage.trim().toLowerCase(Locale.ROOT));
    }

    private boolean matchesSeasons(FilterCriteria criteria) {
        if (criteria.minSeasons() == null && criteria.maxSeasons() == null) {
            return true;
        }
        if (seriesRun == null || seriesRun.seasons() == null) {
            return false;
        }
        int seasons = seriesRun.seasons();
        if (criteria.minSeasons() != null && seasons < criteria.minSeasons()) {
            return false;
        }
        return criteria.maxSeasons() == null || seasons <= criteria.maxSeasons();
    }

    private boolean matchesSeriesStatuses(FilterCriteria criteria) {
        if (criteria.seriesStatuses().isEmpty()) {
            return true;
        }
        return seriesRun != null
                && seriesRun.status() != null
                && criteria.seriesStatuses().contains(seriesRun.status().trim().toLowerCase(Locale.ROOT));
    }

    private boolean matchesSequels(FilterCriteria criteria, MediaFilterSignals signals) {
        if (!criteria.excludeSequels()) {
            return true;
        }
        return franchise == null || !franchise.isSequel() || signals.previousPartSeen();
    }

    private boolean matchesSubscriptions(FilterCriteria criteria, MediaFilterSignals signals) {
        if (!criteria.onlyOnMySubscriptions()) {
            return true;
        }
        return !signals.regionOffers().isEmpty();
    }

    private boolean matchesStarted(FilterCriteria criteria, boolean inProgress) {
        return !criteria.startedOnly() || inProgress;
    }

    private boolean matchesIncludedLists(FilterCriteria criteria, MediaEvaluationContext context) {
        if (criteria.includeLists().isEmpty()) {
            return true;
        }
        for (String ref : criteria.includeLists()) {
            if (context.isInResolvedList(ref, id)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesExcludedLists(FilterCriteria criteria, MediaEvaluationContext context) {
        if (criteria.excludeLists().isEmpty()) {
            return true;
        }
        for (String ref : criteria.excludeLists()) {
            if (context.isInResolvedList(ref, id)) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesQuery(FilterCriteria criteria, MediaEvaluationContext context) {
        return criteria.compiledQuery() == null
                || criteria.compiledQuery().evaluate(this, context);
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

    public static final class Builder {
        private final MediaId id;
        private final String title;
        private final MediaType mediaType;
        private ImdbId imdbId;
        private Long tmdbId;
        private String originalTitle;
        private String director;
        private ReleaseYear releaseYear;
        private Rating imdbRating;
        private Integer imdbVotes;
        private Rating tmdbRating;
        private Integer tmdbVotes;
        private Integer rtCriticScore;
        private Integer metacriticScore;
        private Integer runtimeMinutes;
        private String posterPath;
        private String originalLanguage;
        private String originCountry;
        private String rated;
        private String overview;
        private String imdbUrl;
        private Set<Genre> genres = Set.of();
        private MetadataSource source = MetadataSource.CSV;
        private Instant omdbEnrichedAt;
        private BigDecimal appRating;
        private int appRatingCount;
        private String backdropPath;
        private String tagline;
        private YoutubeTrailerKey trailer;
        private BigDecimal popularity;
        private SeriesRun seriesRun;
        private String awardsText;
        private FranchisePlacement franchise;
        private Instant tmdbEnrichedAt;
        private Instant tmdbExpiresAt;

        private Builder(MediaId id, String title, MediaType mediaType) {
            this.id = id;
            this.title = title;
            this.mediaType = mediaType;
        }

        public Builder imdbId(ImdbId imdbId) { this.imdbId = imdbId; return this; }
        public Builder tmdbId(Long tmdbId) { this.tmdbId = tmdbId; return this; }
        public Builder originalTitle(String originalTitle) { this.originalTitle = originalTitle; return this; }
        public Builder director(String director) { this.director = director; return this; }
        public Builder releaseYear(ReleaseYear releaseYear) { this.releaseYear = releaseYear; return this; }
        public Builder imdbRating(Rating imdbRating) { this.imdbRating = imdbRating; return this; }
        public Builder imdbVotes(Integer imdbVotes) { this.imdbVotes = imdbVotes; return this; }
        public Builder tmdbRating(Rating tmdbRating) { this.tmdbRating = tmdbRating; return this; }
        public Builder tmdbVotes(Integer tmdbVotes) { this.tmdbVotes = tmdbVotes; return this; }
        public Builder rtCriticScore(Integer rtCriticScore) { this.rtCriticScore = rtCriticScore; return this; }
        public Builder metacriticScore(Integer metacriticScore) { this.metacriticScore = metacriticScore; return this; }
        public Builder runtimeMinutes(Integer runtimeMinutes) { this.runtimeMinutes = runtimeMinutes; return this; }
        public Builder posterPath(String posterPath) { this.posterPath = posterPath; return this; }
        public Builder originalLanguage(String originalLanguage) { this.originalLanguage = originalLanguage; return this; }
        public Builder originCountry(String originCountry) { this.originCountry = originCountry; return this; }
        public Builder rated(String rated) { this.rated = rated; return this; }
        public Builder overview(String overview) { this.overview = overview; return this; }
        public Builder imdbUrl(String imdbUrl) { this.imdbUrl = imdbUrl; return this; }
        public Builder genres(Set<Genre> genres) { this.genres = genres; return this; }
        public Builder source(MetadataSource source) { this.source = source; return this; }
        public Builder omdbEnrichedAt(Instant omdbEnrichedAt) { this.omdbEnrichedAt = omdbEnrichedAt; return this; }
        public Builder appRating(BigDecimal appRating) { this.appRating = appRating; return this; }
        public Builder appRatingCount(int appRatingCount) { this.appRatingCount = appRatingCount; return this; }
        public Builder backdropPath(String backdropPath) { this.backdropPath = backdropPath; return this; }
        public Builder tagline(String tagline) { this.tagline = tagline; return this; }
        public Builder trailer(YoutubeTrailerKey trailer) { this.trailer = trailer; return this; }
        public Builder popularity(BigDecimal popularity) { this.popularity = popularity; return this; }
        public Builder seriesRun(SeriesRun seriesRun) { this.seriesRun = seriesRun; return this; }
        public Builder awardsText(String awardsText) { this.awardsText = awardsText; return this; }
        public Builder franchise(FranchisePlacement franchise) { this.franchise = franchise; return this; }
        public Builder tmdbEnrichedAt(Instant tmdbEnrichedAt) { this.tmdbEnrichedAt = tmdbEnrichedAt; return this; }
        public Builder tmdbExpiresAt(Instant tmdbExpiresAt) { this.tmdbExpiresAt = tmdbExpiresAt; return this; }

        public MediaItem build() {
            return new MediaItem(
                    id, imdbId, tmdbId, title, originalTitle, director, releaseYear,
                    imdbRating, imdbVotes, tmdbRating, tmdbVotes, rtCriticScore, metacriticScore,
                    runtimeMinutes, mediaType, posterPath, originalLanguage, originCountry, rated,
                    overview, imdbUrl, genres, source, omdbEnrichedAt, appRating, appRatingCount,
                    backdropPath, tagline, trailer, popularity, seriesRun, awardsText, franchise,
                    tmdbEnrichedAt, tmdbExpiresAt
            );
        }
    }
}
