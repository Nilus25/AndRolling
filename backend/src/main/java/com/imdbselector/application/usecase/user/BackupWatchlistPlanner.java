package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.FriendshipRepository;
import com.imdbselector.application.port.out.WatchlistDirectShareRepository;
import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.user.UserBackupDocument.LiveSourceEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.TagLinkEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.WatchlistEntry;
import com.imdbselector.domain.model.DirectWatchlistShare;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.LiveWatchlistSource;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.TitleRef;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VirtualWatchlistKind;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.WatchlistTagHierarchy;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

final class BackupWatchlistPlanner {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int SHARE_CODE_BYTES = 12;

    enum WatchlistActionKind {
        CREATE,
        MERGE,
        OVERWRITE
    }

    static final class WatchlistAction {
        private final WatchlistActionKind kind;
        private final Watchlist existingWatchlist;
        private final String name;
        private final WatchlistVisibility targetVisibility;
        private final List<MediaId> finalItems;
        private final WatchlistTagHierarchy tagHierarchy;
        private final boolean pinRequested;
        private final boolean roomsEnabled;
        private final LiveWatchlistOperator liveOperator;
        private final List<LiveSourceEntry> liveSources;
        private boolean pinGranted;

        WatchlistAction(
                WatchlistActionKind kind,
                Watchlist existingWatchlist,
                String name,
                WatchlistVisibility targetVisibility,
                List<MediaId> finalItems,
                WatchlistTagHierarchy tagHierarchy,
                boolean pinRequested,
                boolean roomsEnabled,
                LiveWatchlistOperator liveOperator,
                List<LiveSourceEntry> liveSources
        ) {
            this.kind = kind;
            this.existingWatchlist = existingWatchlist;
            this.name = name;
            this.targetVisibility = targetVisibility;
            this.finalItems = finalItems;
            this.tagHierarchy = tagHierarchy;
            this.pinRequested = pinRequested;
            this.roomsEnabled = roomsEnabled;
            this.liveOperator = liveOperator;
            this.liveSources = liveSources == null ? List.of() : List.copyOf(liveSources);
        }

        boolean isLiveLinked() {
            return liveOperator != null;
        }

        LiveWatchlistOperator liveOperator() {
            return liveOperator;
        }

        List<LiveSourceEntry> liveSources() {
            return liveSources;
        }

        WatchlistActionKind kind() {
            return kind;
        }

        Watchlist existingWatchlist() {
            return existingWatchlist;
        }

        String name() {
            return name;
        }

        WatchlistVisibility targetVisibility() {
            return targetVisibility;
        }

        List<MediaId> finalItems() {
            return finalItems;
        }

        WatchlistTagHierarchy tagHierarchy() {
            return tagHierarchy;
        }

        boolean pinRequested() {
            return pinRequested;
        }

        boolean roomsEnabled() {
            return roomsEnabled;
        }

        void grantPin() {
            this.pinGranted = true;
        }

        boolean shouldPin() {
            return pinGranted;
        }
    }

    record WatchlistImportPlan(
            List<WatchlistAction> actions,
            int toCreateCount,
            int toMergeCount,
            int toOverwriteCount
    ) {
    }

    private BackupWatchlistPlanner() {
    }

    static WatchlistImportPlan planWatchlists(
            UserId actorId,
            List<WatchlistEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository,
            boolean overwriteConflicts
    ) {
        Map<String, Watchlist> existingByLowerName = new LinkedHashMap<>();
        for (Watchlist existing : watchlistRepository.findByOwner(actorId)) {
            if (!existing.isDeleted()) {
                existingByLowerName.put(existing.name().trim().toLowerCase(Locale.ROOT), existing);
            }
        }
        List<WatchlistId> existingIds = existingByLowerName.values().stream().map(Watchlist::id).toList();
        Map<WatchlistId, List<Tag>> existingTagsMap = tagRepository == null || existingIds.isEmpty()
                ? Map.of()
                : tagRepository.findTagsByWatchlistIds(existingIds);
        Map<WatchlistId, List<TagLink>> existingLinksMap = tagRepository == null || existingIds.isEmpty()
                ? Map.of()
                : tagRepository.findTagLinksByWatchlistIds(existingIds);

        List<WatchlistAction> actions = new ArrayList<>();
        Set<String> seenNewNames = new HashSet<>();
        int toCreate = 0;
        int toMerge = 0;
        int toOverwrite = 0;

        List<WatchlistEntry> orderedEntries = new ArrayList<>(entries.size());
        for (WatchlistEntry entry : entries) {
            if (entry != null && !entry.isLiveLinked()) {
                orderedEntries.add(entry);
            }
        }
        for (WatchlistEntry entry : entries) {
            if (entry != null && entry.isLiveLinked()) {
                orderedEntries.add(entry);
            }
        }

        for (WatchlistEntry entry : orderedEntries) {
            String validatedName = WatchlistName.of(entry.name()).value();
            String lowerName = validatedName.toLowerCase(Locale.ROOT);
            WatchlistVisibility targetVisibility = parseVisibility(entry.visibility());

            LiveWatchlistOperator parsedLiveOperator = null;
            List<LiveSourceEntry> liveSourceEntries = List.of();
            if (entry.isLiveLinked()) {
                Optional<LiveWatchlistOperator> maybeOp = LiveWatchlistOperator.tryFromString(entry.liveOperator());
                if (maybeOp.isEmpty()) {
                    continue;
                }
                parsedLiveOperator = maybeOp.get();
                liveSourceEntries = entry.liveSources();
                if (liveSourceEntries.size() < parsedLiveOperator.minSources()
                        || liveSourceEntries.size() > parsedLiveOperator.maxSources()) {
                    continue;
                }
            }

            List<MediaId> incomingItems = new ArrayList<>();
            if (parsedLiveOperator == null) {
                Set<MediaId> seenIncoming = new LinkedHashSet<>();
                for (TitleRef itemRef : entry.items()) {
                    MediaItem resolved = itemRef == null ? null : resolvedByKey.get(CatalogMediaResolution.keyFor(itemRef));
                    if (resolved != null && seenIncoming.add(resolved.id())) {
                        incomingItems.add(resolved.id());
                    }
                }
            }

            List<TagSlug> incomingSlugs = new ArrayList<>();
            for (String rawSlug : entry.tags()) {
                if (rawSlug != null && !rawSlug.isBlank()) {
                    incomingSlugs.add(TagSlug.of(rawSlug));
                }
            }
            List<TagLink> incomingLinks = new ArrayList<>();
            for (TagLinkEntry linkEntry : entry.tagLinks()) {
                if (linkEntry != null && linkEntry.parentSlug() != null && linkEntry.childSlug() != null) {
                    incomingLinks.add(new TagLink(TagSlug.of(linkEntry.parentSlug()), TagSlug.of(linkEntry.childSlug())));
                }
            }

            Watchlist existing = existingByLowerName.get(lowerName);
            if (existing == null && seenNewNames.add(lowerName)) {
                WatchlistTagHierarchy hierarchy = buildSafeHierarchy(incomingSlugs, incomingLinks);
                actions.add(new WatchlistAction(
                        WatchlistActionKind.CREATE,
                        null,
                        validatedName,
                        targetVisibility,
                        incomingItems,
                        hierarchy,
                        entry.pinned(),
                        entry.effectiveRoomsEnabled(),
                        parsedLiveOperator,
                        liveSourceEntries
                ));
                toCreate++;
            } else if (existing != null) {
                if (existing.isLiveLinked() != (parsedLiveOperator != null)) {
                    continue;
                }
                if (overwriteConflicts) {
                    WatchlistTagHierarchy hierarchy = buildSafeHierarchy(incomingSlugs, incomingLinks);
                    actions.add(new WatchlistAction(
                            WatchlistActionKind.OVERWRITE,
                            existing,
                            validatedName,
                            targetVisibility,
                            incomingItems,
                            hierarchy,
                            entry.pinned(),
                            entry.effectiveRoomsEnabled(),
                            parsedLiveOperator,
                            liveSourceEntries
                    ));
                    toOverwrite++;
                } else {
                    Set<MediaId> mergedSet = new LinkedHashSet<>(existing.mediaItemIds());
                    mergedSet.addAll(incomingItems);
                    List<TagSlug> existingSlugs = existingTagsMap.getOrDefault(existing.id(), List.of()).stream()
                            .map(Tag::slug)
                            .toList();
                    List<TagLink> existingLinks = existingLinksMap.getOrDefault(existing.id(), List.of());

                    List<TagSlug> mergedSlugs = new ArrayList<>(existingSlugs);
                    mergedSlugs.addAll(incomingSlugs);
                    List<TagLink> mergedLinks = new ArrayList<>(existingLinks);
                    mergedLinks.addAll(incomingLinks);

                    WatchlistTagHierarchy hierarchy = buildSafeHierarchy(mergedSlugs, mergedLinks);
                    actions.add(new WatchlistAction(
                            WatchlistActionKind.MERGE,
                            existing,
                            existing.name(),
                            existing.visibility(),
                            parsedLiveOperator != null ? List.of() : List.copyOf(mergedSet),
                            hierarchy,
                            entry.pinned(),
                            existing.roomsEnabled(),
                            parsedLiveOperator,
                            liveSourceEntries
                    ));
                    toMerge++;
                }
            }
        }
        return new WatchlistImportPlan(actions, toCreate, toMerge, toOverwrite);
    }

    static void applyWatchlistsAndPins(
            UserId actorId,
            WatchlistImportPlan watchlistPlan,
            WatchlistRepository watchlistRepository,
            WatchlistTagRepository tagRepository,
            WatchlistPinRepository pinRepository,
            FriendshipRepository friendshipRepository,
            WatchlistDirectShareRepository directShareRepository,
            Instant now
    ) {
        Map<String, Watchlist> ownedStaticByLowerName = new HashMap<>();
        for (Watchlist existing : watchlistRepository.findByOwner(actorId)) {
            if (!existing.isDeleted() && !existing.isLiveLinked()) {
                ownedStaticByLowerName.put(existing.name().trim().toLowerCase(Locale.ROOT), existing);
            }
        }
        Set<UserId> friendIds = friendshipRepository == null
                ? Set.of()
                : friendshipRepository.findAcceptedFriendIds(actorId);
        Set<WatchlistId> directShareIds = directShareRepository == null
                ? Set.of()
                : directShareRepository.findByRecipient(actorId).stream()
                        .map(DirectWatchlistShare::watchlistId)
                        .collect(Collectors.toSet());

        for (WatchlistAction action : watchlistPlan.actions()) {
            Watchlist saved;
            if (action.isLiveLinked()) {
                Optional<LiveWatchlistDefinition> resolvedDefOpt = resolveBackupLiveDefinition(
                        actorId,
                        action.liveOperator(),
                        action.liveSources(),
                        ownedStaticByLowerName,
                        watchlistRepository,
                        friendIds,
                        directShareIds
                );
                if (resolvedDefOpt.isEmpty()) {
                    continue;
                }
                LiveWatchlistDefinition liveDef = resolvedDefOpt.get();
                WatchlistVisibility safeVisibility = liveDef.containsVirtualSource()
                        ? WatchlistVisibility.PRIVATE
                        : action.targetVisibility();
                if (action.kind() == WatchlistActionKind.CREATE) {
                    String shareCode = safeVisibility == WatchlistVisibility.PUBLIC
                            ? generateUniqueShareCode(watchlistRepository)
                            : null;
                    Watchlist created = new Watchlist(
                            WatchlistId.random(),
                            actorId,
                            action.name(),
                            safeVisibility,
                            shareCode,
                            List.of(),
                            now,
                            now,
                            false,
                            null,
                            action.roomsEnabled(),
                            liveDef
                    );
                    saved = watchlistRepository.save(created);
                } else {
                    Watchlist existing = action.existingWatchlist();
                    if (action.kind() == WatchlistActionKind.OVERWRITE) {
                        String nextShareCode = switch (safeVisibility) {
                            case PRIVATE, FRIENDS -> null;
                            case PUBLIC -> existing.shareCode() != null
                                    ? existing.shareCode()
                                    : generateUniqueShareCode(watchlistRepository);
                        };
                        Watchlist updated = new Watchlist(
                                existing.id(),
                                existing.ownerUserId(),
                                existing.name(),
                                safeVisibility,
                                nextShareCode,
                                List.of(),
                                existing.createdAt(),
                                now,
                                false,
                                null,
                                action.roomsEnabled(),
                                liveDef
                        );
                        saved = watchlistRepository.save(updated);
                    } else {
                        saved = existing;
                    }
                }
            } else {
                if (action.kind() == WatchlistActionKind.CREATE) {
                    String shareCode = action.targetVisibility() == WatchlistVisibility.PUBLIC
                            ? generateUniqueShareCode(watchlistRepository)
                            : null;
                    Watchlist created = new Watchlist(
                            WatchlistId.random(),
                            actorId,
                            action.name(),
                            action.targetVisibility(),
                            shareCode,
                            action.finalItems(),
                            now,
                            now,
                            false,
                            null,
                            action.roomsEnabled()
                    );
                    saved = watchlistRepository.save(created);
                } else {
                    Watchlist existing = action.existingWatchlist();
                    existing.replaceItems(action.finalItems(), now);
                    if (action.kind() == WatchlistActionKind.OVERWRITE) {
                        String nextShareCode = switch (action.targetVisibility()) {
                            case PRIVATE, FRIENDS -> null;
                            case PUBLIC -> existing.shareCode() != null
                                    ? existing.shareCode()
                                    : generateUniqueShareCode(watchlistRepository);
                        };
                        existing.changeVisibility(action.targetVisibility(), nextShareCode, now);
                        existing.setRoomsEnabled(action.roomsEnabled(), now);
                    }
                    saved = watchlistRepository.save(existing);
                }
                ownedStaticByLowerName.put(saved.name().trim().toLowerCase(Locale.ROOT), saved);
            }

            if (tagRepository != null && action.tagHierarchy() != null) {
                for (TagSlug slug : action.tagHierarchy().tags()) {
                    tagRepository.ensureTagExists(slug, defaultLabelFromSlug(slug.value()));
                }
                tagRepository.replaceTags(saved.id(), action.tagHierarchy().tags(), action.tagHierarchy().links());
            }
            if (pinRepository != null && action.shouldPin()) {
                pinRepository.pin(new WatchlistPin(actorId, saved.id(), now));
            }
        }
    }

    private static Optional<LiveWatchlistDefinition> resolveBackupLiveDefinition(
            UserId actorId,
            LiveWatchlistOperator operator,
            List<LiveSourceEntry> entries,
            Map<String, Watchlist> ownedStaticByLowerName,
            WatchlistRepository watchlistRepository,
            Set<UserId> friendIds,
            Set<WatchlistId> directShareIds
    ) {
        List<LiveWatchlistSource> resolved = new ArrayList<>(entries.size());
        for (LiveSourceEntry entry : entries) {
            if (entry == null) {
                resolved.add(LiveWatchlistSource.MISSING);
                continue;
            }
            if ("VIRTUAL".equalsIgnoreCase(entry.kind()) && entry.virtualKind() != null) {
                try {
                    resolved.add(new LiveWatchlistSource.Virtual(
                            VirtualWatchlistKind.valueOf(entry.virtualKind().trim().toUpperCase(Locale.ROOT))));
                } catch (IllegalArgumentException ex) {
                    return Optional.empty();
                }
                continue;
            }
            Watchlist matched = null;
            if (entry.watchlistName() != null && !entry.watchlistName().isBlank()) {
                matched = ownedStaticByLowerName.get(entry.watchlistName().trim().toLowerCase(Locale.ROOT));
            }
            if (matched == null && entry.watchlistId() != null) {
                Optional<Watchlist> candidateOpt = watchlistRepository.findById(new WatchlistId(entry.watchlistId()));
                if (candidateOpt.isPresent()) {
                    Watchlist candidate = candidateOpt.get();
                    boolean isFriend = candidate.ownerUserId() != null && friendIds.contains(candidate.ownerUserId());
                    boolean directlyShared = directShareIds.contains(candidate.id());
                    if (!candidate.isDeleted()
                            && !candidate.isLiveLinked()
                            && candidate.canBeViewedBy(actorId, isFriend, directlyShared)) {
                        matched = candidate;
                    }
                }
            }
            if (matched != null) {
                resolved.add(new LiveWatchlistSource.Persisted(matched.id()));
            } else {
                resolved.add(LiveWatchlistSource.MISSING);
            }
        }
        try {
            return Optional.of(new LiveWatchlistDefinition(operator, resolved));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static WatchlistVisibility parseVisibility(String raw) {
        if (raw == null || raw.isBlank()) {
            return WatchlistVisibility.PRIVATE;
        }
        return WatchlistVisibility.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    }

    private static WatchlistTagHierarchy buildSafeHierarchy(List<TagSlug> rawTags, List<TagLink> rawLinks) {
        Set<TagSlug> boundedTags = new LinkedHashSet<>();
        for (TagSlug slug : rawTags) {
            if (slug != null && boundedTags.size() < WatchlistTagHierarchy.MAX_TAGS_PER_WATCHLIST) {
                boundedTags.add(slug);
            }
        }
        List<TagSlug> tagList = List.copyOf(boundedTags);
        List<TagLink> acceptedLinks = new ArrayList<>();
        for (TagLink link : rawLinks) {
            if (link == null || !boundedTags.contains(link.parentSlug()) || !boundedTags.contains(link.childSlug())) {
                continue;
            }
            List<TagLink> candidate = new ArrayList<>(acceptedLinks);
            candidate.add(link);
            try {
                new WatchlistTagHierarchy(tagList, candidate);
                acceptedLinks.add(link);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return new WatchlistTagHierarchy(tagList, acceptedLinks);
    }

    private static String generateUniqueShareCode(WatchlistRepository watchlistRepository) {
        for (int attempt = 0; attempt < 3; attempt++) {
            byte[] bytes = new byte[SHARE_CODE_BYTES];
            RANDOM.nextBytes(bytes);
            String candidate = HexFormat.of().formatHex(bytes);
            if (watchlistRepository.findByShareCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate a unique share code");
    }

    private static String defaultLabelFromSlug(String slug) {
        String[] parts = slug.split("-");
        StringBuilder sb = new StringBuilder(slug.length());
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.isEmpty() ? slug : sb.toString();
    }
}
