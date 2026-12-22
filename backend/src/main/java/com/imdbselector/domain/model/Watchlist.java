package com.imdbselector.domain.model;

import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.LiveWatchlistDefinition;
import com.imdbselector.domain.valueobject.LiveWatchlistOperator;
import com.imdbselector.domain.valueobject.MediaEvaluationContext;
import com.imdbselector.domain.valueobject.MediaFilterSignals;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.WatchlistDiff;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistName;
import com.imdbselector.domain.valueobject.WatchlistShareRole;
import com.imdbselector.domain.valueobject.WatchlistVisibility;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class Watchlist {
    private final WatchlistId id;
    private final UserId ownerUserId;
    private String name;
    private WatchlistVisibility visibility;
    private String shareCode;
    private final boolean official;
    private boolean roomsEnabled;
    private LiveWatchlistDefinition liveDefinition;
    private List<MediaId> mediaItemIds;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant deletedAt;

    public Watchlist(
            WatchlistId id,
            UserId ownerUserId,
            String name,
            WatchlistVisibility visibility,
            String shareCode,
            List<MediaId> mediaItemIds,
            Instant createdAt,
            Instant updatedAt,
            boolean official,
            Instant deletedAt
    ) {
        this(id, ownerUserId, name, visibility, shareCode, mediaItemIds, createdAt, updatedAt, official, deletedAt, true, null);
    }

    public Watchlist(
            WatchlistId id,
            UserId ownerUserId,
            String name,
            WatchlistVisibility visibility,
            String shareCode,
            List<MediaId> mediaItemIds,
            Instant createdAt,
            Instant updatedAt,
            boolean official,
            Instant deletedAt,
            boolean roomsEnabled
    ) {
        this(id, ownerUserId, name, visibility, shareCode, mediaItemIds, createdAt, updatedAt, official, deletedAt, roomsEnabled, null);
    }

    public Watchlist(
            WatchlistId id,
            UserId ownerUserId,
            String name,
            WatchlistVisibility visibility,
            String shareCode,
            List<MediaId> mediaItemIds,
            Instant createdAt,
            Instant updatedAt,
            boolean official,
            Instant deletedAt,
            boolean roomsEnabled,
            LiveWatchlistDefinition liveDefinition
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.ownerUserId = ownerUserId;
        this.name = WatchlistName.of(name).value();
        this.visibility = visibility == null ? WatchlistVisibility.PRIVATE : visibility;
        this.shareCode = shareCode;
        this.official = official;
        this.roomsEnabled = roomsEnabled;
        this.liveDefinition = liveDefinition;
        this.mediaItemIds = liveDefinition != null ? List.of() : deduplicate(mediaItemIds);
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.updatedAt = updatedAt == null ? this.createdAt : updatedAt;
        this.deletedAt = deletedAt;
    }

    public static Watchlist create(UserId ownerUserId, String name, List<MediaId> mediaItemIds) {
        return create(ownerUserId, name, mediaItemIds, Instant.now());
    }

    public static Watchlist create(UserId ownerUserId, String name, List<MediaId> mediaItemIds, Instant createdAt) {
        Instant now = Objects.requireNonNull(createdAt, "createdAt must not be null");
        return new Watchlist(
                WatchlistId.random(),
                Objects.requireNonNull(ownerUserId, "ownerUserId must not be null"),
                name,
                WatchlistVisibility.PRIVATE,
                null,
                mediaItemIds,
                now,
                now,
                false,
                null
        );
    }

    public static Watchlist createOfficial(UserId ownerUserId, String name, List<MediaId> mediaItemIds, Instant createdAt) {
        Instant now = Objects.requireNonNull(createdAt, "createdAt must not be null");
        return new Watchlist(
                WatchlistId.random(),
                Objects.requireNonNull(ownerUserId, "ownerUserId must not be null"),
                name,
                WatchlistVisibility.PUBLIC,
                null,
                mediaItemIds,
                now,
                now,
                true,
                null
        );
    }

    public static Watchlist createLiveLinked(
            UserId ownerUserId,
            String name,
            LiveWatchlistDefinition liveDefinition,
            WatchlistVisibility visibility,
            Instant createdAt
    ) {
        Objects.requireNonNull(ownerUserId, "ownerUserId must not be null");
        Objects.requireNonNull(liveDefinition, "liveDefinition must not be null");
        liveDefinition.requireNoMissingSources();
        WatchlistVisibility effectiveVisibility = visibility == null ? WatchlistVisibility.PRIVATE : visibility;
        if (liveDefinition.containsVirtualSource() && effectiveVisibility != WatchlistVisibility.PRIVATE) {
            throw new ForbiddenException("Live-linked watchlists with personal virtual sources must stay private");
        }
        Instant now = Objects.requireNonNull(createdAt, "createdAt must not be null");
        return new Watchlist(
                WatchlistId.random(),
                ownerUserId,
                name,
                effectiveVisibility,
                null,
                List.of(),
                now,
                now,
                false,
                null,
                true,
                liveDefinition
        );
    }

    public boolean isLiveLinked() {
        return liveDefinition != null;
    }

    public LiveWatchlistDefinition liveDefinition() {
        return liveDefinition;
    }

    public void updateLiveDefinition(LiveWatchlistDefinition newDefinition, Instant updatedAt) {
        assertUserMutable();
        if (!isLiveLinked()) {
            throw new IllegalStateException("Watchlist is not live-linked");
        }
        Objects.requireNonNull(newDefinition, "liveDefinition must not be null");
        newDefinition.requireNoMissingSources();
        if (newDefinition.containsVirtualSource() && this.visibility != WatchlistVisibility.PRIVATE) {
            throw new ForbiddenException("Live-linked watchlists with personal virtual sources must stay private");
        }
        this.liveDefinition = newDefinition;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public List<MediaId> resolveLiveMediaIds(List<Optional<List<MediaId>>> sourceMediaLists) {
        if (!isLiveLinked()) {
            return mediaItemIds();
        }
        Objects.requireNonNull(sourceMediaLists, "sourceMediaLists must not be null");
        if (sourceMediaLists.size() != liveDefinition.sources().size()) {
            throw new IllegalArgumentException("Source media list count does not match live watchlist definition");
        }
        LiveWatchlistOperator operator = liveDefinition.operator();
        if (operator == LiveWatchlistOperator.UNION) {
            Set<MediaId> combined = new LinkedHashSet<>();
            for (Optional<List<MediaId>> maybeIds : sourceMediaLists) {
                if (maybeIds.isPresent()) {
                    combined.addAll(maybeIds.get());
                }
            }
            return List.copyOf(combined);
        }
        if (operator == LiveWatchlistOperator.INTERSECTION) {
            for (Optional<List<MediaId>> maybeIds : sourceMediaLists) {
                if (maybeIds.isEmpty()) {
                    return List.of();
                }
            }
            List<MediaId> first = sourceMediaLists.get(0).orElse(List.of());
            List<Set<MediaId>> otherSets = new ArrayList<>(sourceMediaLists.size() - 1);
            for (int i = 1; i < sourceMediaLists.size(); i++) {
                otherSets.add(new HashSet<>(sourceMediaLists.get(i).orElse(List.of())));
            }
            Set<MediaId> intersected = new LinkedHashSet<>();
            for (MediaId mediaId : first) {
                boolean presentInAll = true;
                for (Set<MediaId> other : otherSets) {
                    if (!other.contains(mediaId)) {
                        presentInAll = false;
                        break;
                    }
                }
                if (presentInAll) {
                    intersected.add(mediaId);
                }
            }
            return List.copyOf(intersected);
        }
        Optional<List<MediaId>> left = sourceMediaLists.get(0);
        Optional<List<MediaId>> right = sourceMediaLists.get(1);
        if (left.isEmpty() || right.isEmpty()) {
            return List.of();
        }
        Set<MediaId> excluded = new HashSet<>(right.get());
        Set<MediaId> result = new LinkedHashSet<>();
        for (MediaId mediaId : left.get()) {
            if (!excluded.contains(mediaId)) {
                result.add(mediaId);
            }
        }
        return List.copyOf(result);
    }

    public boolean isOwnedBy(UserId userId) {
        return userId != null && ownerUserId != null && ownerUserId.equals(userId);
    }

    public boolean canBeViewedBy(UserId userId, boolean isFriendOfOwner) {
        return canBeViewedBy(userId, isFriendOfOwner, false);
    }

    public boolean canBeViewedBy(UserId userId, boolean isFriendOfOwner, boolean isDirectlyShared) {
        if (isDeleted()) {
            return false;
        }
        if (isOwnedBy(userId)) {
            return true;
        }
        if (visibility == WatchlistVisibility.PUBLIC) {
            return true;
        }
        if (visibility == WatchlistVisibility.FRIENDS && isFriendOfOwner) {
            return true;
        }
        return isDirectlyShared;
    }

    public boolean canBeDirectlySharedBy(UserId actorId) {
        if (official || isDeleted() || !isOwnedBy(actorId)) {
            return false;
        }
        return !isLiveLinked() || !liveDefinition.containsVirtualSource();
    }

    public boolean canBeEditedBy(UserId userId, boolean isFriendOfOwner, WatchlistShareRole directShareRole) {
        if (official || isDeleted() || isLiveLinked() || userId == null) {
            return false;
        }
        if (isOwnedBy(userId)) {
            return true;
        }
        return isFriendOfOwner && directShareRole == WatchlistShareRole.EDITOR;
    }

    public void replaceItems(List<MediaId> newMediaItemIds, Instant updatedAt) {
        assertStaticUserMutable();
        this.mediaItemIds = deduplicate(newMediaItemIds);
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void replaceOfficialItems(List<MediaId> newMediaItemIds, Instant updatedAt) {
        assertOfficialMutable();
        this.mediaItemIds = deduplicate(newMediaItemIds);
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public boolean addItem(MediaId mediaId, Instant updatedAt) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Instant now = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        assertStaticUserMutable();
        if (this.mediaItemIds.contains(mediaId)) {
            return false;
        }
        List<MediaId> updated = new ArrayList<>(this.mediaItemIds.size() + 1);
        updated.addAll(this.mediaItemIds);
        updated.add(mediaId);
        this.mediaItemIds = Collections.unmodifiableList(updated);
        this.updatedAt = now;
        return true;
    }

    public boolean addOfficialItem(MediaId mediaId, Instant updatedAt) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Instant now = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        assertOfficialMutable();
        if (this.mediaItemIds.contains(mediaId)) {
            return false;
        }
        List<MediaId> updated = new ArrayList<>(this.mediaItemIds.size() + 1);
        updated.addAll(this.mediaItemIds);
        updated.add(mediaId);
        this.mediaItemIds = Collections.unmodifiableList(updated);
        this.updatedAt = now;
        return true;
    }

    public boolean removeOfficialItem(MediaId mediaId, Instant updatedAt) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Instant now = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        assertOfficialMutable();
        if (!this.mediaItemIds.contains(mediaId)) {
            return false;
        }
        List<MediaId> updated = new ArrayList<>(this.mediaItemIds.size());
        for (MediaId id : this.mediaItemIds) {
            if (!id.equals(mediaId)) {
                updated.add(id);
            }
        }
        this.mediaItemIds = Collections.unmodifiableList(updated);
        this.updatedAt = now;
        return true;
    }

    public void setRoomsEnabled(boolean enabled, Instant updatedAt) {
        assertUserMutable();
        this.roomsEnabled = enabled;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void setOfficialRoomsEnabled(boolean enabled, Instant updatedAt) {
        assertOfficialMutable();
        this.roomsEnabled = enabled;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public boolean removeItem(MediaId mediaId, Instant updatedAt) {
        Objects.requireNonNull(mediaId, "mediaId must not be null");
        Instant now = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        assertStaticUserMutable();
        if (!this.mediaItemIds.contains(mediaId)) {
            return false;
        }
        List<MediaId> updated = new ArrayList<>(this.mediaItemIds.size());
        for (MediaId id : this.mediaItemIds) {
            if (!id.equals(mediaId)) {
                updated.add(id);
            }
        }
        this.mediaItemIds = Collections.unmodifiableList(updated);
        this.updatedAt = now;
        return true;
    }

    public void changeVisibility(WatchlistVisibility newVisibility, String newShareCode, Instant updatedAt) {
        assertUserMutable();
        WatchlistVisibility nextVisibility = Objects.requireNonNull(newVisibility, "visibility must not be null");
        if (isLiveLinked() && liveDefinition.containsVirtualSource() && nextVisibility != WatchlistVisibility.PRIVATE) {
            throw new ForbiddenException("Live-linked watchlists with personal virtual sources must stay private");
        }
        String effectiveShareCode;
        if (nextVisibility == WatchlistVisibility.PRIVATE || nextVisibility == WatchlistVisibility.FRIENDS) {
            effectiveShareCode = null;
        } else {
            effectiveShareCode = (newShareCode == null || newShareCode.isBlank()) ? null : newShareCode.trim();
        }
        this.visibility = nextVisibility;
        this.shareCode = effectiveShareCode;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void rename(String newName, Instant updatedAt) {
        assertUserMutable();
        this.name = WatchlistName.of(newName).value();
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void renameOfficial(String newName, Instant updatedAt) {
        assertOfficialMutable();
        this.name = WatchlistName.of(newName).value();
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void softDelete(Instant deletedAt) {
        if (official) {
            throw new ForbiddenException("Official watchlists cannot be deleted");
        }
        Instant now = Objects.requireNonNull(deletedAt, "deletedAt must not be null");
        if (this.deletedAt == null) {
            this.deletedAt = now;
            this.updatedAt = now;
        }
    }

    private void assertStaticUserMutable() {
        assertUserMutable();
        if (isLiveLinked()) {
            throw new ForbiddenException("Live-linked watchlists cannot have items modified directly");
        }
    }

    private void assertUserMutable() {
        if (official) {
            throw new ForbiddenException("Official watchlists cannot be modified");
        }
        if (isDeleted()) {
            throw new IllegalStateException("Deleted watchlist cannot be modified");
        }
    }

    private void assertOfficialMutable() {
        if (!official) {
            throw new ForbiddenException("Watchlist is not an official watchlist");
        }
        if (isDeleted()) {
            throw new IllegalStateException("Deleted watchlist cannot be modified");
        }
    }

    public void restore(Instant updatedAt) {
        Instant now = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        this.deletedAt = null;
        this.updatedAt = now;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public WatchlistDiff diffAgainst(List<MediaItem> currentItems, List<MediaItem> incomingItems) {
        Set<MediaId> currentIds = new LinkedHashSet<>(this.mediaItemIds);
        Map<MediaId, MediaItem> incomingById = new LinkedHashMap<>();
        if (incomingItems != null) {
            for (MediaItem item : incomingItems) {
                incomingById.putIfAbsent(item.id(), item);
            }
        }

        List<MediaItem> added = incomingById.values().stream()
                .filter(item -> !currentIds.contains(item.id()))
                .toList();

        List<MediaItem> removed = (currentItems == null ? List.<MediaItem>of() : currentItems).stream()
                .filter(item -> !incomingById.containsKey(item.id()))
                .toList();

        return new WatchlistDiff(added, removed);
    }

    public static List<MediaItem> filterItems(
            List<MediaItem> items,
            FilterCriteria criteria,
            Set<MediaId> seenIds,
            Set<MediaId> inProgressIds,
            Set<MediaId> ratedIds,
            ScoreSourcePreference preference,
            Map<MediaId, MediaFilterSignals> signalsByMediaId
    ) {
        return filterItems(items, criteria, seenIds, inProgressIds, ratedIds, preference, signalsByMediaId, Map.of());
    }

    public static List<MediaItem> filterItems(
            List<MediaItem> items,
            FilterCriteria criteria,
            Set<MediaId> seenIds,
            Set<MediaId> inProgressIds,
            Set<MediaId> ratedIds,
            ScoreSourcePreference preference,
            Map<MediaId, MediaFilterSignals> signalsByMediaId,
            Map<String, Set<MediaId>> resolvedListMediaIds
    ) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        FilterCriteria effective = criteria == null ? FilterCriteria.unfiltered() : criteria;
        Set<MediaId> effectiveSeen = seenIds == null ? Set.of() : seenIds;
        Set<MediaId> effectiveInProgress = inProgressIds == null ? Set.of() : inProgressIds;
        Set<MediaId> effectiveRated = ratedIds == null ? Set.of() : ratedIds;
        ScoreSourcePreference effectivePreference = preference == null ? ScoreSourcePreference.OMDB : preference;
        Map<MediaId, MediaFilterSignals> effectiveSignals = signalsByMediaId == null ? Map.of() : signalsByMediaId;
        Map<String, Set<MediaId>> effectiveResolvedLists = resolvedListMediaIds == null ? Map.of() : resolvedListMediaIds;
        Set<FranchisePlacement> seenPlacements = collectSeenPlacements(items, effectiveSeen);
        return items.stream()
                .filter(item -> item.matches(
                        effective,
                        MediaEvaluationContext.of(
                                effectiveSeen.contains(item.id()),
                                effectiveInProgress.contains(item.id()),
                                effectiveRated.contains(item.id()),
                                effectivePreference,
                                enrichPreviousPartSeen(
                                        item,
                                        effectiveSignals.getOrDefault(item.id(), MediaFilterSignals.EMPTY),
                                        seenPlacements
                                ),
                                effectiveResolvedLists
                        )))
                .toList();
    }

    private static Set<FranchisePlacement> collectSeenPlacements(List<MediaItem> items, Set<MediaId> seenIds) {
        if (seenIds.isEmpty()) {
            return Set.of();
        }
        Set<FranchisePlacement> placements = new HashSet<>();
        for (MediaItem item : items) {
            if (seenIds.contains(item.id()) && item.franchise() != null && item.franchise().partNumber() != null) {
                placements.add(item.franchise());
            }
        }
        return placements;
    }

    private static MediaFilterSignals enrichPreviousPartSeen(
            MediaItem item,
            MediaFilterSignals baseSignals,
            Set<FranchisePlacement> seenPlacements
    ) {
        if (baseSignals.previousPartSeen() || seenPlacements.isEmpty() || item.franchise() == null) {
            return baseSignals;
        }
        Integer part = item.franchise().partNumber();
        if (part == null || part <= 1) {
            return baseSignals;
        }
        boolean prevSeen = seenPlacements.contains(new FranchisePlacement(item.franchise().franchiseTmdbId(), part - 1));
        return prevSeen ? baseSignals.withPreviousPartSeen(true) : baseSignals;
    }

    private static List<MediaId> deduplicate(List<MediaId> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(new LinkedHashSet<>(ids));
    }

    public WatchlistId id() {
        return id;
    }

    public UserId ownerUserId() {
        return ownerUserId;
    }

    public String name() {
        return name;
    }

    public WatchlistVisibility visibility() {
        return visibility;
    }

    public String shareCode() {
        return shareCode;
    }

    public boolean official() {
        return official;
    }

    public boolean roomsEnabled() {
        return roomsEnabled;
    }

    public List<MediaId> mediaItemIds() {
        return Collections.unmodifiableList(mediaItemIds);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant deletedAt() {
        return deletedAt;
    }
}
