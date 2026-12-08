package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.domain.valueobject.WatchlistId;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public interface CatalogSearchReadPort {
    Pattern SCOPED_FIELD_QUERY_PATTERN = Pattern.compile("^([a-zA-Z_]+):\\s*(.+)$");
    Set<String> SCOPED_FIELD_PREFIXES = Set.of(
            "tag", "genre", "person", "actor", "cast", "director", "writer",
            "composer", "cinematographer", "creator", "studio", "network",
            "collection", "franchise", "country", "lang", "language", "plot", "synopsis"
    );

    static boolean isScopedFieldQuery(String query) {
        if (query == null || query.isBlank()) {
            return false;
        }
        Matcher matcher = SCOPED_FIELD_QUERY_PATTERN.matcher(query.trim());
        if (!matcher.matches()) {
            return false;
        }
        String field = matcher.group(1).toLowerCase(Locale.ROOT);
        String rawValue = matcher.group(2).trim();
        if (rawValue.length() >= 2 && rawValue.startsWith("\"") && rawValue.endsWith("\"")) {
            rawValue = rawValue.substring(1, rawValue.length() - 1).trim();
        }
        return !rawValue.isBlank() && SCOPED_FIELD_PREFIXES.contains(field);
    }

    record LocalSearchHit(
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
            BigDecimal popularity,
            String overview,
            List<String> genres,
            Integer matchTier
    ) {
        public LocalSearchHit(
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
                Integer matchTier
        ) {
            this(
                    mediaId,
                    tmdbId,
                    mediaType,
                    title,
                    originalTitle,
                    releaseYear,
                    null,
                    posterPath,
                    imdbRating,
                    tmdbRating,
                    appRating,
                    appRatingCount,
                    popularity,
                    overview,
                    genres,
                    matchTier
            );
        }

        public LocalSearchHit(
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
                List<String> genres
        ) {
            this(
                    mediaId,
                    tmdbId,
                    mediaType,
                    title,
                    originalTitle,
                    releaseYear,
                    null,
                    posterPath,
                    imdbRating,
                    tmdbRating,
                    appRating,
                    appRatingCount,
                    popularity,
                    overview,
                    genres,
                    null
            );
        }
    }

    enum MediaTypeFilter {
        ALL,
        MOVIE,
        SERIES;

        public static MediaTypeFilter fromParam(String raw) {
            if (raw == null || raw.isBlank()) {
                return ALL;
            }
            return switch (raw.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "movie", "movies" -> MOVIE;
                case "tv", "series" -> SERIES;
                case "all" -> ALL;
                default -> throw new IllegalArgumentException("Unsupported media type filter: " + raw);
            };
        }
    }

    record LocalBrowsePage(
            List<LocalSearchHit> hits,
            boolean hasMore
    ) {
    }

    record CatalogFilterContext(
            FilterCriteria criteria,
            UserId actorId,
            RegionCode effectiveWatchRegion,
            Set<UserSubscription> effectiveSubscriptions,
            ScoreSourcePreference scoreSourcePreference
    ) {
    }

    LocalBrowsePage browseLocalCatalog(MediaTypeFilter typeFilter, int offset, int limit);

    default LocalBrowsePage browseLocalCatalog(
            MediaTypeFilter typeFilter,
            CatalogFilterContext filterContext,
            int offset,
            int limit
    ) {
        return browseLocalCatalog(typeFilter, offset, limit);
    }

    default LocalBrowsePage searchLocalCatalog(String query, MediaTypeFilter typeFilter, int offset, int limit) {
        if (offset > 0) {
            return new LocalBrowsePage(List.of(), false);
        }
        return new LocalBrowsePage(searchLocalCatalog(query, typeFilter, limit), false);
    }

    default LocalBrowsePage searchLocalCatalog(
            String query,
            MediaTypeFilter typeFilter,
            CatalogFilterContext filterContext,
            int offset,
            int limit
    ) {
        return searchLocalCatalog(query, typeFilter, offset, limit);
    }

    List<LocalSearchHit> searchLocalCatalog(String query, MediaTypeFilter typeFilter, int limit);

    default List<LocalSearchHit> searchLocalCatalog(String query, int limit) {
        return searchLocalCatalog(query, MediaTypeFilter.ALL, limit);
    }

    Map<MediaId, List<WatchlistId>> findOwnedWatchlistsContaining(UserId ownerId, Collection<MediaId> mediaIds);

    default Map<MediaId, BigDecimal> findUserRatings(UserId userId, Collection<MediaId> mediaIds) {
        return Map.of();
    }

    default List<WatchlistId> findOwnedWatchlistsContaining(UserId ownerId, MediaId mediaId) {
        if (ownerId == null || mediaId == null) {
            return List.of();
        }
        return findOwnedWatchlistsContaining(ownerId, List.of(mediaId))
                .getOrDefault(mediaId, List.of());
    }
}
