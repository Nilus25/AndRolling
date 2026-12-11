package com.imdbselector.infrastructure.adapter.out.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.CatalogSearchHit;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchOutcome;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchScope;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.CollectionDetails;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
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
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

public final class TmdbCatalogClient {
    private static final Logger log = LoggerFactory.getLogger(TmdbCatalogClient.class);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final int TV_MOVIE_GENRE_ID = 10770;
    private static final Pattern IMDB_ID_PATTERN = Pattern.compile("^tt\\d{5,}$");
    private static final Set<String> ALLOWED_FEEDS = Set.of(
            "movie/popular",
            "movie/top_rated",
            "tv/popular",
            "tv/top_rated"
    );

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String baseUrl;
    private final String accessToken;
    private final Set<String> watchRegions;

    public TmdbCatalogClient(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            String baseUrl,
            String accessToken
    ) {
        this(httpClient, objectMapper, Clock.systemUTC(), baseUrl, accessToken, Set.of());
    }

    public TmdbCatalogClient(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            Clock clock,
            String baseUrl,
            String accessToken
    ) {
        this(httpClient, objectMapper, clock, baseUrl, accessToken, Set.of());
    }

    public TmdbCatalogClient(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            Clock clock,
            String baseUrl,
            String accessToken,
            Set<String> watchRegions
    ) {
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.baseUrl = normalizeBaseUrl(baseUrl);
        this.accessToken = accessToken == null ? "" : accessToken.trim();
        this.watchRegions = watchRegions == null ? Set.of() : Set.copyOf(watchRegions);
    }

    public boolean isConfigured() {
        return !accessToken.isBlank();
    }

    public LookupOutcome lookupByTmdbId(long tmdbId, MediaType mediaType) {
        if (tmdbId <= 0) {
            return new LookupOutcome.NotFound();
        }
        if (!isConfigured()) {
            return new LookupOutcome.Unavailable("TMDB access token not configured");
        }
        try {
            boolean isTv = mediaType != null && (mediaType == MediaType.TV_SERIES || mediaType == MediaType.TV_MINI_SERIES);
            return isTv ? fetchTvDetails(tmdbId, null) : fetchMovieDetails(tmdbId, null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new LookupOutcome.Unavailable("TMDB request interrupted");
        } catch (IOException ex) {
            log.warn("TMDB lookup failed for tmdbId={}: {}", tmdbId, ex.getMessage());
            return new LookupOutcome.Unavailable("TMDB request failed");
        }
    }

    public Optional<CollectionDetails> fetchCollection(long tmdbCollectionId) {
        if (tmdbCollectionId <= 0 || !isConfigured()) {
            return Optional.empty();
        }
        try {
            HttpResponse<String> response = getJson("/collection/" + tmdbCollectionId);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(response.body());
            return parseCollectionDetails(root);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (IOException ex) {
            log.warn("TMDB collection fetch failed for {}: {}", tmdbCollectionId, ex.getMessage());
            return Optional.empty();
        }
    }

    static Optional<CollectionDetails> parseCollectionDetails(JsonNode root) {
        if (root == null) {
            return Optional.empty();
        }
        long id = root.path("id").asLong(0);
        String name = textOrNull(root, "name");
        if (id <= 0 || name == null) {
            return Optional.empty();
        }
        String posterPath = trimToLength(textOrNull(root, "poster_path"), CatalogEnrichment.MAX_PATH_LENGTH);
        JsonNode partsNode = root.path("parts");
        List<JsonNode> parts = new ArrayList<>();
        if (partsNode.isArray()) {
            for (JsonNode part : partsNode) {
                if (part.path("id").asLong(0) > 0) {
                    parts.add(part);
                }
            }
        }
        parts.sort(Comparator.comparing(
                        (JsonNode part) -> {
                            String releaseDate = textOrNull(part, "release_date");
                            return releaseDate != null ? releaseDate : "9999-99-99";
                        })
                .thenComparingLong(part -> part.path("id").asLong()));
        List<Long> orderedIds = new ArrayList<>(parts.size());
        for (JsonNode part : parts) {
            orderedIds.add(part.path("id").asLong());
        }
        return Optional.of(new CollectionDetails(id, name, posterPath, orderedIds.size(), List.copyOf(orderedIds)));
    }

    public LookupOutcome lookupByImdbId(ImdbId imdbId) {
        return lookupByImdbId(imdbId, null);
    }

    public LookupOutcome lookupByImdbId(ImdbId imdbId, MediaType preferredType) {
        Objects.requireNonNull(imdbId, "imdbId must not be null");
        if (!isConfigured()) {
            return new LookupOutcome.Unavailable("TMDB access token not configured");
        }
        try {
            HttpResponse<String> findResponse = getJson("/find/" + imdbId.value() + "?external_source=imdb_id");
            if (findResponse.statusCode() == 429) {
                return new LookupOutcome.RateLimited();
            }
            if (findResponse.statusCode() == 404) {
                return new LookupOutcome.NotFound();
            }
            if (findResponse.statusCode() < 200 || findResponse.statusCode() >= 300) {
                return new LookupOutcome.Unavailable("TMDB find returned HTTP " + findResponse.statusCode());
            }

            JsonNode root = objectMapper.readTree(findResponse.body());
            Optional<FindCandidate> selected = selectFindCandidate(root, preferredType);
            if (selected.isPresent()) {
                FindCandidate candidate = selected.get();
                return candidate.isTv()
                        ? fetchTvDetails(candidate.tmdbId(), imdbId)
                        : fetchMovieDetails(candidate.tmdbId(), imdbId);
            }

            if (hasNonEmptyArray(root, "tv_episode_results")) {
                return new LookupOutcome.UnsupportedMediaType("TV Episode");
            }
            if (hasNonEmptyArray(root, "tv_season_results")) {
                return new LookupOutcome.UnsupportedMediaType("TV Season");
            }
            if (hasNonEmptyArray(root, "person_results")) {
                return new LookupOutcome.UnsupportedMediaType("Person");
            }
            return new LookupOutcome.NotFound();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new LookupOutcome.Unavailable("TMDB request interrupted");
        } catch (IOException ex) {
            log.warn("TMDB lookup failed for {}: {}", imdbId.value(), ex.getMessage());
            return new LookupOutcome.Unavailable("TMDB request failed");
        }
    }

    private static Optional<FindCandidate> selectFindCandidate(JsonNode root, MediaType preferredType) {
        Optional<FindCandidate> movieCandidate = extractFirstCandidate(root.path("movie_results"), false);
        Optional<FindCandidate> tvCandidate = extractFirstCandidate(root.path("tv_results"), true);

        if (movieCandidate.isPresent() && tvCandidate.isPresent()) {
            if (isTvPreferred(preferredType)) {
                return tvCandidate;
            }
            if (isMoviePreferred(preferredType)) {
                return movieCandidate;
            }
            return compareCandidates(tvCandidate.get(), movieCandidate.get()) >= 0
                    ? tvCandidate
                    : movieCandidate;
        }
        return movieCandidate.isPresent() ? movieCandidate : tvCandidate;
    }

    private static Optional<FindCandidate> extractFirstCandidate(JsonNode results, boolean isTv) {
        if (!results.isArray() || results.isEmpty()) {
            return Optional.empty();
        }
        JsonNode first = results.get(0);
        long tmdbId = first.path("id").asLong(0);
        if (tmdbId <= 0) {
            return Optional.empty();
        }
        int voteCount = first.path("vote_count").asInt(0);
        double popularity = first.path("popularity").asDouble(0.0);
        return Optional.of(new FindCandidate(tmdbId, isTv, voteCount, popularity));
    }

    private static boolean isTvPreferred(MediaType preferredType) {
        return preferredType == MediaType.TV_SERIES || preferredType == MediaType.TV_MINI_SERIES;
    }

    private static boolean isMoviePreferred(MediaType preferredType) {
        return preferredType == MediaType.MOVIE
                || preferredType == MediaType.TV_MOVIE
                || preferredType == MediaType.SHORT;
    }

    private static int compareCandidates(FindCandidate left, FindCandidate right) {
        int voteComparison = Integer.compare(left.voteCount(), right.voteCount());
        if (voteComparison != 0) {
            return voteComparison;
        }
        return Double.compare(left.popularity(), right.popularity());
    }

    private record FindCandidate(long tmdbId, boolean isTv, int voteCount, double popularity) {
    }

    public List<CatalogSearchHit> searchByText(String query, int limit) {
        return searchByText(query, SearchScope.ALL, limit);
    }

    public List<CatalogSearchHit> searchByText(String query, SearchScope scope, int limit) {
        SearchScope effectiveScope = scope == null ? SearchScope.ALL : scope;
        if (!isConfigured() || query == null || query.isBlank() || limit <= 0) {
            return List.of();
        }
        boolean includeMovies = effectiveScope.includesMovies();
        boolean includeTv = effectiveScope.includesSeries();
        String encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8);
        String moviePath = "/search/movie?query=" + encoded + "&include_adult=false&page=1";
        String tvPath = "/search/tv?query=" + encoded + "&include_adult=false&page=1";
        if (includeMovies && includeTv) {
            CompletableFuture<List<CatalogSearchHit>> movieFuture = fetchSearchPageAsync(moviePath, false, limit);
            CompletableFuture<List<CatalogSearchHit>> tvFuture = fetchSearchPageAsync(tvPath, true, limit);
            CompletableFuture.allOf(movieFuture, tvFuture).join();
            List<CatalogSearchHit> combined = new ArrayList<>();
            combined.addAll(movieFuture.join());
            combined.addAll(tvFuture.join());
            return List.copyOf(combined);
        }
        if (includeMovies) {
            return List.copyOf(fetchSearchPage(moviePath, false, limit));
        }
        return List.copyOf(fetchSearchPage(tvPath, true, limit));
    }

    public SearchOutcome searchByTitleAndYear(
            String query,
            Integer releaseYear,
            SearchScope scope,
            int limit
    ) {
        SearchScope effectiveScope = scope == null ? SearchScope.ALL : scope;
        if (query == null || query.isBlank() || limit <= 0) {
            return new SearchOutcome.Hits(List.of());
        }
        if (!isConfigured()) {
            return new SearchOutcome.Unavailable("TMDB access token not configured");
        }
        boolean includeMovies = effectiveScope.includesMovies();
        boolean includeTv = effectiveScope.includesSeries();
        String encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8);
        String movieYear = releaseYear != null ? "&year=" + releaseYear : "";
        String tvYear = releaseYear != null ? "&first_air_date_year=" + releaseYear : "";
        String moviePath = "/search/movie?query=" + encoded + "&include_adult=false&page=1" + movieYear;
        String tvPath = "/search/tv?query=" + encoded + "&include_adult=false&page=1" + tvYear;

        List<CatalogSearchHit> combined = new ArrayList<>();
        if (includeMovies) {
            SearchOutcome movieOutcome = fetchSearchOutcome(moviePath, false, limit);
            if (!(movieOutcome instanceof SearchOutcome.Hits hits)) {
                return movieOutcome;
            }
            combined.addAll(hits.hits());
        }
        if (includeTv) {
            SearchOutcome tvOutcome = fetchSearchOutcome(tvPath, true, limit);
            if (tvOutcome instanceof SearchOutcome.Hits hits) {
                combined.addAll(hits.hits());
            } else if (combined.isEmpty()) {
                return tvOutcome;
            }
        }
        return new SearchOutcome.Hits(List.copyOf(combined));
    }

    private SearchOutcome fetchSearchOutcome(String path, boolean isTv, int maxPerType) {
        try {
            HttpResponse<String> response = getJson(path);
            if (response.statusCode() == 429) {
                return new SearchOutcome.RateLimited(parseRetryAfterSeconds(response));
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("TMDB search {} returned HTTP {}", path, response.statusCode());
                return new SearchOutcome.Unavailable("TMDB HTTP " + response.statusCode());
            }
            return new SearchOutcome.Hits(parseSearchPage(response, path, isTv, maxPerType));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new SearchOutcome.Unavailable("TMDB request interrupted");
        } catch (IOException ex) {
            log.warn("TMDB search failed for {}: {}", path, ex.getMessage());
            return new SearchOutcome.Unavailable("TMDB request failed");
        }
    }

    private static int parseRetryAfterSeconds(HttpResponse<?> response) {
        Optional<String> header = response.headers().firstValue("Retry-After");
        if (header.isEmpty()) {
            return 2;
        }
        try {
            int parsed = Integer.parseInt(header.get().trim());
            return Math.max(1, Math.min(30, parsed));
        } catch (NumberFormatException ignored) {
            return 2;
        }
    }

    private CompletableFuture<List<CatalogSearchHit>> fetchSearchPageAsync(String path, boolean isTv, int maxPerType) {
        HttpRequest request = buildGetRequest(path);
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> parseSearchPage(response, path, isTv, maxPerType))
                .exceptionally(ex -> {
                    Throwable cause = ex instanceof CompletionException && ex.getCause() != null ? ex.getCause() : ex;
                    if (cause instanceof InterruptedException) {
                        Thread.currentThread().interrupt();
                    } else {
                        log.warn("TMDB search failed for {}: {}", path, cause.getMessage());
                    }
                    return List.of();
                });
    }

    private List<CatalogSearchHit> fetchSearchPage(String path, boolean isTv, int maxPerType) {
        try {
            HttpResponse<String> response = getJson(path);
            return parseSearchPage(response, path, isTv, maxPerType);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (IOException ex) {
            log.warn("TMDB search failed for {}: {}", path, ex.getMessage());
            return List.of();
        }
    }

    private List<CatalogSearchHit> parseSearchPage(
            HttpResponse<String> response,
            String path,
            boolean isTv,
            int maxPerType
    ) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            log.warn("TMDB search {} returned HTTP {}", path, response.statusCode());
            return List.of();
        }
        List<CatalogSearchHit> target = new ArrayList<>();
        try {
            JsonNode results = objectMapper.readTree(response.body()).path("results");
            if (!results.isArray()) {
                return List.of();
            }
            for (JsonNode node : results) {
                if (target.size() >= maxPerType) {
                    break;
                }
                if (node.path("adult").asBoolean(false)) {
                    continue;
                }
                long tmdbId = node.path("id").asLong(0);
                String title = textOrNull(node, isTv ? "name" : "title");
                if (tmdbId <= 0 || title == null) {
                    continue;
                }
                String originalTitle = textOrNull(node, isTv ? "original_name" : "original_title");
                ReleaseYear releaseYear = parseReleaseYear(textOrNull(node, isTv ? "first_air_date" : "release_date"));
                String posterPath = trimToLength(textOrNull(node, "poster_path"), MediaItem.MAX_POSTER_PATH_LENGTH);
                Rating rating = parseRating(node.path("vote_average"));
                BigDecimal popularity = node.hasNonNull("popularity")
                        ? BigDecimal.valueOf(node.path("popularity").asDouble(0.0)).setScale(3, RoundingMode.HALF_UP)
                        : null;
                String overview = trimToLength(textOrNull(node, "overview"), MediaItem.MAX_OVERVIEW_LENGTH);
                target.add(new CatalogSearchHit(
                        tmdbId,
                        isTv ? MediaType.TV_SERIES : MediaType.MOVIE,
                        title,
                        originalTitle,
                        releaseYear == null ? null : releaseYear.value(),
                        posterPath,
                        rating == null ? null : rating.value(),
                        popularity,
                        overview
                ));
            }
        } catch (IOException ex) {
            log.warn("TMDB search JSON parse failed for {}: {}", path, ex.getMessage());
            return List.of();
        }
        return target;
    }

    public List<MediaItem> discoverPage(String feedName, int page, int minVotes) {
        if (!isConfigured() || page < 1 || !ALLOWED_FEEDS.contains(feedName)) {
            return List.of();
        }
        boolean isMovieFeed = feedName.startsWith("movie/");
        try {
            HttpResponse<String> response = getJson("/" + feedName + "?page=" + page + "&include_adult=false");
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("TMDB discover feed {} page {} returned HTTP {}", feedName, page, response.statusCode());
                return List.of();
            }
            JsonNode results = objectMapper.readTree(response.body()).path("results");
            if (!results.isArray()) {
                return List.of();
            }
            List<MediaItem> discovered = new ArrayList<>();
            for (JsonNode summary : results) {
                long tmdbId = summary.path("id").asLong(0);
                int voteCount = summary.path("vote_count").asInt(0);
                boolean adult = summary.path("adult").asBoolean(false);
                if (tmdbId <= 0 || voteCount < minVotes || adult) {
                    continue;
                }
                LookupOutcome outcome = isMovieFeed
                        ? fetchMovieDetails(tmdbId, null)
                        : fetchTvDetails(tmdbId, null);
                if (outcome instanceof LookupOutcome.Found found) {
                    discovered.add(found.item());
                }
            }
            return discovered;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (IOException ex) {
            log.warn("TMDB discover failed for {} page {}: {}", feedName, page, ex.getMessage());
            return List.of();
        }
    }

    private LookupOutcome fetchMovieDetails(long tmdbId, ImdbId fallbackImdbId)
            throws IOException, InterruptedException {
        HttpResponse<String> response = getJson(
                "/movie/" + tmdbId + "?append_to_response=credits,external_ids,keywords,watch/providers,videos,release_dates"
        );
        if (response.statusCode() == 429) {
            return new LookupOutcome.RateLimited();
        }
        if (response.statusCode() == 404) {
            return new LookupOutcome.NotFound();
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            return new LookupOutcome.Unavailable("TMDB movie details returned HTTP " + response.statusCode());
        }
        JsonNode node = objectMapper.readTree(response.body());
        if (node.path("adult").asBoolean(false)) {
            return new LookupOutcome.UnsupportedMediaType("Adult");
        }
        Optional<MediaItem> mapped = mapMovieNode(node, fallbackImdbId);
        if (mapped.isEmpty()) {
            return new LookupOutcome.NotFound();
        }
        CatalogEnrichment enrichment = TmdbPayloadExtractor.extractMovieEnrichment(node, clock.instant(), watchRegions);
        return new LookupOutcome.Found(mapped.get(), enrichment);
    }

    private LookupOutcome fetchTvDetails(long tmdbId, ImdbId fallbackImdbId)
            throws IOException, InterruptedException {
        HttpResponse<String> response = getJson(
                "/tv/" + tmdbId + "?append_to_response=aggregate_credits,external_ids,keywords,watch/providers,videos,content_ratings"
        );
        if (response.statusCode() == 429) {
            return new LookupOutcome.RateLimited();
        }
        if (response.statusCode() == 404) {
            return new LookupOutcome.NotFound();
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            return new LookupOutcome.Unavailable("TMDB TV details returned HTTP " + response.statusCode());
        }
        JsonNode node = objectMapper.readTree(response.body());
        if (node.path("adult").asBoolean(false)) {
            return new LookupOutcome.UnsupportedMediaType("Adult");
        }
        Optional<MediaItem> mapped = mapTvNode(node, fallbackImdbId);
        if (mapped.isEmpty()) {
            return new LookupOutcome.NotFound();
        }
        CatalogEnrichment enrichment = TmdbPayloadExtractor.extractTvEnrichment(node, clock.instant(), watchRegions);
        return new LookupOutcome.Found(mapped.get(), enrichment);
    }

    private Optional<MediaItem> mapMovieNode(JsonNode node, ImdbId fallbackImdbId) {
        long tmdbId = node.path("id").asLong(0);
        String title = textOrNull(node, "title");
        if (tmdbId <= 0 || title == null) {
            return Optional.empty();
        }
        String originalTitle = textOrNull(node, "original_title");
        ReleaseYear releaseYear = parseReleaseYear(textOrNull(node, "release_date"));
        ImdbId imdbId = resolveImdbId(node, fallbackImdbId);
        String director = extractMovieDirector(node.path("credits").path("crew"));
        Integer runtimeMinutes = parsePositiveIntOrNull(node, "runtime");
        GenreParseResult genreParse = parseGenres(node.path("genres"));
        MediaType mediaType = genreParse.hasTvMovieGenre() ? MediaType.TV_MOVIE : MediaType.MOVIE;

        String rated = trimToLength(TmdbPayloadExtractor.extractMovieUsCertification(node), MediaItem.MAX_RATED_LENGTH);

        return Optional.of(buildMediaItem(
                tmdbId,
                imdbId,
                title,
                originalTitle,
                director,
                releaseYear,
                runtimeMinutes,
                mediaType,
                genreParse.genres(),
                rated,
                node
        ));
    }

    private Optional<MediaItem> mapTvNode(JsonNode node, ImdbId fallbackImdbId) {
        long tmdbId = node.path("id").asLong(0);
        String title = textOrNull(node, "name");
        if (tmdbId <= 0 || title == null) {
            return Optional.empty();
        }
        String originalTitle = textOrNull(node, "original_name");
        ReleaseYear releaseYear = parseReleaseYear(textOrNull(node, "first_air_date"));
        ImdbId imdbId = resolveImdbId(node, fallbackImdbId);
        String director = extractTvCreators(node.path("created_by"));
        Integer runtimeMinutes = extractFirstEpisodeRuntime(node.path("episode_run_time"));
        if (runtimeMinutes == null) {
            runtimeMinutes = parsePositiveIntOrNull(node.path("last_episode_to_air"), "runtime");
        }
        GenreParseResult genreParse = parseGenres(node.path("genres"));
        String tmdbType = textOrNull(node, "type");
        MediaType mediaType = "Miniseries".equalsIgnoreCase(tmdbType)
                ? MediaType.TV_MINI_SERIES
                : MediaType.TV_SERIES;

        String rated = trimToLength(TmdbPayloadExtractor.extractTvUsRating(node), MediaItem.MAX_RATED_LENGTH);

        return Optional.of(buildMediaItem(
                tmdbId,
                imdbId,
                title,
                originalTitle,
                director,
                releaseYear,
                runtimeMinutes,
                mediaType,
                genreParse.genres(),
                rated,
                node
        ));
    }

    private MediaItem buildMediaItem(
            long tmdbId,
            ImdbId imdbId,
            String title,
            String originalTitle,
            String director,
            ReleaseYear releaseYear,
            Integer runtimeMinutes,
            MediaType mediaType,
            Set<Genre> genres,
            String rated,
            JsonNode node
    ) {
        Rating tmdbRating = parseRating(node.path("vote_average"));
        Integer tmdbVotes = parseNonNegativeIntOrNull(node, "vote_count");
        String posterPath = trimToLength(textOrNull(node, "poster_path"), MediaItem.MAX_POSTER_PATH_LENGTH);
        String originalLanguage = trimToLength(textOrNull(node, "original_language"), MediaItem.MAX_LANGUAGE_LENGTH);
        String originCountry = trimToLength(extractOriginCountry(node), MediaItem.MAX_ORIGIN_COUNTRY_LENGTH);
        String overview = trimToLength(textOrNull(node, "overview"), MediaItem.MAX_OVERVIEW_LENGTH);
        String imdbUrl = imdbId != null ? "https://www.imdb.com/title/" + imdbId.value() + "/" : null;

        return MediaItem.builder(MediaId.random(), trimToLength(title, MediaItem.MAX_TITLE_LENGTH), mediaType)
                .imdbId(imdbId)
                .tmdbId(tmdbId)
                .originalTitle(trimToLength(originalTitle, MediaItem.MAX_TITLE_LENGTH))
                .director(trimToLength(director, MediaItem.MAX_DIRECTOR_LENGTH))
                .releaseYear(releaseYear)
                .tmdbRating(tmdbRating)
                .tmdbVotes(tmdbVotes)
                .runtimeMinutes(runtimeMinutes)
                .posterPath(posterPath)
                .originalLanguage(originalLanguage)
                .originCountry(originCountry)
                .rated(rated)
                .overview(overview)
                .imdbUrl(imdbUrl)
                .genres(genres)
                .source(MetadataSource.TMDB)
                .build();
    }

    private HttpResponse<String> getJson(String pathAndQuery) throws IOException, InterruptedException {
        return httpClient.send(buildGetRequest(pathAndQuery), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest buildGetRequest(String pathAndQuery) {
        return HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + pathAndQuery))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + accessToken)
                .header("Accept", "application/json")
                .GET()
                .build();
    }

    private static ImdbId resolveImdbId(JsonNode node, ImdbId fallbackImdbId) {
        String rawExternal = textOrNull(node.path("external_ids"), "imdb_id");
        if (rawExternal == null) {
            rawExternal = textOrNull(node, "imdb_id");
        }
        if (rawExternal != null && IMDB_ID_PATTERN.matcher(rawExternal).matches()) {
            return new ImdbId(rawExternal);
        }
        return fallbackImdbId;
    }

    private static String extractMovieDirector(JsonNode crew) {
        if (!crew.isArray()) {
            return "";
        }
        List<String> directors = new ArrayList<>();
        for (JsonNode member : crew) {
            if ("Director".equalsIgnoreCase(textOrNull(member, "job"))) {
                String name = textOrNull(member, "name");
                if (name != null) {
                    directors.add(name);
                }
            }
        }
        return String.join(", ", directors);
    }

    private static String extractTvCreators(JsonNode createdBy) {
        if (!createdBy.isArray()) {
            return "";
        }
        List<String> creators = new ArrayList<>();
        for (JsonNode creator : createdBy) {
            String name = textOrNull(creator, "name");
            if (name != null) {
                creators.add(name);
            }
        }
        return String.join(", ", creators);
    }

    private static String extractOriginCountry(JsonNode node) {
        List<String> codes = new ArrayList<>();
        JsonNode originCountries = node.path("origin_country");
        if (originCountries.isArray()) {
            for (JsonNode entry : originCountries) {
                String code = entry.asText("").trim().toUpperCase(Locale.ROOT);
                if (code.length() == 2 && !codes.contains(code)) {
                    codes.add(code);
                }
            }
        }
        if (codes.isEmpty()) {
            JsonNode prodCountries = node.path("production_countries");
            if (prodCountries.isArray()) {
                for (JsonNode entry : prodCountries) {
                    String code = textOrNull(entry, "iso_3166_1");
                    if (code != null) {
                        String upper = code.toUpperCase(Locale.ROOT);
                        if (upper.length() == 2 && !codes.contains(upper)) {
                            codes.add(upper);
                        }
                    }
                }
            }
        }
        return codes.isEmpty() ? null : String.join(", ", codes);
    }

    private static Integer extractFirstEpisodeRuntime(JsonNode runtimes) {
        if (!runtimes.isArray() || runtimes.isEmpty()) {
            return null;
        }
        int minutes = runtimes.get(0).asInt(0);
        if (minutes <= 0 || minutes > MediaItem.MAX_RUNTIME_MINUTES) {
            return null;
        }
        return minutes;
    }

    private static GenreParseResult parseGenres(JsonNode genresNode) {
        EnumSet<Genre> genres = EnumSet.noneOf(Genre.class);
        boolean hasTvMovieGenre = false;
        if (!genresNode.isArray()) {
            return new GenreParseResult(Set.of(), false);
        }
        for (JsonNode g : genresNode) {
            int id = g.path("id").asInt(0);
            if (id == TV_MOVIE_GENRE_ID) {
                hasTvMovieGenre = true;
                continue;
            }
            String name = textOrNull(g, "name");
            if (name == null) {
                continue;
            }
            mapTmdbGenreName(name, genres);
        }
        return new GenreParseResult(Set.copyOf(genres), hasTvMovieGenre);
    }

    private static void mapTmdbGenreName(String rawName, EnumSet<Genre> target) {
        String normalized = rawName.trim().toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "science fiction" -> target.add(Genre.SCI_FI);
            case "action & adventure" -> {
                target.add(Genre.ACTION);
                target.add(Genre.ADVENTURE);
            }
            case "sci-fi & fantasy" -> {
                target.add(Genre.SCI_FI);
                target.add(Genre.FANTASY);
            }
            case "war & politics" -> target.add(Genre.WAR);
            case "reality" -> target.add(Genre.REALITY_TV);
            case "talk" -> target.add(Genre.TALK_SHOW);
            case "kids" -> target.add(Genre.FAMILY);
            case "soap" -> target.add(Genre.DRAMA);
            case "tv movie" -> {
            }
            default -> Genre.tryFromLabel(rawName).ifPresent(target::add);
        }
    }

    private static ReleaseYear parseReleaseYear(String dateStr) {
        if (dateStr == null || dateStr.length() < 4) {
            return null;
        }
        try {
            int year = Integer.parseInt(dateStr.substring(0, 4));
            return new ReleaseYear(year);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Rating parseRating(JsonNode ratingNode) {
        if (ratingNode == null || ratingNode.isMissingNode() || ratingNode.isNull()) {
            return null;
        }
        BigDecimal value = BigDecimal.valueOf(ratingNode.asDouble(0.0)).setScale(1, RoundingMode.HALF_UP);
        if (value.compareTo(BigDecimal.ZERO) <= 0 || value.compareTo(BigDecimal.TEN) > 0) {
            return null;
        }
        return new Rating(value);
    }

    private static Integer parsePositiveIntOrNull(JsonNode node, String field) {
        if (!node.hasNonNull(field)) {
            return null;
        }
        int val = node.path(field).asInt(0);
        return val > 0 ? val : null;
    }

    private static Integer parseNonNegativeIntOrNull(JsonNode node, String field) {
        if (!node.hasNonNull(field)) {
            return null;
        }
        int val = node.path(field).asInt(-1);
        return val >= 0 ? Math.min(val, MediaItem.MAX_VOTES) : null;
    }

    private static boolean hasNonEmptyArray(JsonNode root, String field) {
        JsonNode node = root.path(field);
        return node.isArray() && !node.isEmpty();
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
                ? "https://api.themoviedb.org/3"
                : baseUrl.trim();
        while (effective.endsWith("/")) {
            effective = effective.substring(0, effective.length() - 1);
        }
        return effective;
    }

    private record GenreParseResult(Set<Genre> genres, boolean hasTvMovieGenre) {
    }
}
