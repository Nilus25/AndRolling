package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.Tag;

import java.util.Objects;

public record CommunityTag(Tag tag, int voteScore) {
    public CommunityTag {
        Objects.requireNonNull(tag, "tag must not be null");
    }
}
