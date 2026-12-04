package com.imdbselector.application.usecase.admin;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;

import java.util.Locale;
import java.util.Objects;

public final class AddCuratedTagAdminUseCase {
    private static final int MAX_LABEL_LENGTH = 64;

    private final UserRepository userRepository;
    private final WatchlistTagRepository tagRepository;
    private final TransactionPort transactionPort;

    public AddCuratedTagAdminUseCase(
            UserRepository userRepository,
            WatchlistTagRepository tagRepository,
            TransactionPort transactionPort
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public Tag execute(UserId actorId, String rawLabel) {
        return execute(actorId, rawLabel, true);
    }

    public Tag execute(UserId actorId, String rawLabel, boolean curated) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        AdminAuthorization.requireAdmin(userRepository, actorId);
        if (rawLabel == null || rawLabel.trim().isEmpty()) {
            throw new IllegalArgumentException("Tag label must not be blank");
        }
        String label = rawLabel.trim().toLowerCase(Locale.ROOT);
        if (label.length() > MAX_LABEL_LENGTH) {
            throw new IllegalArgumentException("Tag label must be at most " + MAX_LABEL_LENGTH + " characters");
        }
        TagSlug slug = toSlug(label);
        return transactionPort.inTransaction(() -> tagRepository.upsertTag(slug, label, curated));
    }

    private static TagSlug toSlug(String label) {
        String normalized = label.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Tag label must contain alphanumeric characters");
        }
        if (normalized.length() > TagSlug.MAX_LENGTH) {
            normalized = normalized.substring(0, TagSlug.MAX_LENGTH).replaceAll("-+$", "");
        }
        return TagSlug.of(normalized);
    }
}
