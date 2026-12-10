package com.imdbselector.domain.valueobject;

import java.util.Objects;

public record UserTagVote(
        MediaId mediaId,
        TagSlug tagSlug,
        short vote
) {
    public UserTagVote {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(tagSlug, "tagSlug must not be null");
        if (vote != 1 && vote != -1) {
            throw new IllegalArgumentException("vote must be 1 or -1, got: " + vote);
        }
    }
}
