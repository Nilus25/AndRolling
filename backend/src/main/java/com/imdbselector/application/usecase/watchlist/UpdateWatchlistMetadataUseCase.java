package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class UpdateWatchlistMetadataUseCase {
    private final WatchlistRepository watchlistRepository;
    private final WatchlistPinRepository pinRepository;
    private final WatchlistTagRepository tagRepository;
    private final UserRepository userRepository;
    private final RenameWatchlistUseCase renameWatchlist;
    private final ChangeWatchlistVisibilityUseCase changeVisibility;
    private final SetWatchlistTagsUseCase setTags;
    private final TransactionPort transactionPort;

    public UpdateWatchlistMetadataUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            UserRepository userRepository,
            RenameWatchlistUseCase renameWatchlist,
            ChangeWatchlistVisibilityUseCase changeVisibility,
            SetWatchlistTagsUseCase setTags,
            TransactionPort transactionPort
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.renameWatchlist = Objects.requireNonNull(renameWatchlist);
        this.changeVisibility = Objects.requireNonNull(changeVisibility);
        this.setTags = Objects.requireNonNull(setTags);
        this.transactionPort = Objects.requireNonNull(transactionPort);
    }

    public WatchlistSummary execute(
            UserId actorId,
            WatchlistId watchlistId,
            String name,
            WatchlistVisibility visibility,
            boolean updateTags,
            List<String> tagSlugs,
            List<SetWatchlistTagsUseCase.TagLinkInput> tagLinks
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        if (name == null && visibility == null && !updateTags) {
            throw new IllegalArgumentException("At least one field (name, visibility, or tags) must be provided");
        }
        return transactionPort.inTransaction(() -> {
            if (name != null) {
                renameWatchlist.execute(actorId, watchlistId, name);
            }
            if (visibility != null) {
                changeVisibility.execute(actorId, watchlistId, visibility);
            }
            if (updateTags) {
                setTags.executeWithLinks(actorId, watchlistId, tagSlugs, tagLinks);
            }
            Watchlist updated = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            boolean pinned = pinRepository.isPinned(actorId, updated.id());
            List<Tag> tags = tagRepository.findTagsByWatchlistId(updated.id());
            List<TagLink> links = tagRepository.findTagLinksByWatchlistId(updated.id());
            String ownerName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "You");
            return WatchlistSummary.from(updated, true, ownerName, pinned, tags, links);
        });
    }
}
