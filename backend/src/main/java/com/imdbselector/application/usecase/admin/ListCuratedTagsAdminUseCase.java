package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.UserId;

import java.util.List;
import java.util.Objects;

public final class ListCuratedTagsAdminUseCase {
    private final UserRepository userRepository;
    private final WatchlistTagRepository tagRepository;

    public ListCuratedTagsAdminUseCase(
            UserRepository userRepository,
            WatchlistTagRepository tagRepository
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
    }

    public List<Tag> execute(UserId actorId) {
        AdminAuthorization.requireAdmin(userRepository, actorId);
        return tagRepository.findCuratedTags();
    }
}
