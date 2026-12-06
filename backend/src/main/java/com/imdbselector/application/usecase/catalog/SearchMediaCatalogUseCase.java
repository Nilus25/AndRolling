package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.application.port.out.CatalogSearchReadPort.CatalogFilterContext;
import com.imdbselector.application.port.out.CatalogSearchReadPort.LocalSearchHit;
import com.imdbselector.application.port.out.CatalogSearchReadPort.MediaTypeFilter;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.TmdbSearchHit;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public final class SearchMediaCatalogUseCase {
    public static final int MIN_QUERY_LENGTH = 2;
    public static final int MAX_QUERY_LENGTH = 100;
    public static final int DEFAULT_LIMIT = 24;
    public static final int MAX_LIMIT = 48;
    public static final int MAX_OFFSET = 5000;

    private final CatalogSearchReadPort catalogSearchReadPort;
    private final MediaCatalogLookupPort mediaCatalogLookupPort;
    private final UserRepository userRepository;
    private final RegionCode defaultWatchRegion;
    private final ScoreSourcePreference scoreSourcePreference;

    public SearchMediaCatalogUseCase(
            CatalogSearchReadPort catalogSearchReadPort,
            MediaCatalogLookupPort mediaCatalogLookupPort
    ) {
        this(catalogSearchReadPort, mediaCatalogLookupPort, null, RegionCode.of("ES"), ScoreSourcePreference.OMDB);
    }

    public SearchMediaCatalogUseCase(
            CatalogSearchReadPort catalogSearchReadPort,
            MediaCatalogLookupPort mediaCatalogLookupPort,
            UserRepository userRepository,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.catalogSearchReadPort = Objects.requireNonNull(catalogSearchReadPort, "catalogSearchReadPort must not be null");
        this.mediaCatalogLookupPort = Objects.requireNonNull(mediaCatalogLookupPort, "mediaCatalogLookupPort must not be null");
        this.userRepository = userRepository;
        this.defaultWatchRegion = defaultWatchRegion == null ? RegionCode.of("ES") : defaultWatchRegion;
        this.scoreSourcePreference = scoreSourcePreference == null ? ScoreSourcePreference.OMDB : scoreSourcePreference;
    }

    public SearchResponse execute(UserId actorId, String rawQuery, Integer requestedLimit) {
        return execute(actorId, rawQuery, MediaTypeFilter.ALL, false, requestedLimit);
    }

    public SearchResponse execute(
            UserId actorId,
            String rawQuery,
            MediaTypeFilter typeFilter,
            boolean includeTmdbExplicit,
            Integer requestedLimit
    ) {
        return execute(actorId, rawQuery, typeFilter, includeTmdbExplicit, 0, requestedLimit);
    }

    public SearchResponse execute(
            UserId actorId,
            String rawQuery,
            MediaTypeFilter typeFilter,
            boolean includeTmdbExplicit,
            Integer requestedOffset,
            Integer requestedLimit
    ) {
        return execute(actorId, rawQuery, typeFilter, null, includeTmdbExplicit, requestedOffset, requestedLimit);
    }

    public SearchResponse execute(
            UserId actorId,
            String rawQuery,
            MediaTypeFilter typeFilter,
            FilterCriteria filterCriteria,
            boolean includeTmdbExplicit,
            Integer requestedOffset,
            Integer requestedLimit
    ) {
        String normalizedQuery = normalizeQuery(rawQuery);
        MediaTypeFilter effectiveType = typeFilter == null ? MediaTypeFilter.ALL : typeFilter;
        int offset = validateOffset(requestedOffset);
        int limit = clampLimit(requestedLimit);

        CatalogFilterContext filterContext = CatalogFilterResolver.resolve(
                filterCriteria, actorId, userRepository, defaultWatchRegion, scoreSourcePreference);
        CatalogSearchReadPort.LocalBrowsePage localPage =
                catalogSearchReadPort.searchLocalCatalog(normalizedQuery, effectiveType, filterContext, offset, limit);
        List<LocalSearchHit> localHits = localPage.hits();
        boolean includeTmdb = offset == 0 && actorId != null && (includeTmdbExplicit || localHits.isEmpty());
        List<TmdbSearchHit> tmdbHits = includeTmdb
                ? mediaCatalogLookupPort.searchByText(normalizedQuery, limit)
                : List.of();

        Map<String, CatalogSearchItem> merged = new LinkedHashMap<>();
        List<CatalogSearchItem> localWithoutTmdbId = new ArrayList<>();

        for (LocalSearchHit hit : localHits) {
            CatalogSearchItem item = fromLocal(hit);
            if (hit.tmdbId() != null && hit.tmdbId() > 0) {
                merged.put(dedupKey(hit.tmdbId(), hit.mediaType()), item);
            } else {
                localWithoutTmdbId.add(item);
            }
        }

        for (TmdbSearchHit hit : tmdbHits) {
            if (hit.tmdbId() <= 0 || hit.mediaType() == null || !matchesTypeFilter(hit.mediaType(), effectiveType)) {
                continue;
            }
            String key = dedupKey(hit.tmdbId(), hit.mediaType());
            merged.putIfAbsent(key, fromTmdb(hit));
        }

        List<CatalogSearchItem> combined = new ArrayList<>(merged.size() + localWithoutTmdbId.size());
        combined.addAll(merged.values());
        combined.addAll(localWithoutTmdbId);

        String lowerQuery = normalizedQuery.toLowerCase(Locale.ROOT);
        Pattern wordPattern = Pattern.compile("(?iu)(^|[^\\p{L}\\p{N}])" + Pattern.quote(lowerQuery) + "($|[^\\p{L}\\p{N}])");
        combined.sort(rankComparator(lowerQuery, wordPattern));

        List<CatalogSearchItem> capped = combined.size() > limit
                ? new ArrayList<>(combined.subList(0, limit))
                : combined;

        if (actorId != null && !capped.isEmpty()) {
            List<MediaId> localIds = capped.stream()
                    .map(CatalogSearchItem::mediaId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!localIds.isEmpty()) {
                Map<MediaId, List<WatchlistId>> membership = catalogSearchReadPort.findOwnedWatchlistsContaining(actorId, localIds);
                List<CatalogSearchItem> enriched = new ArrayList<>(capped.size());
                for (CatalogSearchItem item : capped) {
                    if (item.mediaId() != null) {
                        List<WatchlistId> listIds = membership.getOrDefault(item.mediaId(), List.of());
                        enriched.add(item.withWatchlists(listIds));
                    } else {
                        enriched.add(item);
                    }
                }
                capped = enriched;
            }
        }

        boolean hasMore = localPage.hasMore();
        Integer nextOffset = hasMore ? offset + limit : null;
        return new SearchResponse(normalizedQuery, includeTmdb, hasMore, nextOffset, List.copyOf(capped));
    }

    private static int validateOffset(Integer requestedOffset) {
        if (requestedOffset == null) {
            return 0;
        }
        if (requestedOffset < 0 || requestedOffset > MAX_OFFSET) {
            throw new IllegalArgumentException("Offset must be between 0 and " + MAX_OFFSET);
        }
        return requestedOffset;
    }

    private static String normalizeQuery(String rawQuery) {
        if (rawQuery == null) {
            throw new IllegalArgumentException("Search query must not be blank");
        }
        String trimmed = rawQuery.trim();
        if (trimmed.length() < MIN_QUERY_LENGTH) {
            throw new IllegalArgumentException("Search query must be at least " + MIN_QUERY_LENGTH + " characters");
        }
        if (trimmed.length() > MAX_QUERY_LENGTH) {
            return trimmed.substring(0, MAX_QUERY_LENGTH);
        }
        return trimmed;
    }

    private static int clampLimit(Integer requestedLimit) {
        if (requestedLimit == null) {
            return DEFAULT_LIMIT;
        }
        if (requestedLimit < 1) {
            return 1;
        }
        return Math.min(requestedLimit, MAX_LIMIT);
    }

    private static boolean matchesTypeFilter(MediaType mediaType, MediaTypeFilter filter) {
        if (filter == null || filter == MediaTypeFilter.ALL) {
            return true;
        }
        boolean isTv = mediaType == MediaType.TV_SERIES || mediaType == MediaType.TV_MINI_SERIES;
        return filter == MediaTypeFilter.SERIES ? isTv : !isTv;
    }

    private static String dedupKey(long tmdbId, MediaType mediaType) {
        boolean isTv = mediaType == MediaType.TV_SERIES || mediaType == MediaType.TV_MINI_SERIES;
        return (isTv ? "tv:" : "movie:") + tmdbId;
    }

    static CatalogSearchItem fromLocal(LocalSearchHit hit) {
        return new CatalogSearchItem(
                hit.mediaId(),
                hit.tmdbId(),
                hit.mediaType(),
                hit.title(),
                hit.originalTitle(),
                hit.releaseYear(),
                hit.posterPath(),
                hit.imdbRating(),
                hit.tmdbRating(),
                hit.appRating(),
                hit.appRatingCount(),
                hit.popularity(),
                hit.overview(),
                hit.genres() == null ? List.of() : List.copyOf(hit.genres()),
                true,
                List.of()
        );
    }

    private static CatalogSearchItem fromTmdb(TmdbSearchHit hit) {
        return new CatalogSearchItem(
                null,
                hit.tmdbId(),
                hit.mediaType(),
                hit.title(),
                hit.originalTitle(),
                hit.releaseYear(),
                hit.posterPath(),
                null,
                hit.tmdbRating(),
                null,
                null,
                hit.popularity(),
                hit.overview(),
                List.of(),
                false,
                List.of()
        );
    }

    private static Comparator<CatalogSearchItem> rankComparator(String lowerQuery, Pattern wordPattern) {
        return Comparator
                .comparingInt((CatalogSearchItem item) -> matchTier(item, lowerQuery, wordPattern))
                .thenComparing(
                        (CatalogSearchItem item) -> item.popularity() == null ? BigDecimal.ZERO : item.popularity(),
                        Comparator.reverseOrder()
                )
                .thenComparing(CatalogSearchItem::inLocalCatalog, Comparator.reverseOrder())
                .thenComparing(CatalogSearchItem::title, String.CASE_INSENSITIVE_ORDER);
    }

    private static int matchTier(CatalogSearchItem item, String lowerQuery, Pattern wordPattern) {
        String title = item.title() == null ? "" : item.title().toLowerCase(Locale.ROOT);
        String original = item.originalTitle() == null ? "" : item.originalTitle().toLowerCase(Locale.ROOT);
        if (title.equals(lowerQuery) || (!original.isEmpty() && original.equals(lowerQuery))) {
            return 0;
        }
        if (title.startsWith(lowerQuery) || (!original.isEmpty() && original.startsWith(lowerQuery))) {
            return 1;
        }
        if (wordPattern.matcher(title).find() || (!original.isEmpty() && wordPattern.matcher(original).find())) {
            return 2;
        }
        if (title.contains(lowerQuery) || (!original.isEmpty() && original.contains(lowerQuery))) {
            return 3;
        }
        return 4;
    }

    public record SearchResponse(
            String query,
            boolean tmdbIncluded,
            boolean hasMore,
            Integer nextOffset,
            List<CatalogSearchItem> items
    ) {
    }

    public record CatalogSearchItem(
            MediaId mediaId,
            Long tmdbId,
            MediaType mediaType,
            String title,
            String originalTitle,
            Integer releaseYear,
            String posterPath,
            BigDecimal imdbRating,
            BigDecimal tmdbRating,
            BigDecimal appRating,
            Integer appRatingCount,
            BigDecimal popularity,
            String overview,
            List<String> genres,
            boolean inLocalCatalog,
            List<WatchlistId> inOwnedWatchlistIds
    ) {
        public CatalogSearchItem withWatchlists(List<WatchlistId> watchlistIds) {
            return new CatalogSearchItem(
                    mediaId,
                    tmdbId,
                    mediaType,
                    title,
                    originalTitle,
                    releaseYear,
                    posterPath,
                    imdbRating,
                    tmdbRating,
                    appRating,
                    appRatingCount,
                    popularity,
                    overview,
                    genres == null ? List.of() : List.copyOf(genres),
                    inLocalCatalog,
                    watchlistIds == null ? List.of() : List.copyOf(watchlistIds)
            );
        }
    }
}
