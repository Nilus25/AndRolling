package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogExternalSearchPort;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.CatalogSearchHit;
import com.imdbselector.application.port.out.CatalogExternalSearchPort.SearchScope;
import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.application.port.out.CatalogSearchReadPort.CatalogFilterContext;
import com.imdbselector.application.port.out.CatalogSearchReadPort.LocalSearchHit;
import com.imdbselector.application.port.out.CatalogSearchReadPort.MediaTypeFilter;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.watchlist.AccessibleWatchlistReferenceResolver;
import com.imdbselector.domain.query.CatalogScopedQueryParser;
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
    private final CatalogExternalSearchPort externalSearchPort;
    private final UserRepository userRepository;
    private final AccessibleWatchlistReferenceResolver listReferenceResolver;
    private final RegionCode defaultWatchRegion;
    private final ScoreSourcePreference scoreSourcePreference;

    public SearchMediaCatalogUseCase(
            CatalogSearchReadPort catalogSearchReadPort,
            CatalogExternalSearchPort externalSearchPort
    ) {
        this(catalogSearchReadPort, externalSearchPort, null, null, RegionCode.of("ES"), ScoreSourcePreference.OMDB);
    }

    public SearchMediaCatalogUseCase(
            CatalogSearchReadPort catalogSearchReadPort,
            CatalogExternalSearchPort externalSearchPort,
            UserRepository userRepository,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this(catalogSearchReadPort, externalSearchPort, userRepository, null, defaultWatchRegion, scoreSourcePreference);
    }

    public SearchMediaCatalogUseCase(
            CatalogSearchReadPort catalogSearchReadPort,
            CatalogExternalSearchPort externalSearchPort,
            UserRepository userRepository,
            AccessibleWatchlistReferenceResolver listReferenceResolver,
            RegionCode defaultWatchRegion,
            ScoreSourcePreference scoreSourcePreference
    ) {
        this.catalogSearchReadPort = Objects.requireNonNull(catalogSearchReadPort, "catalogSearchReadPort must not be null");
        this.externalSearchPort = Objects.requireNonNull(externalSearchPort, "externalSearchPort must not be null");
        this.userRepository = userRepository;
        this.listReferenceResolver = listReferenceResolver;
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
                filterCriteria, actorId, userRepository, listReferenceResolver, defaultWatchRegion, scoreSourcePreference);
        CatalogSearchReadPort.LocalBrowsePage localPage =
                catalogSearchReadPort.searchLocalCatalog(normalizedQuery, effectiveType, filterContext, offset, limit);
        List<LocalSearchHit> localHits = localPage.hits();
        boolean scopedFieldQuery = CatalogScopedQueryParser.isScopedFieldQuery(normalizedQuery);
        boolean includeTmdb = !scopedFieldQuery
                && offset == 0
                && actorId != null
                && (includeTmdbExplicit || localHits.isEmpty());
        SearchScope scope = switch (effectiveType) {
            case MOVIE -> SearchScope.MOVIES;
            case SERIES -> SearchScope.SERIES;
            case ALL -> SearchScope.ALL;
        };
        List<CatalogSearchHit> externalHits = includeTmdb
                ? externalSearchPort.searchByText(normalizedQuery, scope, limit)
                : List.of();

        List<CatalogSearchItem> capped;
        if (!includeTmdb || externalHits.isEmpty()) {
            List<CatalogSearchItem> localItems = new ArrayList<>(Math.min(localHits.size(), limit));
            for (LocalSearchHit hit : localHits) {
                if (localItems.size() >= limit) {
                    break;
                }
                localItems.add(fromLocal(hit));
            }
            capped = localItems;
        } else {
            String lowerQuery = normalizedQuery.toLowerCase(Locale.ROOT);
            String quoted = Pattern.quote(lowerQuery);
            Pattern startsWordPattern = Pattern.compile("(?iu)^" + quoted + "($|[^\\p{L}\\p{N}])");
            Pattern wordPattern = Pattern.compile("(?iu)(^|[^\\p{L}\\p{N}])" + quoted + "($|[^\\p{L}\\p{N}])");

            Map<String, RankedCandidate> merged = new LinkedHashMap<>();
            List<RankedCandidate> localWithoutTmdbId = new ArrayList<>();

            for (LocalSearchHit hit : localHits) {
                CatalogSearchItem item = fromLocal(hit);
                int tier = hit.matchTier() != null
                        ? hit.matchTier()
                        : titleMatchTier(item, lowerQuery, startsWordPattern, wordPattern);
                RankedCandidate candidate = new RankedCandidate(item, tier);
                if (hit.tmdbId() != null && hit.tmdbId() > 0) {
                    merged.put(dedupKey(hit.tmdbId(), hit.mediaType()), candidate);
                } else {
                    localWithoutTmdbId.add(candidate);
                }
            }

            for (CatalogSearchHit hit : externalHits) {
                if (hit.externalId() <= 0 || hit.mediaType() == null || !matchesTypeFilter(hit.mediaType(), effectiveType)) {
                    continue;
                }
                String key = dedupKey(hit.externalId(), hit.mediaType());
                if (!merged.containsKey(key)) {
                    CatalogSearchItem item = fromExternal(hit);
                    int tier = titleMatchTier(item, lowerQuery, startsWordPattern, wordPattern);
                    merged.put(key, new RankedCandidate(item, tier));
                }
            }

            List<RankedCandidate> combined = new ArrayList<>(merged.size() + localWithoutTmdbId.size());
            combined.addAll(merged.values());
            combined.addAll(localWithoutTmdbId);
            combined.sort(rankComparator());

            int take = Math.min(combined.size(), limit);
            List<CatalogSearchItem> ordered = new ArrayList<>(take);
            for (int i = 0; i < take; i++) {
                ordered.add(combined.get(i).item());
            }
            capped = ordered;
        }

        capped = enrichUserContext(catalogSearchReadPort, actorId, capped);

        boolean tmdbMerged = includeTmdb && !externalHits.isEmpty();
        int localReturnedCount = 0;
        for (CatalogSearchItem item : capped) {
            if (item.inLocalCatalog()) {
                localReturnedCount++;
            }
        }
        boolean hasMore = tmdbMerged
                ? (localPage.hasMore() || localReturnedCount < localHits.size())
                : localPage.hasMore();
        int offsetAdvance = tmdbMerged ? localReturnedCount : limit;
        Integer nextOffset = hasMore ? offset + offsetAdvance : null;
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

    static List<CatalogSearchItem> enrichUserContext(
            CatalogSearchReadPort catalogSearchReadPort,
            UserId actorId,
            List<CatalogSearchItem> items
    ) {
        if (actorId == null || items == null || items.isEmpty()) {
            return items;
        }
        List<MediaId> localIds = items.stream()
                .map(CatalogSearchItem::mediaId)
                .filter(Objects::nonNull)
                .toList();
        if (localIds.isEmpty()) {
            return items;
        }
        Map<MediaId, List<WatchlistId>> membership =
                catalogSearchReadPort.findOwnedWatchlistsContaining(actorId, localIds);
        Map<MediaId, BigDecimal> ratings =
                catalogSearchReadPort.findUserRatings(actorId, localIds);
        List<CatalogSearchItem> enriched = new ArrayList<>(items.size());
        for (CatalogSearchItem item : items) {
            if (item.mediaId() != null) {
                List<WatchlistId> listIds = membership.getOrDefault(item.mediaId(), List.of());
                BigDecimal userRating = ratings.get(item.mediaId());
                enriched.add(item.withUserContext(listIds, userRating));
            } else {
                enriched.add(item);
            }
        }
        return enriched;
    }

    static CatalogSearchItem fromLocal(LocalSearchHit hit) {
        return new CatalogSearchItem(
                hit.mediaId(),
                hit.tmdbId(),
                hit.mediaType(),
                hit.title(),
                hit.originalTitle(),
                hit.director(),
                hit.releaseYear(),
                hit.runtimeMinutes(),
                hit.posterPath(),
                hit.imdbRating(),
                hit.tmdbRating(),
                hit.appRating(),
                hit.appRatingCount(),
                null,
                hit.popularity(),
                hit.overview(),
                hit.genres() == null ? List.of() : List.copyOf(hit.genres()),
                true,
                List.of()
        );
    }

    private static CatalogSearchItem fromExternal(CatalogSearchHit hit) {
        return new CatalogSearchItem(
                null,
                hit.externalId(),
                hit.mediaType(),
                hit.title(),
                hit.originalTitle(),
                null,
                hit.releaseYear(),
                null,
                hit.posterPath(),
                null,
                hit.externalRating(),
                null,
                null,
                null,
                hit.popularity(),
                hit.overview(),
                List.of(),
                false,
                List.of()
        );
    }

    private static Comparator<RankedCandidate> rankComparator() {
        return Comparator
                .comparingInt(RankedCandidate::tier)
                .thenComparing(
                        (RankedCandidate candidate) -> candidate.item().popularity() == null
                                ? BigDecimal.ZERO
                                : candidate.item().popularity(),
                        Comparator.reverseOrder()
                )
                .thenComparing((RankedCandidate candidate) -> candidate.item().inLocalCatalog(), Comparator.reverseOrder())
                .thenComparing((RankedCandidate candidate) -> candidate.item().title(), String.CASE_INSENSITIVE_ORDER);
    }

    private static int titleMatchTier(
            CatalogSearchItem item,
            String lowerQuery,
            Pattern startsWordPattern,
            Pattern wordPattern
    ) {
        String title = item.title() == null ? "" : item.title().toLowerCase(Locale.ROOT);
        String original = item.originalTitle() == null ? "" : item.originalTitle().toLowerCase(Locale.ROOT);
        if (title.equals(lowerQuery) || (!original.isEmpty() && original.equals(lowerQuery))) {
            return 0;
        }
        if (startsWordPattern.matcher(title).find() || (!original.isEmpty() && startsWordPattern.matcher(original).find())) {
            return 1;
        }
        if (wordPattern.matcher(title).find() || (!original.isEmpty() && wordPattern.matcher(original).find())) {
            return 2;
        }
        if (title.startsWith(lowerQuery) || (!original.isEmpty() && original.startsWith(lowerQuery))) {
            return 3;
        }
        if (title.contains(lowerQuery) || (!original.isEmpty() && original.contains(lowerQuery))) {
            return 5;
        }
        return 7;
    }

    private record RankedCandidate(CatalogSearchItem item, int tier) {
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
            String director,
            Integer releaseYear,
            Integer runtimeMinutes,
            String posterPath,
            BigDecimal imdbRating,
            BigDecimal tmdbRating,
            BigDecimal appRating,
            Integer appRatingCount,
            BigDecimal userRating,
            BigDecimal popularity,
            String overview,
            List<String> genres,
            boolean inLocalCatalog,
            List<WatchlistId> inOwnedWatchlistIds
    ) {
        public CatalogSearchItem(
                MediaId mediaId,
                Long tmdbId,
                MediaType mediaType,
                String title,
                String originalTitle,
                Integer releaseYear,
                Integer runtimeMinutes,
                String posterPath,
                BigDecimal imdbRating,
                BigDecimal tmdbRating,
                BigDecimal appRating,
                Integer appRatingCount,
                BigDecimal userRating,
                BigDecimal popularity,
                String overview,
                List<String> genres,
                boolean inLocalCatalog,
                List<WatchlistId> inOwnedWatchlistIds
        ) {
            this(
                    mediaId,
                    tmdbId,
                    mediaType,
                    title,
                    originalTitle,
                    null,
                    releaseYear,
                    runtimeMinutes,
                    posterPath,
                    imdbRating,
                    tmdbRating,
                    appRating,
                    appRatingCount,
                    userRating,
                    popularity,
                    overview,
                    genres,
                    inLocalCatalog,
                    inOwnedWatchlistIds
            );
        }

        public CatalogSearchItem(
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
            this(
                    mediaId,
                    tmdbId,
                    mediaType,
                    title,
                    originalTitle,
                    null,
                    releaseYear,
                    null,
                    posterPath,
                    imdbRating,
                    tmdbRating,
                    appRating,
                    appRatingCount,
                    null,
                    popularity,
                    overview,
                    genres,
                    inLocalCatalog,
                    inOwnedWatchlistIds
            );
        }

        public CatalogSearchItem withWatchlists(List<WatchlistId> watchlistIds) {
            return withUserContext(watchlistIds, userRating);
        }

        public CatalogSearchItem withUserContext(List<WatchlistId> watchlistIds, BigDecimal nextUserRating) {
            return new CatalogSearchItem(
                    mediaId,
                    tmdbId,
                    mediaType,
                    title,
                    originalTitle,
                    director,
                    releaseYear,
                    runtimeMinutes,
                    posterPath,
                    imdbRating,
                    tmdbRating,
                    appRating,
                    appRatingCount,
                    nextUserRating,
                    popularity,
                    overview,
                    genres == null ? List.of() : List.copyOf(genres),
                    inLocalCatalog,
                    watchlistIds == null ? List.of() : List.copyOf(watchlistIds)
            );
        }
    }
}
