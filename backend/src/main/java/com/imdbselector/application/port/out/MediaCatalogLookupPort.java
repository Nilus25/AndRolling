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

    LookupOutcome lookupByImdbId(ImdbId imdbId);

    default LookupOutcome lookupByImdbId(ImdbId imdbId, MediaType preferredType) {
        return lookupByImdbId(imdbId);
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

    List<MediaItem> discoverPage(String feedName, int page, int minVotes);

    Optional<MediaItem> enrichFromOmdb(MediaItem existing);

    default Optional<OmdbEnrichment> enrichOmdb(MediaItem existing) {
        return enrichFromOmdb(existing).map(item -> new OmdbEnrichment(item, null));
    }
}
