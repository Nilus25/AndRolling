package com.imdbselector.application.usecase.tag;

import com.imdbselector.domain.valueobject.TagOrigin;

import java.util.Objects;

public record TitleTagView(
        String slug,
        String label,
        TagOrigin source,
        int voteScore,
        short userVote,
        boolean hidden
) {
    public TitleTagView {
        Objects.requireNonNull(slug, "slug must not be null");
        Objects.requireNonNull(label, "label must not be null");
        Objects.requireNonNull(source, "source must not be null");
        if (userVote != -1 && userVote != 0 && userVote != 1) {
            throw new IllegalArgumentException("userVote must be -1, 0, or 1");
        }
    }
}
