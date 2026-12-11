package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.MediaType;

import java.math.BigDecimal;
import java.util.List;

public interface CatalogExternalSearchPort {

    enum SearchScope {
        ALL(true, true),
        MOVIES(true, false),
        SERIES(false, true);

        private final boolean movies;
        private final boolean series;

        SearchScope(boolean movies, boolean series) {
            this.movies = movies;
            this.series = series;
        }

        public boolean includesMovies() {
            return movies;
        }

        public boolean includesSeries() {
            return series;
        }

        public static SearchScope of(boolean includeMovies, boolean includeSeries) {
            if (includeMovies && includeSeries) {
                return ALL;
            }
            if (includeMovies) {
                return MOVIES;
            }
            if (includeSeries) {
                return SERIES;
            }
            throw new IllegalArgumentException("At least one media type must be included in search scope");
        }

        public static SearchScope forExpectedType(MediaType expectedType) {
            if (expectedType == null) {
                return ALL;
            }
            return expectedType.isEpisodic() ? SERIES : MOVIES;
        }
    }

    record CatalogSearchHit(
            long externalId,
            MediaType mediaType,
            String title,
            String originalTitle,
            Integer releaseYear,
            String posterPath,
            BigDecimal externalRating,
            BigDecimal popularity,
            String overview
    ) {
    }

    sealed interface SearchOutcome permits
            SearchOutcome.Hits,
            SearchOutcome.RateLimited,
            SearchOutcome.Unavailable {

        record Hits(List<CatalogSearchHit> hits) implements SearchOutcome {
        }

        record RateLimited(int retryAfterSeconds) implements SearchOutcome {
        }

        record Unavailable(String reason) implements SearchOutcome {
        }
    }

    default List<CatalogSearchHit> searchByText(String query, int limit) {
        return searchByText(query, SearchScope.ALL, limit);
    }

    default List<CatalogSearchHit> searchByText(String query, SearchScope scope, int limit) {
        return List.of();
    }

    default SearchOutcome searchByTitleAndYear(
            String query,
            Integer releaseYear,
            SearchScope scope,
            int limit
    ) {
        return new SearchOutcome.Hits(searchByText(query, scope, limit));
    }
}
