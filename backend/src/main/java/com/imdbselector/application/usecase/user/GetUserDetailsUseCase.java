package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.UserId;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class GetUserDetailsUseCase {
    private final UserRepository userRepository;
    private final MediaItemRepository mediaItemRepository;

    public GetUserDetailsUseCase(UserRepository userRepository, MediaItemRepository mediaItemRepository) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
    }

    public UserDetails execute(UserId userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId.value()));
        MediaItem lastGenerated = user.lastGeneratedMediaId() == null
                ? null
                : mediaItemRepository.findById(user.lastGeneratedMediaId()).orElse(null);

        Set<MediaId> allIds = new LinkedHashSet<>(user.seenMediaIds());
        allIds.addAll(user.inProgressMediaIds());
        Map<MediaId, MediaItem> byId = mediaItemRepository.findByIds(allIds).stream()
                .collect(Collectors.toMap(MediaItem::id, item -> item, (a, b) -> a));
        List<MediaItem> seenItems = user.seenMediaIds().stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .toList();
        List<MediaItem> inProgressItems = user.inProgressMediaIds().stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .toList();

        return new UserDetails(user, lastGenerated, seenItems, inProgressItems);
    }
}
