package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface MediaCatalogLookupPort {

    sealed interface LookupOutcome permits
            LookupOutcome.Found,
            LookupOutcome.UnsupportedMediaType,
            LookupOutcome.NotFound,
            LookupOutcome.RateLimited,
            LookupOutcome.Unavailable {

        record Found(MediaItem item, CatalogEnrichment enrichment) implements LookupOutcome {
            public Found(MediaItem item) {
                this(item, null);
            }
        }

        record UnsupportedMediaType(String rawType) implements LookupOutcome {
        }

        record NotFound() implements LookupOutcome {
        }

        record RateLimited() implements LookupOutcome {
        }

        record Unavailable(String reason) implements LookupOutcome {
        }
    }

    record CollectionDetails(
            long tmdbCollectionId,
            String name,
            String posterPath,
            int totalParts,
            List<Long> orderedMovieTmdbIds
    ) {
    }

    record OmdbEnrichment(MediaItem item, String awardsText) {
    }

    record TmdbSearchHit(
            long tmdbId,
            MediaType mediaType,
            String title,
            String originalTitle,
            Integer releaseYear,
            String posterPath,
            BigDecimal tmdbRating,
            BigDecimal popularity,
            String overview
    ) {
    }

    sealed interface SearchOutcome permits
            SearchOutcome.Hits,
            SearchOutcome.RateLimited,
            SearchOutcome.Unavailable {

        record Hits(List<TmdbSearchHit> hits) implements SearchOutcome {
        }

        record RateLimited(int retryAfterSeconds) implements SearchOutcome {
        }

        record Unavailable(String reason) implements SearchOutcome {
        }
    }

    LookupOutcome lookupByImdbId(ImdbId imdbId);

    default LookupOutcome lookupByImdbId(ImdbId imdbId, MediaType preferredType) {
        return lookupByImdbId(imdbId);
    }

    default LookupOutcome lookupByImdbIdWithoutOmdb(ImdbId imdbId, MediaType preferredType) {
        return lookupByImdbId(imdbId, preferredType);
    }

    default LookupOutcome lookupByTmdbId(long tmdbId, MediaType mediaType) {
        return new LookupOutcome.NotFound();
    }

    default Optional<CollectionDetails> fetchCollection(long tmdbCollectionId) {
        return Optional.empty();
    }

    default List<TmdbSearchHit> searchByText(String query, int limit) {
        return List.of();
    }

    default List<TmdbSearchHit> searchByText(String query, boolean includeMovies, boolean includeTv, int limit) {
        return searchByText(query, limit);
    }

    default SearchOutcome searchByTitleAndYear(
            String query,
            Integer releaseYear,
            boolean includeMovies,
            boolean includeTv,
            int limit
    ) {
        return new SearchOutcome.Hits(searchByText(query, includeMovies, includeTv, limit));
    }

    List<MediaItem> discoverPage(String feedName, int page, int minVotes);

    Optional<MediaItem> enrichFromOmdb(MediaItem existing);

    default Optional<OmdbEnrichment> enrichOmdb(MediaItem existing) {
        return enrichFromOmdb(existing).map(item -> new OmdbEnrichment(item, null));
    }
}
