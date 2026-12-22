package com.imdbselector.application.usecase.tag;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.CommunityTagRepository.TagSearchOption;

import java.util.List;
import java.util.Objects;

public final class SearchCommunityTagsUseCase {
    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 25;

    private final CommunityTagRepository communityTagRepository;

    public SearchCommunityTagsUseCase(CommunityTagRepository communityTagRepository) {
        this.communityTagRepository = Objects.requireNonNull(
                communityTagRepository, "communityTagRepository must not be null");
    }

    public List<TagSearchOption> execute(String query, Integer requestedLimit) {
        int effectiveLimit = requestedLimit == null
                ? DEFAULT_LIMIT
                : Math.max(1, Math.min(requestedLimit, MAX_LIMIT));
        String cleaned = query == null ? "" : query.trim();
        if (cleaned.length() > 64) {
            cleaned = cleaned.substring(0, 64);
        }
        return communityTagRepository.searchCommunityTags(cleaned, effectiveLimit);
    }
}
