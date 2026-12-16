package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.WatchlistPinRepository;
import com.imdbselector.application.port.out.WatchlistRepository;
import com.imdbselector.application.port.out.WatchlistTagRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.user.UserBackupDocument.TagLinkEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.WatchlistEntry;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.TitleRef;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.WatchlistTagHierarchy;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
        private boolean pinGranted;

        WatchlistAction(
                WatchlistActionKind kind,
                Watchlist existingWatchlist,
                String name,
                WatchlistVisibility targetVisibility,
                List<MediaId> finalItems,
                WatchlistTagHierarchy tagHierarchy,
                boolean pinRequested,
                boolean roomsEnabled
        ) {
            this.kind = kind;
            this.existingWatchlist = existingWatchlist;
            this.name = name;
            this.targetVisibility = targetVisibility;
            this.finalItems = finalItems;
            this.tagHierarchy = tagHierarchy;
            this.pinRequested = pinRequested;
            this.roomsEnabled = roomsEnabled;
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

        for (WatchlistEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            String validatedName = WatchlistName.of(entry.name()).value();
            String lowerName = validatedName.toLowerCase(Locale.ROOT);
            WatchlistVisibility targetVisibility = parseVisibility(entry.visibility());

            List<MediaId> incomingItems = new ArrayList<>();
            Set<MediaId> seenIncoming = new LinkedHashSet<>();
            for (TitleRef itemRef : entry.items()) {
                MediaItem resolved = itemRef == null ? null : resolvedByKey.get(CatalogMediaResolution.keyFor(itemRef));
                if (resolved != null && seenIncoming.add(resolved.id())) {
                    incomingItems.add(resolved.id());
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
                        entry.effectiveRoomsEnabled()
                ));
                toCreate++;
            } else if (existing != null) {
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
                            entry.effectiveRoomsEnabled()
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
                            List.copyOf(mergedSet),
                            hierarchy,
                            entry.pinned(),
                            existing.roomsEnabled()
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
            Instant now
    ) {
        for (WatchlistAction action : watchlistPlan.actions()) {
            Watchlist saved;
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
