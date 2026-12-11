package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewId;
import com.imdbselector.domain.valueobject.ReviewText;
import com.imdbselector.domain.valueobject.UserId;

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

public final class PersonalActivityImportService {
    private static final int REVIEW_PAGE_SIZE = 500;
    private static final int MAX_EXISTING_REVIEWS_SCAN = 20_000;

    private PersonalActivityImportService() {
    }

    public record PersonalDataSummary(
            int seenAdded,
            int ratingsAdded,
            int ratingsUpdated,
            int reviewsAdded,
            int reviewsSkippedAsDuplicate
    ) {
        public static PersonalDataSummary empty() {
            return new PersonalDataSummary(0, 0, 0, 0, 0);
        }
    }

    public record ReviewDedupeKey(MediaId mediaId, LocalDate watchedAt, String rating, String reviewText) {
        public static ReviewDedupeKey from(MediaId mediaId, LocalDate watchedAt, Rating rating, String text) {
            String normalizedRating = rating == null
                    ? ""
                    : rating.value().setScale(1, RoundingMode.HALF_UP).toPlainString();
            String normalizedText = text == null ? "" : text.trim();
            return new ReviewDedupeKey(mediaId, watchedAt, normalizedRating, normalizedText);
        }
    }

    public static boolean hasPersonalData(List<CsvWatchlistEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return false;
        }
        return entries.stream().anyMatch(e ->
                e.watchStatus() != null
                        || e.userRating() != null
                        || e.lastWatchedAt() != null
                        || ReviewText.ofNullable(trimToReviewMax(e.note())) != null);
    }

    public static PersonalDataSummary preview(
            User actor,
            ReviewRepository reviewRepository,
            List<CsvWatchlistEntry> entries,
            Map<CsvWatchlistEntry, MediaItem> matchedByEntry,
            boolean applyPersonalData,
            boolean overwriteConflicts,
            boolean createReviewWhenOnlyRating,
            LocalDate today
    ) {
        if (!applyPersonalData || actor == null || entries == null || entries.isEmpty()
                || matchedByEntry == null || matchedByEntry.isEmpty()) {
            return PersonalDataSummary.empty();
        }
        Plan plan = buildPlan(
                actor,
                reviewRepository,
                entries,
                matchedByEntry,
                overwriteConflicts,
                createReviewWhenOnlyRating,
                Instant.now(),
                today
        );
        return plan.summary();
    }

    public static PersonalDataSummary apply(
            UserRepository userRepository,
            ReviewRepository reviewRepository,
            UserId actorId,
            List<CsvWatchlistEntry> entries,
            Map<CsvWatchlistEntry, MediaItem> matchedByEntry,
            boolean applyPersonalData,
            boolean overwriteConflicts,
            boolean createReviewWhenOnlyRating,
            Instant now,
            LocalDate today
    ) {
        if (!applyPersonalData || userRepository == null || entries == null || entries.isEmpty()
                || matchedByEntry == null || matchedByEntry.isEmpty() || !hasPersonalData(entries)) {
            return PersonalDataSummary.empty();
        }

        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
        Plan plan = buildPlan(
                actor,
                reviewRepository,
                entries,
                matchedByEntry,
                overwriteConflicts,
                createReviewWhenOnlyRating,
                now,
                today
        );

        boolean userChanged = false;
        for (MediaItem seenItem : plan.toSeen()) {
            actor.markAsSeen(seenItem.id());
            userChanged = true;
        }
        for (MediaItem progressItem : plan.toInProgress()) {
            actor.startProgress(progressItem);
            userChanged = true;
        }
        if (userChanged) {
            userRepository.save(actor);
        }

        if (reviewRepository != null) {
            for (RatingWrite write : plan.ratingWrites()) {
                reviewRepository.upsertUserRatingAndAdjustAggregate(
                        actorId, write.mediaId(), write.rating(), now);
            }
            for (Review review : plan.reviewsToInsert()) {
                reviewRepository.saveReview(review);
            }
        }
        return plan.summary();
    }

    public static List<Review> fetchAllReviews(ReviewRepository reviewRepository, UserId userId) {
        List<Review> all = new ArrayList<>();
        int offset = 0;
        while (all.size() < MAX_EXISTING_REVIEWS_SCAN) {
            int remaining = MAX_EXISTING_REVIEWS_SCAN - all.size();
            int limit = Math.min(REVIEW_PAGE_SIZE, remaining);
            List<Review> page = reviewRepository.findReviewsByUser(userId, limit, offset);
            all.addAll(page);
            if (page.size() < limit) {
                break;
            }
            offset += page.size();
        }
        return all;
    }

    private static Plan buildPlan(
            User actor,
            ReviewRepository reviewRepository,
            List<CsvWatchlistEntry> entries,
            Map<CsvWatchlistEntry, MediaItem> matchedByEntry,
            boolean overwriteConflicts,
            boolean createReviewWhenOnlyRating,
            Instant now,
            LocalDate today
    ) {
        Set<MediaId> projectedSeen = new HashSet<>(actor.seenMediaIds());
        Set<MediaId> projectedInProgress = new HashSet<>(actor.inProgressMediaIds());

        Map<MediaId, Rating> existingRatings = reviewRepository == null
                ? new HashMap<>()
                : new LinkedHashMap<>(reviewRepository.findUserRatingsByUser(actor.id()));

        Set<ReviewDedupeKey> seenReviewKeys = new HashSet<>();
        if (reviewRepository != null) {
            for (Review existing : fetchAllReviews(reviewRepository, actor.id())) {
                seenReviewKeys.add(ReviewDedupeKey.from(
                        existing.mediaId(),
                        existing.watchedAt(),
                        existing.rating(),
                        existing.reviewText() == null ? null : existing.reviewText().value()
                ));
            }
        }

        List<MediaItem> toSeen = new ArrayList<>();
        List<MediaItem> toInProgress = new ArrayList<>();
        Map<MediaId, RatingWrite> ratingWrites = new LinkedHashMap<>();
        List<Review> reviewsToInsert = new ArrayList<>();

        int seenAdded = 0;
        int ratingsAdded = 0;
        int ratingsUpdated = 0;
        int reviewsAdded = 0;
        int reviewsSkippedAsDuplicate = 0;

        for (CsvWatchlistEntry entry : entries) {
            MediaItem item = matchedByEntry.get(entry);
            if (item == null) {
                continue;
            }
            MediaId mediaId = item.id();
            ProgressStatus targetStatus = entry.watchStatus() != null
                    ? entry.watchStatus()
                    : (entry.userRating() != null ? ProgressStatus.SEEN : null);

            if (targetStatus == ProgressStatus.SEEN) {
                if (projectedSeen.add(mediaId)) {
                    projectedInProgress.remove(mediaId);
                    toSeen.add(item);
                    seenAdded++;
                }
            } else if (targetStatus == ProgressStatus.IN_PROGRESS
                    && item.mediaType().isEpisodic()
                    && !projectedSeen.contains(mediaId)
                    && projectedInProgress.add(mediaId)) {
                toInProgress.add(item);
                seenAdded++;
            }

            if (entry.userRating() != null && reviewRepository != null) {
                Rating current = existingRatings.get(mediaId);
                if (current == null) {
                    existingRatings.put(mediaId, entry.userRating());
                    ratingWrites.put(mediaId, new RatingWrite(mediaId, entry.userRating()));
                    ratingsAdded++;
                } else if (overwriteConflicts && current.value().compareTo(entry.userRating().value()) != 0) {
                    existingRatings.put(mediaId, entry.userRating());
                    ratingWrites.put(mediaId, new RatingWrite(mediaId, entry.userRating()));
                    ratingsUpdated++;
                }
            }

            ReviewText noteText = ReviewText.ofNullable(trimToReviewMax(entry.note()));
            LocalDate watchedAt = Review.sanitizeWatchedAt(entry.lastWatchedAt(), today);
            boolean shouldCreateDiary = (watchedAt != null && entry.userRating() != null)
                    || noteText != null
                    || (createReviewWhenOnlyRating && entry.userRating() != null);

            if (shouldCreateDiary && reviewRepository != null) {
                ReviewDedupeKey dedupeKey = ReviewDedupeKey.from(
                        mediaId,
                        watchedAt,
                        entry.userRating(),
                        noteText == null ? null : noteText.value()
                );
                if (!seenReviewKeys.add(dedupeKey)) {
                    reviewsSkippedAsDuplicate++;
                } else {
                    reviewsToInsert.add(new Review(
                            ReviewId.random(),
                            actor.id(),
                            mediaId,
                            entry.userRating(),
                            noteText,
                            watchedAt,
                            now,
                            now
                    ));
                    reviewsAdded++;
                }
            }
        }

        PersonalDataSummary summary = new PersonalDataSummary(
                seenAdded,
                ratingsAdded,
                ratingsUpdated,
                reviewsAdded,
                reviewsSkippedAsDuplicate
        );
        return new Plan(summary, toSeen, toInProgress, List.copyOf(ratingWrites.values()), reviewsToInsert);
    }

    private static String trimToReviewMax(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > ReviewText.MAX_LENGTH
                ? trimmed.substring(0, ReviewText.MAX_LENGTH)
                : trimmed;
    }

    private record RatingWrite(MediaId mediaId, Rating rating) {
    }

    private record Plan(
            PersonalDataSummary summary,
            List<MediaItem> toSeen,
            List<MediaItem> toMarkInProgress,
            List<RatingWrite> ratingWrites,
            List<Review> reviewsToInsert
    ) {
        private List<MediaItem> toInProgress() {
            return toMarkInProgress;
        }
    }
}
