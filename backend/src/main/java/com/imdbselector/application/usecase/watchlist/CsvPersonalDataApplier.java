package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class CsvPersonalDataApplier {
    private CsvPersonalDataApplier() {
    }

    static void applyIfPresent(
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            UserId actorId,
            List<CsvWatchlistEntry> entries,
            List<MediaItem> resolvedItems,
            boolean applyPersonalData,
            Instant now
    ) {
        if (!applyPersonalData || entries == null || entries.isEmpty() || resolvedItems == null || resolvedItems.isEmpty()) {
            return;
        }
        boolean hasAnyPersonalData = entries.stream()
                .anyMatch(e -> e.watchStatus() != null || e.userRating() != null);
        if (!hasAnyPersonalData || userRepository == null) {
            return;
        }

        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));

        Map<ImdbId, MediaItem> byImdb = new HashMap<>();
        Map<CatalogMediaResolution.TmdbKey, MediaItem> byTmdb = new HashMap<>();
        Map<Long, MediaItem> byTmdbOnly = new HashMap<>();
        for (MediaItem item : resolvedItems) {
            if (item.imdbId() != null) {
                byImdb.putIfAbsent(item.imdbId(), item);
            }
            if (item.tmdbId() != null) {
                if (item.mediaType() != null) {
                    byTmdb.putIfAbsent(new CatalogMediaResolution.TmdbKey(item.tmdbId(), item.mediaType()), item);
                }
                byTmdbOnly.putIfAbsent(item.tmdbId(), item);
            }
        }

        Map<MediaId, Rating> existingRatings = reviewRepository == null
                ? Map.of()
                : new LinkedHashMap<>(reviewRepository.findUserRatingsByUser(actorId));

        boolean userChanged = false;
        for (CsvWatchlistEntry entry : entries) {
            MediaItem item = resolveMatchedItem(entry, byImdb, byTmdb, byTmdbOnly);
            if (item == null) {
                continue;
            }
            if (entry.watchStatus() == ProgressStatus.SEEN) {
                if (!actor.hasSeen(item.id())) {
                    actor.markAsSeen(item.id());
                    userChanged = true;
                }
            } else if (entry.watchStatus() == ProgressStatus.IN_PROGRESS
                    && item.mediaType().isEpisodic()
                    && !actor.hasSeen(item.id())
                    && !actor.isInProgress(item.id())) {
                actor.startProgress(item);
                userChanged = true;
            }
            if (entry.userRating() != null
                    && reviewRepository != null
                    && !existingRatings.containsKey(item.id())) {
                reviewRepository.upsertUserRatingAndAdjustAggregate(actorId, item.id(), entry.userRating(), now);
                existingRatings.put(item.id(), entry.userRating());
            }
        }
        if (userChanged) {
            userRepository.save(actor);
        }
    }

    private static MediaItem resolveMatchedItem(
            CsvWatchlistEntry entry,
            Map<ImdbId, MediaItem> byImdb,
            Map<CatalogMediaResolution.TmdbKey, MediaItem> byTmdb,
            Map<Long, MediaItem> byTmdbOnly
    ) {
        if (entry.imdbId() != null && byImdb.containsKey(entry.imdbId())) {
            return byImdb.get(entry.imdbId());
        }
        if (entry.tmdbId() != null) {
            MediaType type = entry.mediaType();
            if (type != null) {
                MediaItem exact = byTmdb.get(new CatalogMediaResolution.TmdbKey(entry.tmdbId(), type));
                if (exact != null) {
                    return exact;
                }
            }
            return byTmdbOnly.get(entry.tmdbId());
        }
        return null;
    }
}
