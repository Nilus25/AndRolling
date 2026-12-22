package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.Tag;

import java.util.Objects;

public record CommunityTag(Tag tag, int voteScore, TagOrigin addedBy) {
    public CommunityTag(Tag tag, int voteScore) {
        this(tag, voteScore, tag == null ? null : tag.origin());
    }

    public CommunityTag {
        Objects.requireNonNull(tag, "tag must not be null");
        Objects.requireNonNull(addedBy, "addedBy must not be null");
    }
}
