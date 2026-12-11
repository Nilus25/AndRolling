package com.imdbselector.infrastructure.adapter.out.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.OmdbEnrichment;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public final class OmdbCatalogClient {
    private static final Logger log = LoggerFactory.getLogger(OmdbCatalogClient.class);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String baseUrl;
    private final String apiKey;
    private final boolean enabled;
    private final int dailyBudget;
    private final AtomicInteger usedToday = new AtomicInteger(0);
    private volatile LocalDate budgetDate;

    public OmdbCatalogClient(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            Clock clock,
            String baseUrl,
            String apiKey,
            boolean enabled,
            int dailyBudget
    ) {
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.baseUrl = normalizeBaseUrl(baseUrl);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.enabled = enabled;
        this.dailyBudget = Math.max(0, dailyBudget);
        this.budgetDate = LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }

    public boolean isConfigured() {
        return enabled && !apiKey.isBlank() && dailyBudget > 0;
    }

    public boolean hasRemainingBudget() {
        if (!isConfigured()) {
            return false;
        }
        resetBudgetIfNewDay();
        return usedToday.get() < dailyBudget;
    }

    public Optional<MediaItem> enrichFromOmdb(MediaItem existing) {
        return enrichOmdb(existing).map(OmdbEnrichment::item);
    }

    public Optional<OmdbEnrichment> enrichOmdb(MediaItem existing) {
        Objects.requireNonNull(existing, "existing must not be null");
        if (existing.imdbId() == null || !tryConsumeBudget()) {
            return Optional.empty();
        }
        try {
            HttpResponse<String> response = fetchByImdbId(existing.imdbId());
            if (response.statusCode() == 429 || response.statusCode() < 200 || response.statusCode() >= 300) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(response.body());
            if (!"True".equalsIgnoreCase(root.path("Response").asText(""))) {
                return Optional.empty();
            }

            Rating imdbRating = parseImdbRating(textOrNull(root, "imdbRating"));
            Integer imdbVotes = parseImdbVotes(textOrNull(root, "imdbVotes"));
            Integer rtScore = parseRottenTomatoesScore(root.path("Ratings"));
            Integer metacriticScore = parseMetacriticScore(root);
            String rated = parseRated(textOrNull(root, "Rated"));
            String awards = parseAwards(textOrNull(root, "Awards"));

            Set<Genre> omdbGenres = parseGenres(textOrNull(root, "Genre"));
            MediaType updatedType = existing.mediaType();
            if (updatedType == MediaType.MOVIE && omdbGenres.contains(Genre.SHORT)) {
                updatedType = MediaType.SHORT;
            }
            Set<Genre> mergedGenres = existing.genres().isEmpty() ? omdbGenres : existing.genres();
            MetadataSource mergedSource = existing.tmdbId() != null
                    ? MetadataSource.COMPOSITE
                    : MetadataSource.OMDB;

            MediaItem enriched = MediaItem.builder(existing.id(), existing.title(), updatedType)
                    .imdbId(existing.imdbId())
                    .tmdbId(existing.tmdbId())
                    .originalTitle(existing.originalTitle())
                    .director(existing.director())
                    .releaseYear(existing.releaseYear())
                    .imdbRating(imdbRating != null ? imdbRating : existing.imdbRating())
                    .imdbVotes(imdbVotes != null ? imdbVotes : existing.imdbVotes())
                    .tmdbRating(existing.tmdbRating())
                    .tmdbVotes(existing.tmdbVotes())
                    .rtCriticScore(rtScore != null ? rtScore : existing.rtCriticScore())
                    .metacriticScore(metacriticScore != null ? metacriticScore : existing.metacriticScore())
                    .runtimeMinutes(existing.runtimeMinutes())
                    .posterPath(existing.posterPath())
                    .originalLanguage(existing.originalLanguage())
                    .originCountry(existing.originCountry())
                    .rated(rated != null ? rated : existing.rated())
                    .overview(existing.overview())
                    .imdbUrl(existing.imdbUrl())
                    .genres(mergedGenres)
                    .source(mergedSource)
                    .omdbEnrichedAt(clock.instant())
                    .build();
            return Optional.of(new OmdbEnrichment(enriched, awards));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (IOException ex) {
            log.warn("OMDb enrich failed for {}: {}", existing.imdbId().value(), ex.getMessage());
            return Optional.empty();
        }
    }

    public LookupOutcome lookupByImdbId(ImdbId imdbId) {
        Objects.requireNonNull(imdbId, "imdbId must not be null");
        if (!isConfigured()) {
            return new LookupOutcome.Unavailable("OMDb is disabled or not configured");
        }
        if (!tryConsumeBudget()) {
            return new LookupOutcome.RateLimited();
        }
        try {
            HttpResponse<String> response = fetchByImdbId(imdbId);
            if (response.statusCode() == 429) {
                return new LookupOutcome.RateLimited();
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return new LookupOutcome.Unavailable("OMDb returned HTTP " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            if (!"True".equalsIgnoreCase(root.path("Response").asText(""))) {
                return new LookupOutcome.NotFound();
            }
            String rawType = textOrNull(root, "Type");
            Set<Genre> genres = parseGenres(textOrNull(root, "Genre"));
            MediaType mediaType = mapOmdbType(rawType, genres);
            if (mediaType == null) {
                return new LookupOutcome.UnsupportedMediaType(rawType == null ? "unknown" : rawType);
            }
            String title = textOrNull(root, "Title");
            if (title == null) {
                return new LookupOutcome.NotFound();
            }
            String director = textOrNull(root, "Director");
            if ("N/A".equalsIgnoreCase(director)) {
                director = "";
            }
            ReleaseYear releaseYear = parseYear(textOrNull(root, "Year"));
            Integer runtimeMinutes = parseRuntimeMinutes(textOrNull(root, "Runtime"));
            Rating imdbRating = parseImdbRating(textOrNull(root, "imdbRating"));
            Integer imdbVotes = parseImdbVotes(textOrNull(root, "imdbVotes"));
            Integer rtScore = parseRottenTomatoesScore(root.path("Ratings"));
            Integer metacriticScore = parseMetacriticScore(root);
            String rated = parseRated(textOrNull(root, "Rated"));
            String overview = textOrNull(root, "Plot");
            if ("N/A".equalsIgnoreCase(overview)) {
                overview = null;
            }

            MediaItem item = MediaItem.builder(MediaId.random(), trimToLength(title, MediaItem.MAX_TITLE_LENGTH), mediaType)
                    .imdbId(imdbId)
                    .director(trimToLength(director, MediaItem.MAX_DIRECTOR_LENGTH))
                    .releaseYear(releaseYear)
                    .imdbRating(imdbRating)
                    .imdbVotes(imdbVotes)
                    .rtCriticScore(rtScore)
                    .metacriticScore(metacriticScore)
                    .runtimeMinutes(runtimeMinutes)
                    .rated(rated)
                    .overview(trimToLength(overview, MediaItem.MAX_OVERVIEW_LENGTH))
                    .imdbUrl("https://www.imdb.com/title/" + imdbId.value() + "/")
                    .genres(genres)
                    .source(MetadataSource.OMDB)
                    .omdbEnrichedAt(clock.instant())
                    .build();
            return new LookupOutcome.Found(item);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new LookupOutcome.Unavailable("OMDb request interrupted");
        } catch (IOException ex) {
            log.warn("OMDb lookup failed for {}: {}", imdbId.value(), ex.getMessage());
            return new LookupOutcome.Unavailable("OMDb request failed");
        }
    }

    private HttpResponse<String> fetchByImdbId(ImdbId imdbId) throws IOException, InterruptedException {
        URI uri = URI.create(baseUrl + "/?i=" + imdbId.value() + "&apikey=" + apiKey);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private synchronized boolean tryConsumeBudget() {
        if (!isConfigured()) {
            return false;
        }
        resetBudgetIfNewDay();
        if (usedToday.get() >= dailyBudget) {
            return false;
        }
        usedToday.incrementAndGet();
        return true;
    }

    private synchronized void resetBudgetIfNewDay() {
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        if (!today.equals(budgetDate)) {
            budgetDate = today;
            usedToday.set(0);
        }
    }

    private static MediaType mapOmdbType(String rawType, Set<Genre> genres) {
        if (rawType == null) {
            return null;
        }
        return switch (rawType.trim().toLowerCase()) {
            case "movie" -> genres.contains(Genre.SHORT) ? MediaType.SHORT : MediaType.MOVIE;
            case "series" -> MediaType.TV_SERIES;
            default -> null;
        };
    }

    private static Set<Genre> parseGenres(String rawGenre) {
        if (rawGenre == null || "N/A".equalsIgnoreCase(rawGenre)) {
            return Set.of();
        }
        EnumSet<Genre> genres = EnumSet.noneOf(Genre.class);
        for (String part : rawGenre.split(",")) {
            Genre.tryFromLabel(part.trim()).ifPresent(genres::add);
        }
        return Set.copyOf(genres);
    }

    private static Rating parseImdbRating(String raw) {
        if (raw == null || "N/A".equalsIgnoreCase(raw)) {
            return null;
        }
        try {
            BigDecimal bd = new BigDecimal(raw.trim()).setScale(1, RoundingMode.HALF_UP);
            if (bd.compareTo(BigDecimal.ZERO) < 0 || bd.compareTo(BigDecimal.TEN) > 0) {
                return null;
            }
            return new Rating(bd);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer parseImdbVotes(String raw) {
        if (raw == null || "N/A".equalsIgnoreCase(raw)) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(raw.replace(",", "").trim());
            return parsed >= 0 ? Math.min(parsed, MediaItem.MAX_VOTES) : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer parseRottenTomatoesScore(JsonNode ratings) {
        if (!ratings.isArray()) {
            return null;
        }
        for (JsonNode entry : ratings) {
            if ("Rotten Tomatoes".equalsIgnoreCase(textOrNull(entry, "Source"))) {
                String value = textOrNull(entry, "Value");
                if (value != null && value.endsWith("%")) {
                    try {
                        int score = Integer.parseInt(value.substring(0, value.length() - 1).trim());
                        return (score >= 0 && score <= 100) ? score : null;
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    private static Integer parseMetacriticScore(JsonNode root) {
        String metascore = textOrNull(root, "Metascore");
        if (metascore != null && !"N/A".equalsIgnoreCase(metascore)) {
            try {
                int score = Integer.parseInt(metascore.trim());
                return (score >= 0 && score <= 100) ? score : null;
            } catch (NumberFormatException ignored) {
            }
        }
        JsonNode ratings = root.path("Ratings");
        if (ratings.isArray()) {
            for (JsonNode entry : ratings) {
                if ("Metacritic".equalsIgnoreCase(textOrNull(entry, "Source"))) {
                    String value = textOrNull(entry, "Value");
                    if (value != null && value.contains("/")) {
                        try {
                            int score = Integer.parseInt(value.split("/")[0].trim());
                            return (score >= 0 && score <= 100) ? score : null;
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        }
        return null;
    }

    private static String parseRated(String raw) {
        if (raw == null || "N/A".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        String trimmed = raw.trim();
        if ("Not Rated".equalsIgnoreCase(trimmed) || "Unrated".equalsIgnoreCase(trimmed)) {
            return "Unrated";
        }
        return trimToLength(trimmed, MediaItem.MAX_RATED_LENGTH);
    }

    private static ReleaseYear parseYear(String rawYear) {
        if (rawYear == null || rawYear.length() < 4) {
            return null;
        }
        try {
            int year = Integer.parseInt(rawYear.trim().substring(0, 4));
            return new ReleaseYear(year);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Integer parseRuntimeMinutes(String rawRuntime) {
        if (rawRuntime == null || "N/A".equalsIgnoreCase(rawRuntime)) {
            return null;
        }
        String digits = rawRuntime.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return null;
        }
        try {
            int minutes = Integer.parseInt(digits);
            return (minutes >= 0 && minutes <= MediaItem.MAX_RUNTIME_MINUTES) ? minutes : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String parseAwards(String raw) {
        if (raw == null || "N/A".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return CatalogEnrichment.trimToNull(raw, CatalogEnrichment.MAX_AWARDS_LENGTH);
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        String value = node.path(field).asText("").trim();
        return value.isEmpty() ? null : value;
    }

    private static String trimToLength(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String effective = (baseUrl == null || baseUrl.isBlank())
                ? "https://www.omdbapi.com"
                : baseUrl.trim();
        while (effective.endsWith("/")) {
            effective = effective.substring(0, effective.length() - 1);
        }
        return effective;
    }
}
