package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaType;

public interface LetterboxdLinkResolverPort {

    sealed interface ResolveOutcome permits
            ResolveOutcome.Resolved,
            ResolveOutcome.NotFound,
            ResolveOutcome.RateLimited,
            ResolveOutcome.Unavailable {

        record Resolved(Long tmdbId, MediaType mediaType, ImdbId imdbId) implements ResolveOutcome {
        }

        record NotFound() implements ResolveOutcome {
        }

        record RateLimited(int statusCode) implements ResolveOutcome {
        }

        record Unavailable(String reason) implements ResolveOutcome {
        }
    }

    ResolveOutcome resolve(String letterboxdUri);
}
