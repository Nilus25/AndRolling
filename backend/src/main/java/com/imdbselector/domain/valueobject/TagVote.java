package com.imdbselector.domain.valueobject;

import java.time.Instant;
import java.util.Objects;

public record TagVote(
        MediaId mediaId,
        TagId tagId,
        UserId voter,
        VoteDirection direction,
        Instant votedAt
) {
    public TagVote {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Objects.requireNonNull(tagId, "tagId must not be null");
        Objects.requireNonNull(voter, "voter must not be null");
        Objects.requireNonNull(direction, "direction must not be null");
        Objects.requireNonNull(votedAt, "votedAt must not be null");
    }
}
