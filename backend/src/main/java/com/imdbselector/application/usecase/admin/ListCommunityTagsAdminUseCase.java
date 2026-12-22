package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.CommunityTagRepository.AdminModerationPage;
import com.imdbselector.application.port.out.CommunityTagRepository.ModerationStatusFilter;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Locale;
import java.util.Objects;

public final class ListCommunityTagsAdminUseCase {
    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 100;

    private final UserRepository userRepository;
    private final CommunityTagRepository communityTagRepository;

    public ListCommunityTagsAdminUseCase(
            UserRepository userRepository,
            CommunityTagRepository communityTagRepository
    ) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.communityTagRepository = Objects.requireNonNull(
                communityTagRepository, "communityTagRepository must not be null");
    }

    public AdminModerationPage execute(
            UserId actorId,
            String rawSource,
            String rawStatus,
            String query,
            Integer requestedLimit,
            Integer requestedOffset
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        AdminAuthorization.requireAdmin(userRepository, actorId);

        TagOrigin optionalOrigin = parseOptionalOrigin(rawSource);
        ModerationStatusFilter statusFilter = ModerationStatusFilter.fromParam(rawStatus);
        int limit = requestedLimit == null
                ? DEFAULT_LIMIT
                : Math.max(1, Math.min(requestedLimit, MAX_LIMIT));
        int offset = requestedOffset == null ? 0 : Math.max(0, requestedOffset);
        String cleanedQuery = query == null ? "" : query.trim();
        if (cleanedQuery.length() > 64) {
            cleanedQuery = cleanedQuery.substring(0, 64);
        }
        return communityTagRepository.listModerationQueue(optionalOrigin, statusFilter, cleanedQuery, limit, offset);
    }

    private static TagOrigin parseOptionalOrigin(String rawSource) {
        if (rawSource == null || rawSource.isBlank() || "ALL".equalsIgnoreCase(rawSource.trim())) {
            return null;
        }
        try {
            return TagOrigin.valueOf(rawSource.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid source filter: " + rawSource);
        }
    }
}
