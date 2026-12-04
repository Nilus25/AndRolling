package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Objects;

public final class SetTagCuratedAdminUseCase {
    private final UserRepository userRepository;
    private final WatchlistTagRepository tagRepository;
    private final TransactionPort transactionPort;

    public SetTagCuratedAdminUseCase(
            UserRepository userRepository,
            WatchlistTagRepository tagRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public Tag execute(UserId actorId, String rawSlug, boolean curated) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        AdminAuthorization.requireAdmin(userRepository, actorId);
        TagSlug slug = TagSlug.of(rawSlug);
        return transactionPort.inTransaction(() -> tagRepository.setTagCurated(slug, curated));
    }
}
