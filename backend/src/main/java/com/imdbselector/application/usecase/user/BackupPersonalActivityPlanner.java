package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserTagVoteRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService.ReviewDedupeKey;
import com.imdbselector.application.usecase.user.UserBackupDocument.ProgressEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.RatingEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.ReviewEntry;
import com.imdbselector.application.usecase.user.UserBackupDocument.TagVoteEntry;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserTagVote;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BackupPersonalActivityPlanner {

    record ProgressPlan(
            List<MediaItem> toMarkSeen,
            List<MediaItem> toMarkInProgress,
            int toAddCount,
            int toUpdateCount
    ) {
    }

    record RatingWrite(MediaId mediaId, Rating rating, Instant updatedAt) {
    }

    record RatingPlan(List<RatingWrite> writes, int toAddCount, int toUpdateCount) {
    }

    record ReviewPlan(List<Review> reviewsToInsert, int duplicateCount) {
    }

    record TagVotePlan(List<UserTagVote> votesToUpsert) {
    }

    private BackupPersonalActivityPlanner() {
    }

    static ProgressPlan planWatchProgress(
            User actor,
            List<ProgressEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            boolean overwriteConflicts
    ) {
        Map<MediaId, MediaItem> desiredItems = new LinkedHashMap<>();
        Map<MediaId, ProgressStatus> desiredStatus = new LinkedHashMap<>();

        for (ProgressEntry entry : entries) {
            if (entry == null || entry.media() == null || entry.status() == null) {
                continue;
            }
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            desiredItems.putIfAbsent(item.id(), item);
            ProgressStatus existing = desiredStatus.get(item.id());
            if (existing == null || entry.status() == ProgressStatus.SEEN) {
                desiredStatus.put(item.id(), entry.status());
            }
        }

        List<MediaItem> toSeen = new ArrayList<>();
        List<MediaItem> toInProgress = new ArrayList<>();
        int toAdd = 0;
        int toUpdate = 0;

        for (Map.Entry<MediaId, ProgressStatus> entry : desiredStatus.entrySet()) {
            MediaId mediaId = entry.getKey();
            MediaItem item = desiredItems.get(mediaId);
            ProgressStatus target = entry.getValue();

            if (target == ProgressStatus.SEEN) {
                if (!actor.hasSeen(mediaId)) {
                    toSeen.add(item);
                    if (actor.isInProgress(mediaId)) {
                        toUpdate++;
                    } else {
                        toAdd++;
                    }
                }
            } else if (target == ProgressStatus.IN_PROGRESS && item.mediaType().isEpisodic()) {
                if (actor.hasSeen(mediaId)) {
                    if (overwriteConflicts) {
                        toInProgress.add(item);
                        toUpdate++;
                    }
                } else if (!actor.isInProgress(mediaId)) {
                    toInProgress.add(item);
                    toAdd++;
                }
            }
        }
        return new ProgressPlan(toSeen, toInProgress, toAdd, toUpdate);
    }

    static RatingPlan planRatings(
            UserId actorId,
            List<RatingEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            ReviewRepository reviewRepository,
            boolean overwriteConflicts,
            Instant now
    ) {
        if (reviewRepository == null || entries.isEmpty()) {
            return new RatingPlan(List.of(), 0, 0);
        }
        Map<MediaId, Rating> existing = reviewRepository.findUserRatingsByUser(actorId);
        Map<MediaId, RatingWrite> plannedByMedia = new LinkedHashMap<>();

        for (RatingEntry entry : entries) {
            if (entry == null || entry.media() == null || entry.rating() == null) {
                continue;
            }
            Rating parsed = normalizeRating(entry.rating());
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            Instant updatedAt = entry.updatedAt() == null ? now : entry.updatedAt();
            plannedByMedia.put(item.id(), new RatingWrite(item.id(), parsed, updatedAt));
        }

        List<RatingWrite> writes = new ArrayList<>();
        int toAdd = 0;
        int toUpdate = 0;
        for (RatingWrite write : plannedByMedia.values()) {
            Rating current = existing.get(write.mediaId());
            if (current == null) {
                writes.add(write);
                toAdd++;
            } else if (overwriteConflicts && current.value().compareTo(write.rating().value()) != 0) {
                writes.add(write);
                toUpdate++;
            }
        }
        return new RatingPlan(writes, toAdd, toUpdate);
    }

    static ReviewPlan planReviews(
            UserId actorId,
            List<ReviewEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            ReviewRepository reviewRepository,
            Instant now,
            LocalDate today
    ) {
        if (reviewRepository == null || entries.isEmpty()) {
            return new ReviewPlan(List.of(), 0);
        }
        Set<ReviewDedupeKey> seenKeys = new HashSet<>();
        for (Review existing : PersonalActivityImportService.fetchAllReviews(reviewRepository, actorId)) {
            seenKeys.add(ReviewDedupeKey.from(
                    existing.mediaId(),
                    existing.watchedAt(),
                    existing.rating(),
                    existing.reviewText() == null ? null : existing.reviewText().value()
            ));
        }

        List<Review> toInsert = new ArrayList<>();
        int duplicates = 0;
        for (ReviewEntry entry : entries) {
            if (entry == null || entry.media() == null) {
                continue;
            }
            Rating rating = entry.rating() == null ? null : normalizeRating(entry.rating());
            ReviewText text = ReviewText.ofNullable(entry.reviewText());
            if (rating == null && text == null) {
                continue;
            }
            Review.validateWatchedAt(entry.watchedAt(), today);
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            ReviewDedupeKey key = ReviewDedupeKey.from(
                    item.id(),
                    entry.watchedAt(),
                    rating,
                    text == null ? null : text.value()
            );
            if (!seenKeys.add(key)) {
                duplicates++;
                continue;
            }
            Instant createdAt = entry.createdAt() == null ? now : entry.createdAt();
            Instant updatedAt = entry.updatedAt() == null ? createdAt : entry.updatedAt();
            toInsert.add(new Review(
                    ReviewId.random(),
                    actorId,
                    item.id(),
                    rating,
                    text,
                    entry.watchedAt(),
                    createdAt,
                    updatedAt
            ));
        }
        return new ReviewPlan(toInsert, duplicates);
    }

    static TagVotePlan planTagVotes(
            UserId actorId,
            List<TagVoteEntry> entries,
            Map<String, MediaItem> resolvedByKey,
            UserTagVoteRepository tagVoteRepository,
            boolean overwriteConflicts
    ) {
        if (tagVoteRepository == null || entries.isEmpty()) {
            return new TagVotePlan(List.of());
        }
        Map<String, Short> existingByKey = new HashMap<>();
        for (UserTagVote existing : tagVoteRepository.findByUser(actorId)) {
            existingByKey.put(existing.mediaId().value() + ":" + existing.tagSlug().value(), existing.vote());
        }

        Map<String, UserTagVote> plannedByKey = new LinkedHashMap<>();
        for (TagVoteEntry entry : entries) {
            if (entry == null || entry.media() == null || entry.tagSlug() == null || entry.tagSlug().isBlank()) {
                continue;
            }
            TagSlug slug = TagSlug.of(entry.tagSlug());
            if (entry.vote() != 1 && entry.vote() != -1) {
                throw new IllegalArgumentException("Invalid tagVote value: " + entry.vote());
            }
            MediaItem item = resolvedByKey.get(CatalogMediaResolution.keyFor(entry.media()));
            if (item == null) {
                continue;
            }
            String key = item.id().value() + ":" + slug.value();
            plannedByKey.put(key, new UserTagVote(item.id(), slug, entry.tagLabel(), entry.vote()));
        }

        List<UserTagVote> toUpsert = new ArrayList<>();
        for (Map.Entry<String, UserTagVote> entry : plannedByKey.entrySet()) {
            Short current = existingByKey.get(entry.getKey());
            if (current == null) {
                toUpsert.add(entry.getValue());
            } else if (overwriteConflicts && current != entry.getValue().vote()) {
                toUpsert.add(entry.getValue());
            }
        }
        return new TagVotePlan(toUpsert);
    }

    private static Rating normalizeRating(BigDecimal raw) {
        BigDecimal rounded = raw.setScale(1, RoundingMode.HALF_UP);
        return Rating.ofOneDecimal(rounded);
    }
}
