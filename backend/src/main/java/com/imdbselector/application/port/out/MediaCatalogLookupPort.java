package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;

import java.util.List;
import java.util.Optional;

public interface MediaCatalogLookupPort {

    sealed interface LookupOutcome permits
            LookupOutcome.Found,
            LookupOutcome.UnsupportedMediaType,
            LookupOutcome.NotFound,
            LookupOutcome.RateLimited,
            LookupOutcome.Unavailable {

        record Found(MediaItem item) implements LookupOutcome {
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

    LookupOutcome lookupByImdbId(ImdbId imdbId);

    default LookupOutcome lookupByImdbId(ImdbId imdbId, MediaType preferredType) {
        return lookupByImdbId(imdbId);
    }

    List<MediaItem> discoverPage(String feedName, int page, int minVotes);

    Optional<MediaItem> enrichFromOmdb(MediaItem existing);
}
