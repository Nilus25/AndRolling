package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class UnlinkTitleTagAdminUseCase {
    private final UserRepository userRepository;
    private final CommunityTagRepository communityTagRepository;
    private final TransactionPort transactionPort;

    public UnlinkTitleTagAdminUseCase(
            UserRepository userRepository,
            CommunityTagRepository communityTagRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.communityTagRepository = Objects.requireNonNull(
                communityTagRepository, "communityTagRepository must not be null");
        this.transactionPort = Objects.requireNonNull(transactionPort, "transactionPort must not be null");
    }

    public void execute(UserId actorId, MediaId mediaId, String rawSlug) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        AdminAuthorization.requireAdmin(userRepository, actorId);
        TagSlug slug = TagSlug.of(rawSlug);
        transactionPort.inTransaction(() -> {
            boolean removed = communityTagRepository.unlinkTagFromTitle(mediaId, slug);
            if (!removed) {
                throw new ResourceNotFoundException("Title tag link not found: " + slug.value());
            }
        });
    }
}
