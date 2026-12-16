package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistRoomRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.room.CreateWatchlistCommentUseCase;
import com.imdbselector.application.usecase.room.CreateWatchlistSuggestionUseCase;
import com.imdbselector.application.usecase.user.BackupWatchlistPlanner.WatchlistAction;
import com.imdbselector.application.usecase.user.BackupWatchlistPlanner.WatchlistImportPlan;
import com.imdbselector.application.usecase.user.UserBackupDocument.RoomCommentEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.RoomSuggestionEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.RoomSuggestionVoteEntry;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.model.WatchlistComment;
import com.imdbselector.domain.model.WatchlistSuggestion;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.RoomCommentBody;
import com.imdbselector.domain.valueobject.SuggestionNote;
import com.imdbselector.domain.valueobject.SuggestionStatus;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistCommentId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistSuggestionId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class BackupRoomPlanner {
    private BackupRoomPlanner() {
    }

    record PlannedComment(
            WatchlistId existingWatchlistId,
            String ownedWatchlistNameKey,
            RoomCommentBody body,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    record PlannedSuggestion(
            WatchlistId existingWatchlistId,
            String ownedWatchlistNameKey,
            MediaId mediaId,
            SuggestionNote note,
            Instant createdAt
    ) {
    }

    record RoomPlan(
            List<PlannedComment> commentsToAdd,
            List<PlannedSuggestion> suggestionsToAdd,
            List<WatchlistSuggestionId> votesToAdd,
            int skippedCount
    ) {
        static final RoomPlan EMPTY = new RoomPlan(List.of(), List.of(), List.of(), 0);
    }

    static RoomPlan planRooms(
            User actor,
            UserBackupDocument document,
            Map<String, MediaItem> resolvedByKey,
            WatchlistImportPlan watchlistPlan,
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            WatchlistRoomRepository roomRepository,
            Instant now
    ) {
        if (roomRepository == null) {
            int total = document.roomComments().size()
                    + document.roomSuggestions().size()
                    + document.roomSuggestionVotes().size();
            return new RoomPlan(List.of(), List.of(), List.of(), total);
        }

        UserId actorId = actor.id();
        String actorNameLower = actor.name().trim().toLowerCase(Locale.ROOT);
        String backupOwnerLower = document.username() == null || document.username().isBlank()
                ? null
                : document.username().trim().toLowerCase(Locale.ROOT);
        Set<UserId> acceptedFriendIds = friendshipRepository == null
                ? Set.of()
                : friendshipRepository.findAcceptedFriendIds(actorId);

        Map<String, Watchlist> existingOwnedByLowerName = new HashMap<>();
        for (Watchlist owned : watchlistRepository.findByOwner(actorId)) {
            if (!owned.isDeleted() && !owned.official()) {
                existingOwnedByLowerName.put(owned.name().trim().toLowerCase(Locale.ROOT), owned);
            }
        }
        Map<String, WatchlistAction> plannedOwnedByLowerName = new HashMap<>();
        for (WatchlistAction action : watchlistPlan.actions()) {
            plannedOwnedByLowerName.put(action.name().trim().toLowerCase(Locale.ROOT), action);
        }

        Map<WatchlistId, Optional<Watchlist>> watchlistCache = new HashMap<>();
        Map<WatchlistId, Boolean> directShareCache = new HashMap<>();
        Map<WatchlistId, Integer> commentCounts = new HashMap<>();
        Map<WatchlistId, Integer> pendingListCounts = new HashMap<>();
        Map<WatchlistId, Integer> pendingUserCounts = new HashMap<>();

        List<PlannedComment> commentsToAdd = new ArrayList<>();
        Set<String> plannedCommentKeys = new HashSet<>();
        int skipped = 0;

        for (RoomCommentEntry entry : document.roomComments()) {
            if (entry == null || entry.body() == null || entry.body().isBlank()) {
                skipped++;
                continue;
            }
            RoomCommentBody body;
            try {
                body = new RoomCommentBody(entry.body());
            } catch (IllegalArgumentException ex) {
                skipped++;
                continue;
            }

            ResolvedTarget target = resolveTarget(
                    entry.watchlistId(),
                    entry.watchlistName(),
                    entry.ownerName(),
                    actorId,
                    actorNameLower,
                    backupOwnerLower,
                    acceptedFriendIds,
                    existingOwnedByLowerName,
                    plannedOwnedByLowerName,
                    watchlistCache,
                    directShareCache,
                    watchlistRepository,
                    directShareRepository
            );
            if (target == null || !target.roomsEnabled()) {
                skipped++;
                continue;
            }
            String dedupKey = target.dedupKey() + "|" + body.value();
            if (!plannedCommentKeys.add(dedupKey)) {
                skipped++;
                continue;
            }
            if (target.existingWatchlist() != null) {
                WatchlistId wid = target.existingWatchlist().id();
                if (roomRepository.existsCommentByAuthorAndBody(wid, actorId, body.value())) {
                    skipped++;
                    continue;
                }
                int count = commentCounts.computeIfAbsent(wid, roomRepository::countCommentsByWatchlist);
                if (count >= CreateWatchlistCommentUseCase.MAX_COMMENTS_PER_WATCHLIST) {
                    skipped++;
                    continue;
                }
                commentCounts.put(wid, count + 1);
            }
            Instant createdAt = entry.createdAt() == null ? now : entry.createdAt();
            Instant updatedAt = entry.updatedAt() == null || entry.updatedAt().isBefore(createdAt)
                    ? createdAt
                    : entry.updatedAt();
            commentsToAdd.add(new PlannedComment(
                    target.existingWatchlist() == null ? null : target.existingWatchlist().id(),
                    target.ownedWatchlistNameKey(),
                    body,
                    createdAt,
                    updatedAt
            ));
        }

        List<PlannedSuggestion> suggestionsToAdd = new ArrayList<>();
        Set<String> plannedSuggestionKeys = new HashSet<>();

        for (RoomSuggestionEntry entry : document.roomSuggestions()) {
            if (entry == null || entry.media() == null) {
                skipped++;
                continue;
            }
            if (entry.status() != null && !entry.status().isBlank()
                    && !SuggestionStatus.PENDING.name().equalsIgnoreCase(entry.status().trim())) {
                skipped++;
                continue;
            }
            MediaItem media = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (media == null) {
                skipped++;
                continue;
            }
            SuggestionNote note;
            try {
                note = SuggestionNote.ofNullable(entry.note());
            } catch (IllegalArgumentException ex) {
                skipped++;
                continue;
            }
            ResolvedTarget target = resolveTarget(
                    entry.watchlistId(),
                    entry.watchlistName(),
                    entry.ownerName(),
                    actorId,
                    actorNameLower,
                    backupOwnerLower,
                    acceptedFriendIds,
                    existingOwnedByLowerName,
                    plannedOwnedByLowerName,
                    watchlistCache,
                    directShareCache,
                    watchlistRepository,
                    directShareRepository
            );
            if (target == null || !target.roomsEnabled()) {
                skipped++;
                continue;
            }
            if (target.plannedItems().contains(media.id())) {
                skipped++;
                continue;
            }
            String dedupKey = target.dedupKey() + "|" + media.id().value();
            if (!plannedSuggestionKeys.add(dedupKey)) {
                skipped++;
                continue;
            }
            if (target.existingWatchlist() != null) {
                WatchlistId wid = target.existingWatchlist().id();
                if (roomRepository.existsPendingSuggestion(wid, media.id())) {
                    skipped++;
                    continue;
                }
                int listCount = pendingListCounts.computeIfAbsent(
                        wid, id -> roomRepository.countSuggestionsByWatchlist(id, SuggestionStatus.PENDING));
                int userCount = pendingUserCounts.computeIfAbsent(
                        wid, id -> roomRepository.countPendingSuggestionsByUserAndWatchlist(actorId, id));
                if (listCount >= CreateWatchlistSuggestionUseCase.MAX_PENDING_SUGGESTIONS_PER_WATCHLIST
                        || userCount >= CreateWatchlistSuggestionUseCase.MAX_PENDING_SUGGESTIONS_PER_USER_PER_WATCHLIST) {
                    skipped++;
                    continue;
                }
                pendingListCounts.put(wid, listCount + 1);
                pendingUserCounts.put(wid, userCount + 1);
            }
            Instant createdAt = entry.createdAt() == null ? now : entry.createdAt();
            suggestionsToAdd.add(new PlannedSuggestion(
                    target.existingWatchlist() == null ? null : target.existingWatchlist().id(),
                    target.ownedWatchlistNameKey(),
                    media.id(),
                    note,
                    createdAt
            ));
        }

        List<WatchlistSuggestionId> votesToAdd = new ArrayList<>();
        Set<WatchlistSuggestionId> seenVoteTargets = new HashSet<>();
        List<WatchlistSuggestionId> candidateVoteIds = new ArrayList<>();
        for (RoomSuggestionVoteEntry entry : document.roomSuggestionVotes()) {
            if (entry != null && entry.suggestionId() != null) {
                WatchlistSuggestionId sid = new WatchlistSuggestionId(entry.suggestionId());
                if (seenVoteTargets.add(sid)) {
                    candidateVoteIds.add(sid);
                }
            }
        }
        Set<WatchlistSuggestionId> alreadyVoted = candidateVoteIds.isEmpty()
                ? Set.of()
                : roomRepository.findVotedSuggestionIds(actorId, candidateVoteIds);

        for (WatchlistSuggestionId sid : candidateVoteIds) {
            if (alreadyVoted.contains(sid)) {
                skipped++;
                continue;
            }
            Optional<WatchlistSuggestion> suggestionOpt = roomRepository.findSuggestionById(sid);
            if (suggestionOpt.isEmpty() || !suggestionOpt.get().isPending()) {
                skipped++;
                continue;
            }
            WatchlistSuggestion suggestion = suggestionOpt.get();
            Optional<Watchlist> wlOpt = watchlistCache.computeIfAbsent(
                    suggestion.watchlistId(), watchlistRepository::findById);
            if (wlOpt.isEmpty()) {
                skipped++;
                continue;
            }
            Watchlist wl = wlOpt.get();
            if (!wl.roomsEnabled() || !canView(wl, actorId, acceptedFriendIds, directShareCache, directShareRepository)) {
                skipped++;
                continue;
            }
            votesToAdd.add(sid);
        }

        return new RoomPlan(
                List.copyOf(commentsToAdd),
                List.copyOf(suggestionsToAdd),
                List.copyOf(votesToAdd),
                skipped
        );
    }

    static void applyRoomPlan(
            User actor,
            RoomPlan plan,
            WatchlistRepository watchlistRepository,
            WatchlistRoomRepository roomRepository,
            Instant now
    ) {
        if (roomRepository == null) {
            return;
        }
        UserId actorId = actor.id();
        Map<String, WatchlistId> ownedByLowerName = new HashMap<>();
        if (!plan.commentsToAdd().isEmpty() || !plan.suggestionsToAdd().isEmpty()) {
            for (Watchlist owned : watchlistRepository.findByOwner(actorId)) {
                if (!owned.isDeleted() && !owned.official()) {
                    ownedByLowerName.put(owned.name().trim().toLowerCase(Locale.ROOT), owned.id());
                }
            }
        }

        for (PlannedComment commentPlan : plan.commentsToAdd()) {
            WatchlistId targetId = commentPlan.existingWatchlistId() != null
                    ? commentPlan.existingWatchlistId()
                    : ownedByLowerName.get(commentPlan.ownedWatchlistNameKey());
            if (targetId != null) {
                WatchlistComment comment = new WatchlistComment(
                        WatchlistCommentId.random(),
                        targetId,
                        actorId,
                        commentPlan.body(),
                        commentPlan.createdAt(),
                        commentPlan.updatedAt()
                );
                roomRepository.saveComment(comment);
            }
        }

        for (PlannedSuggestion suggestionPlan : plan.suggestionsToAdd()) {
            WatchlistId targetId = suggestionPlan.existingWatchlistId() != null
                    ? suggestionPlan.existingWatchlistId()
                    : ownedByLowerName.get(suggestionPlan.ownedWatchlistNameKey());
            if (targetId != null && !roomRepository.existsPendingSuggestion(targetId, suggestionPlan.mediaId())) {
                WatchlistSuggestion suggestion = WatchlistSuggestion.propose(
                        targetId,
                        suggestionPlan.mediaId(),
                        actorId,
                        suggestionPlan.note(),
                        suggestionPlan.createdAt()
                );
                roomRepository.saveSuggestion(suggestion);
                roomRepository.ensureVoteAndUpdateCount(suggestion.id(), actorId, now);
            }
        }

        for (WatchlistSuggestionId suggestionId : plan.votesToAdd()) {
            roomRepository.ensureVoteAndUpdateCount(suggestionId, actorId, now);
        }
    }

    private record ResolvedTarget(
            Watchlist existingWatchlist,
            String ownedWatchlistNameKey,
            boolean roomsEnabled,
            Set<MediaId> plannedItems,
            String dedupKey
    ) {
    }

    private static ResolvedTarget resolveTarget(
            java.util.UUID rawWatchlistId,
            String rawWatchlistName,
            String rawOwnerName,
            UserId actorId,
            String actorNameLower,
            String backupOwnerLower,
            Set<UserId> acceptedFriendIds,
            Map<String, Watchlist> existingOwnedByLowerName,
            Map<String, WatchlistAction> plannedOwnedByLowerName,
            Map<WatchlistId, Optional<Watchlist>> watchlistCache,
            Map<WatchlistId, Boolean> directShareCache,
            WatchlistRepository watchlistRepository,
            WatchlistDirectShareRepository directShareRepository
    ) {
        if (rawWatchlistId != null) {
            WatchlistId wid = new WatchlistId(rawWatchlistId);
            Optional<Watchlist> found = watchlistCache.computeIfAbsent(wid, watchlistRepository::findById);
            if (found.isPresent()) {
                Watchlist wl = found.get();
                if (canView(wl, actorId, acceptedFriendIds, directShareCache, directShareRepository)) {
                    boolean roomsEnabled = wl.roomsEnabled();
                    Set<MediaId> items = new HashSet<>(wl.mediaItemIds());
                    if (wl.isOwnedBy(actorId)) {
                        WatchlistAction action = plannedOwnedByLowerName.get(wl.name().trim().toLowerCase(Locale.ROOT));
                        if (action != null) {
                            roomsEnabled = action.roomsEnabled();
                            items = new HashSet<>(action.finalItems());
                        }
                    }
                    return new ResolvedTarget(wl, null, roomsEnabled, items, "id:" + wid.value());
                }
            }
        }
        String normalizedOwnerHint = rawOwnerName == null ? null : rawOwnerName.trim().toLowerCase(Locale.ROOT);
        boolean ownedByActorHint = normalizedOwnerHint == null
                || normalizedOwnerHint.isEmpty()
                || normalizedOwnerHint.equals("you")
                || normalizedOwnerHint.equals(actorNameLower)
                || (backupOwnerLower != null && normalizedOwnerHint.equals(backupOwnerLower));
        if (ownedByActorHint && rawWatchlistName != null && !rawWatchlistName.isBlank()) {
            String nameKey = rawWatchlistName.trim().toLowerCase(Locale.ROOT);
            Watchlist existingOwned = existingOwnedByLowerName.get(nameKey);
            WatchlistAction action = plannedOwnedByLowerName.get(nameKey);
            if (existingOwned != null) {
                boolean roomsEnabled = action != null ? action.roomsEnabled() : existingOwned.roomsEnabled();
                Set<MediaId> items = action != null
                        ? new HashSet<>(action.finalItems())
                        : new HashSet<>(existingOwned.mediaItemIds());
                return new ResolvedTarget(existingOwned, nameKey, roomsEnabled, items, "id:" + existingOwned.id().value());
            }
            if (action != null) {
                return new ResolvedTarget(
                        null,
                        nameKey,
                        action.roomsEnabled(),
                        new HashSet<>(action.finalItems()),
                        "owned:" + nameKey
                );
            }
        }
        return null;
    }

    private static boolean canView(
            Watchlist watchlist,
            UserId actorId,
            Set<UserId> acceptedFriendIds,
            Map<WatchlistId, Boolean> directShareCache,
            WatchlistDirectShareRepository directShareRepository
    ) {
        if (watchlist.isDeleted()) {
            return false;
        }
        boolean isFriend = watchlist.ownerUserId() != null && acceptedFriendIds.contains(watchlist.ownerUserId());
        boolean directlyShared = directShareRepository != null
                && directShareCache.computeIfAbsent(
                        watchlist.id(),
                        id -> directShareRepository.isDirectlySharedWith(id, actorId)
                );
        return watchlist.canBeViewedBy(actorId, isFriend, directlyShared);
    }
}
