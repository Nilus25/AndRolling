package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.usecase.social.SendFriendRequestUseCase;
import com.imdbselector.application.usecase.user.BackupWatchlistPlanner.WatchlistAction;
import com.imdbselector.application.usecase.user.BackupWatchlistPlanner.WatchlistImportPlan;
import com.imdbselector.application.usecase.user.UserBackupDocument.DirectWatchlistShareEntry;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.Friendship;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.FriendCode;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistShareRole;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class BackupSocialPlanner {
    private BackupSocialPlanner() {
    }

    record DirectShareTarget(
            String watchlistNameKey,
            UserId recipientUserId,
            WatchlistShareRole role
    ) {
    }

    record SocialPlan(
            FriendCode nextFriendCode,
            List<Friendship> toAccept,
            List<UserId> toRequest,
            int friendsSkipped,
            List<DirectShareTarget> directSharesToAdd,
            int directSharesSkipped
    ) {
    }

    static SocialPlan planSocial(
            User actor,
            UserBackupDocument document,
            WatchlistImportPlan watchlistPlan,
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            boolean overwriteConflicts
    ) {
        FriendCode nextFriendCode = planFriendCode(actor, document.friendCode(), userRepository, overwriteConflicts);
        if (friendshipRepository == null) {
            return new SocialPlan(
                    nextFriendCode,
                    List.of(),
                    List.of(),
                    document.friends().size(),
                    List.of(),
                    document.directWatchlistShares().size()
            );
        }

        UserId actorId = actor.id();
        long acceptedCount = friendshipRepository.countAcceptedForUser(actorId);
        long pendingOutgoingCount = friendshipRepository.countPendingOutgoingForUser(actorId);

        Set<UserId> effectiveAcceptedFriendIds = new LinkedHashSet<>(friendshipRepository.findAcceptedFriendIds(actorId));
        Map<String, UserId> acceptedFriendIdByLowerName = new HashMap<>();
        if (!effectiveAcceptedFriendIds.isEmpty()) {
            Map<UserId, String> existingFriendNames = userRepository.findNamesByIds(effectiveAcceptedFriendIds);
            for (Map.Entry<UserId, String> entry : existingFriendNames.entrySet()) {
                if (entry.getValue() != null) {
                    acceptedFriendIdByLowerName.put(entry.getValue().toLowerCase(Locale.ROOT), entry.getKey());
                }
            }
        }

        List<Friendship> toAccept = new ArrayList<>();
        List<UserId> toRequest = new ArrayList<>();
        Set<UserId> seenTargets = new HashSet<>();
        int friendsSkipped = 0;

        for (String rawFriendName : document.friends()) {
            if (rawFriendName == null || rawFriendName.isBlank()) {
                continue;
            }
            Optional<User> targetOpt = userRepository.findByNameIgnoreCase(rawFriendName.trim())
                    .filter(candidate -> candidate.passwordHash() != null);
            if (targetOpt.isEmpty()) {
                friendsSkipped++;
                continue;
            }
            User target = targetOpt.get();
            if (target.id().equals(actorId) || !seenTargets.add(target.id())) {
                friendsSkipped++;
                continue;
            }
            Optional<Friendship> existingOpt = friendshipRepository.findBetween(actorId, target.id());
            if (existingOpt.isPresent()) {
                Friendship existing = existingOpt.get();
                if (existing.isAccepted()) {
                    effectiveAcceptedFriendIds.add(target.id());
                    acceptedFriendIdByLowerName.put(target.name().toLowerCase(Locale.ROOT), target.id());
                } else if (existing.isIncomingFor(actorId)) {
                    if (acceptedCount < SendFriendRequestUseCase.MAX_FRIENDS
                            && friendshipRepository.countAcceptedForUser(target.id()) < SendFriendRequestUseCase.MAX_FRIENDS) {
                        toAccept.add(existing);
                        acceptedCount++;
                        effectiveAcceptedFriendIds.add(target.id());
                        acceptedFriendIdByLowerName.put(target.name().toLowerCase(Locale.ROOT), target.id());
                    } else {
                        friendsSkipped++;
                    }
                } else {
                    friendsSkipped++;
                }
                continue;
            }

            if (acceptedCount < SendFriendRequestUseCase.MAX_FRIENDS
                    && pendingOutgoingCount < SendFriendRequestUseCase.MAX_PENDING_SENT) {
                toRequest.add(target.id());
                pendingOutgoingCount++;
            } else {
                friendsSkipped++;
            }
        }

        if (directShareRepository == null) {
            return new SocialPlan(
                    nextFriendCode,
                    List.copyOf(toAccept),
                    List.copyOf(toRequest),
                    friendsSkipped,
                    List.of(),
                    document.directWatchlistShares().size()
            );
        }

        Map<String, WatchlistId> ownedByLowerName = new LinkedHashMap<>();
        for (Watchlist existingOwned : watchlistRepository.findByOwner(actorId)) {
            if (!existingOwned.isDeleted() && !existingOwned.official()) {
                ownedByLowerName.put(existingOwned.name().toLowerCase(Locale.ROOT), existingOwned.id());
            }
        }
        Set<String> plannedWatchlistNames = new HashSet<>(ownedByLowerName.keySet());
        for (WatchlistAction action : watchlistPlan.actions()) {
            plannedWatchlistNames.add(action.name().toLowerCase(Locale.ROOT));
        }

        Map<String, WatchlistShareRole> existingShareRoleByKey = new HashMap<>();
        Map<WatchlistId, String> ownedNameById = new HashMap<>();
        for (Map.Entry<String, WatchlistId> entry : ownedByLowerName.entrySet()) {
            ownedNameById.put(entry.getValue(), entry.getKey());
        }
        for (DirectWatchlistShare share : directShareRepository.findBySharedBy(actorId)) {
            String listKey = ownedNameById.get(share.watchlistId());
            if (listKey != null) {
                existingShareRoleByKey.put(listKey + "|" + share.recipientUserId().value(), share.role());
            }
        }

        List<DirectShareTarget> directSharesToAdd = new ArrayList<>();
        Set<String> plannedShareKeys = new HashSet<>();
        int directSharesSkipped = 0;

        for (DirectWatchlistShareEntry entry : document.directWatchlistShares()) {
            if (entry == null
                    || entry.watchlistName() == null || entry.watchlistName().isBlank()
                    || entry.recipientUsername() == null || entry.recipientUsername().isBlank()) {
                directSharesSkipped++;
                continue;
            }
            WatchlistShareRole desiredRole;
            try {
                desiredRole = WatchlistShareRole.fromStringOrDefault(entry.role(), WatchlistShareRole.VIEWER);
            } catch (IllegalArgumentException ex) {
                directSharesSkipped++;
                continue;
            }
            String listKey = entry.watchlistName().trim().toLowerCase(Locale.ROOT);
            String recipientKey = entry.recipientUsername().trim().toLowerCase(Locale.ROOT);
            UserId recipientId = acceptedFriendIdByLowerName.get(recipientKey);
            if (recipientId == null || !plannedWatchlistNames.contains(listKey)) {
                directSharesSkipped++;
                continue;
            }
            String dedupKey = listKey + "|" + recipientId.value();
            if (!plannedShareKeys.add(dedupKey)) {
                continue;
            }
            WatchlistShareRole existingRole = existingShareRoleByKey.get(dedupKey);
            if (existingRole != null && (!overwriteConflicts || existingRole == desiredRole)) {
                continue;
            }
            directSharesToAdd.add(new DirectShareTarget(listKey, recipientId, desiredRole));
        }

        return new SocialPlan(
                nextFriendCode,
                List.copyOf(toAccept),
                List.copyOf(toRequest),
                friendsSkipped,
                List.copyOf(directSharesToAdd),
                directSharesSkipped
        );
    }

    static void applySocialPlan(
            User actor,
            SocialPlan plan,
            UserRepository userRepository,
            WatchlistRepository watchlistRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            Instant now
    ) {
        UserId actorId = actor.id();
        if (plan.nextFriendCode() != null) {
            userRepository.updateFriendCode(actorId, plan.nextFriendCode());
        }
        if (friendshipRepository != null) {
            for (Friendship incoming : plan.toAccept()) {
                incoming.accept(actorId, now);
                friendshipRepository.save(incoming);
            }
            for (UserId targetId : plan.toRequest()) {
                friendshipRepository.save(Friendship.request(actorId, targetId, now));
            }
        }
        if (directShareRepository != null && !plan.directSharesToAdd().isEmpty()) {
            Map<String, Watchlist> ownedByLowerName = new HashMap<>();
            for (Watchlist owned : watchlistRepository.findByOwner(actorId)) {
                if (!owned.isDeleted() && !owned.official()) {
                    ownedByLowerName.put(owned.name().toLowerCase(Locale.ROOT), owned);
                }
            }
            for (DirectShareTarget target : plan.directSharesToAdd()) {
                Watchlist owned = ownedByLowerName.get(target.watchlistNameKey());
                if (owned == null || !owned.canBeDirectlySharedBy(actorId)) {
                    continue;
                }
                if (owned.isLiveLinked() && target.role() == WatchlistShareRole.EDITOR) {
                    continue;
                }
                directShareRepository.share(new DirectWatchlistShare(
                        owned.id(),
                        target.recipientUserId(),
                        actorId,
                        target.role(),
                        now
                ));
            }
        }
    }

    private static FriendCode planFriendCode(
            User actor,
            String rawCode,
            UserRepository userRepository,
            boolean overwriteConflicts
    ) {
        if (rawCode == null || rawCode.isBlank()) {
            return null;
        }
        Optional<FriendCode> parsedOpt = FriendCode.tryParse(rawCode);
        if (parsedOpt.isEmpty()) {
            return null;
        }
        FriendCode candidate = parsedOpt.get();
        if (candidate.equals(actor.friendCode())) {
            return null;
        }
        if (actor.friendCode() != null && !overwriteConflicts) {
            return null;
        }
        Optional<User> owner = userRepository.findByFriendCode(candidate);
        if (owner.isPresent() && !owner.get().id().equals(actor.id())) {
            return null;
        }
        return candidate;
    }
}
