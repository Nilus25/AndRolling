package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;

import java.util.List;
import java.util.Optional;

public interface MediaCatalogLookupPort extends CatalogExternalSearchPort, CatalogDiscoveryPort, CatalogRatingEnrichmentPort {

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
            long collectionId,
            String name,
            String posterPath,
            int totalParts,
            List<Long> orderedMovieIds
    ) {
    }

    LookupOutcome lookupByImdbId(ImdbId imdbId);

    default LookupOutcome lookupByImdbId(ImdbId imdbId, MediaType preferredType) {
        return lookupByImdbId(imdbId);
    }

    default LookupOutcome lookupPrimaryByImdbId(ImdbId imdbId, MediaType preferredType) {
        return lookupByImdbId(imdbId, preferredType);
    }

    default LookupOutcome lookupByTmdbId(long externalId, MediaType mediaType) {
        return new LookupOutcome.NotFound();
    }

    default Optional<CollectionDetails> fetchCollection(long collectionId) {
        return Optional.empty();
    }
}
