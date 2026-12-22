package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.room.SetWatchlistRoomsEnabledUseCase;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.SuggestionStatus;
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
    private final SetWatchlistRoomsEnabledUseCase setRoomsEnabled;
    private final WatchlistRoomRepository roomRepository;
    private final LiveWatchlistResolver liveWatchlistResolver;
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
        this(
                watchlistRepository,
                pinRepository,
                tagRepository,
                userRepository,
                renameWatchlist,
                changeVisibility,
                setTags,
                null,
                null,
                null,
                transactionPort
        );
    }

    public UpdateWatchlistMetadataUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            UserRepository userRepository,
            RenameWatchlistUseCase renameWatchlist,
            ChangeWatchlistVisibilityUseCase changeVisibility,
            SetWatchlistTagsUseCase setTags,
            SetWatchlistRoomsEnabledUseCase setRoomsEnabled,
            WatchlistRoomRepository roomRepository,
            TransactionPort transactionPort
    ) {
        this(
                watchlistRepository,
                pinRepository,
                tagRepository,
                userRepository,
                renameWatchlist,
                changeVisibility,
                setTags,
                setRoomsEnabled,
                roomRepository,
                null,
                transactionPort
        );
    }

    public UpdateWatchlistMetadataUseCase(
            WatchlistRepository watchlistRepository,
            WatchlistPinRepository pinRepository,
            WatchlistTagRepository tagRepository,
            UserRepository userRepository,
            RenameWatchlistUseCase renameWatchlist,
            ChangeWatchlistVisibilityUseCase changeVisibility,
            SetWatchlistTagsUseCase setTags,
            SetWatchlistRoomsEnabledUseCase setRoomsEnabled,
            WatchlistRoomRepository roomRepository,
            LiveWatchlistResolver liveWatchlistResolver,
            TransactionPort transactionPort
    ) {
        this.watchlistRepository = Objects.requireNonNull(watchlistRepository);
        this.pinRepository = Objects.requireNonNull(pinRepository);
        this.tagRepository = Objects.requireNonNull(tagRepository);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.renameWatchlist = Objects.requireNonNull(renameWatchlist);
        this.changeVisibility = Objects.requireNonNull(changeVisibility);
        this.setTags = Objects.requireNonNull(setTags);
        this.setRoomsEnabled = setRoomsEnabled;
        this.roomRepository = roomRepository;
        this.liveWatchlistResolver = liveWatchlistResolver;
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
        return execute(actorId, watchlistId, name, visibility, updateTags, tagSlugs, tagLinks, null);
    }

    public WatchlistSummary execute(
            UserId actorId,
            WatchlistId watchlistId,
            String name,
            WatchlistVisibility visibility,
            boolean updateTags,
            List<String> tagSlugs,
            List<SetWatchlistTagsUseCase.TagLinkInput> tagLinks,
            Boolean roomsEnabled
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(watchlistId, "watchlistId must not be null");
        if (name == null && visibility == null && !updateTags && roomsEnabled == null) {
            throw new IllegalArgumentException("At least one field (name, visibility, tags, or roomsEnabled) must be provided");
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
            if (roomsEnabled != null) {
                if (setRoomsEnabled != null) {
                    setRoomsEnabled.execute(actorId, watchlistId, roomsEnabled);
                } else {
                    Watchlist owned = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
                    owned.setRoomsEnabled(roomsEnabled, owned.updatedAt());
                    watchlistRepository.updateRoomsEnabled(watchlistId, roomsEnabled, owned.updatedAt());
                }
            }
            Watchlist updated = WatchlistAccess.findOwnedOrThrow(watchlistRepository, actorId, watchlistId);
            boolean pinned = pinRepository.isPinned(actorId, updated.id());
            List<Tag> tags = tagRepository.findTagsByWatchlistId(updated.id());
            List<TagLink> links = tagRepository.findTagLinksByWatchlistId(updated.id());
            String ownerName = userRepository.findNamesByIds(Set.of(actorId)).getOrDefault(actorId, "You");
            int pendingCount = roomRepository == null
                    ? 0
                    : roomRepository.countSuggestionsByWatchlist(updated.id(), SuggestionStatus.PENDING);
            WatchlistSummary summary = WatchlistSummary.from(updated, true, ownerName, pinned, tags, links)
                    .withPendingSuggestionCount(pendingCount);
            if (updated.isLiveLinked() && liveWatchlistResolver != null) {
                LiveWatchlistResolver.ResolvedLiveWatchlist resolved =
                        liveWatchlistResolver.resolve(updated.liveDefinition(), actorId);
                int itemCount = liveWatchlistResolver.countItems(resolved, updated.liveDefinition(), actorId);
                summary = summary.withLiveMetadata(
                        updated.liveDefinition().operator(),
                        resolved.sourceViews(),
                        itemCount,
                        resolved.unavailableSourceCount()
                );
            }
            return summary;
        });
    }
}
