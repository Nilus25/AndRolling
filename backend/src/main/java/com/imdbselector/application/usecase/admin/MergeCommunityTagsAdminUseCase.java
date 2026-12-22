package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.CommunityTagRepository.MergeTagsResult;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class MergeCommunityTagsAdminUseCase {
    private final UserRepository userRepository;
    private final CommunityTagRepository communityTagRepository;
    private final TransactionPort transactionPort;

    public MergeCommunityTagsAdminUseCase(
            UserRepository userRepository,
            CommunityTagRepository communityTagRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.communityTagRepository = Objects.requireNonNull(
                communityTagRepository, "communityTagRepository must not be null");
        this.transactionPort = Objects.requireNonNull(transactionPort, "transactionPort must not be null");
    }

    public MergeTagsResult execute(UserId actorId, String rawSourceSlug, String rawTargetSlug) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        AdminAuthorization.requireAdmin(userRepository, actorId);
        TagSlug source = TagSlug.of(rawSourceSlug);
        TagSlug target = TagSlug.of(rawTargetSlug);
        if (source.equals(target)) {
            throw new IllegalArgumentException("Source and target tags must be different");
        }
        return transactionPort.inTransaction(() -> communityTagRepository.mergeTags(source, target));
    }
}
