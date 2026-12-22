package com.imdbselector.domain.model;

import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.FranchisePlacement;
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
import java.util.Set;

public final class Watchlist {
    private final WatchlistId id;
    private final UserId ownerUserId;
    private String name;
    private WatchlistVisibility visibility;
    private String shareCode;
    private final boolean official;
    private boolean roomsEnabled;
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
        this(id, ownerUserId, name, visibility, shareCode, mediaItemIds, createdAt, updatedAt, official, deletedAt, true);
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
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.ownerUserId = ownerUserId;
        this.name = WatchlistName.of(name).value();
        this.visibility = visibility == null ? WatchlistVisibility.PRIVATE : visibility;
        this.shareCode = shareCode;
        this.official = official;
        this.roomsEnabled = roomsEnabled;
        this.mediaItemIds = deduplicate(mediaItemIds);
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
        return !official && !isDeleted() && isOwnedBy(actorId);
    }

    public boolean canBeEditedBy(UserId userId, boolean isFriendOfOwner, WatchlistShareRole directShareRole) {
        if (official || isDeleted() || userId == null) {
            return false;
        }
        if (isOwnedBy(userId)) {
            return true;
        }
        return isFriendOfOwner && directShareRole == WatchlistShareRole.EDITOR;
    }

    public void replaceItems(List<MediaId> newMediaItemIds, Instant updatedAt) {
        assertUserMutable();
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
        assertUserMutable();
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
        assertUserMutable();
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
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        FilterCriteria effective = criteria == null ? FilterCriteria.unfiltered() : criteria;
        Set<MediaId> effectiveSeen = seenIds == null ? Set.of() : seenIds;
        Set<MediaId> effectiveInProgress = inProgressIds == null ? Set.of() : inProgressIds;
        Set<MediaId> effectiveRated = ratedIds == null ? Set.of() : ratedIds;
        ScoreSourcePreference effectivePreference = preference == null ? ScoreSourcePreference.OMDB : preference;
        Map<MediaId, MediaFilterSignals> effectiveSignals = signalsByMediaId == null ? Map.of() : signalsByMediaId;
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
                                )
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
