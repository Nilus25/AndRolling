package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Review;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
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

public final class CsvPersonalDataApplier {
    private static final LocalDate MIN_WATCHED_DATE = LocalDate.of(1888, 1, 1);
    private static final int REVIEW_PAGE_SIZE = 500;
    private static final int MAX_EXISTING_REVIEWS_SCAN = 20_000;

    private CsvPersonalDataApplier() {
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
        if (!applyPersonalData || actor == null || entries == null || entries.isEmpty()) {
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
            List<MediaItem> resolvedItems,
            boolean applyPersonalData,
            boolean overwriteConflicts,
            boolean createReviewWhenOnlyRating,
            Instant now,
            LocalDate today
    ) {
        if (!applyPersonalData || userRepository == null || entries == null || entries.isEmpty()
                || resolvedItems == null || resolvedItems.isEmpty() || !hasPersonalData(entries)) {
            return PersonalDataSummary.empty();
        }

        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
        Map<CsvWatchlistEntry, MediaItem> matchedByEntry = mapEntriesToResolved(entries, resolvedItems);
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
            LocalDate watchedAt = sanitizeWatchedAt(entry.lastWatchedAt(), today);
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

    private static Map<CsvWatchlistEntry, MediaItem> mapEntriesToResolved(
            List<CsvWatchlistEntry> entries,
            List<MediaItem> resolvedItems
    ) {
        Map<ImdbId, MediaItem> byImdb = new HashMap<>();
        Map<CatalogMediaResolution.TmdbKey, MediaItem> byTmdb = new HashMap<>();
        Map<Long, MediaItem> byTmdbOnly = new HashMap<>();
        Map<String, MediaItem> byTitleAndYear = new HashMap<>();
        Map<String, MediaItem> byTitleOnly = new HashMap<>();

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
            registerTitleKey(byTitleAndYear, byTitleOnly, item.title(), item);
            registerTitleKey(byTitleAndYear, byTitleOnly, item.originalTitle(), item);
        }

        Map<CsvWatchlistEntry, MediaItem> matched = new LinkedHashMap<>();
        for (CsvWatchlistEntry entry : entries) {
            MediaItem item = resolveMatchedItem(entry, byImdb, byTmdb, byTmdbOnly, byTitleAndYear, byTitleOnly);
            if (item != null) {
                matched.put(entry, item);
            }
        }
        return matched;
    }

    private static void registerTitleKey(
            Map<String, MediaItem> byTitleAndYear,
            Map<String, MediaItem> byTitleOnly,
            String rawTitle,
            MediaItem item
    ) {
        String normalizedTitle = CatalogMediaResolution.normalizeTitleForMatch(rawTitle);
        if (normalizedTitle.isEmpty()) {
            return;
        }
        byTitleOnly.putIfAbsent(normalizedTitle, item);
        if (item.releaseYear() != null) {
            byTitleAndYear.putIfAbsent(normalizedTitle + "|" + item.releaseYear().value(), item);
        }
    }

    private static MediaItem resolveMatchedItem(
            CsvWatchlistEntry entry,
            Map<ImdbId, MediaItem> byImdb,
            Map<CatalogMediaResolution.TmdbKey, MediaItem> byTmdb,
            Map<Long, MediaItem> byTmdbOnly,
            Map<String, MediaItem> byTitleAndYear,
            Map<String, MediaItem> byTitleOnly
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
            MediaItem fallback = byTmdbOnly.get(entry.tmdbId());
            if (fallback != null) {
                return fallback;
            }
        }
        String normalizedTitle = CatalogMediaResolution.normalizeTitleForMatch(entry.title());
        if (normalizedTitle.isEmpty()) {
            return null;
        }
        if (entry.releaseYear() != null) {
            MediaItem exactYear = byTitleAndYear.get(normalizedTitle + "|" + entry.releaseYear());
            if (exactYear != null) {
                return exactYear;
            }
            MediaItem prevYear = byTitleAndYear.get(normalizedTitle + "|" + (entry.releaseYear() - 1));
            if (prevYear != null) {
                return prevYear;
            }
            MediaItem nextYear = byTitleAndYear.get(normalizedTitle + "|" + (entry.releaseYear() + 1));
            if (nextYear != null) {
                return nextYear;
            }
        }
        return byTitleOnly.get(normalizedTitle);
    }

    private static List<Review> fetchAllReviews(ReviewRepository reviewRepository, UserId userId) {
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

    private static LocalDate sanitizeWatchedAt(LocalDate raw, LocalDate today) {
        if (raw == null) {
            return null;
        }
        if (raw.isBefore(MIN_WATCHED_DATE) || raw.isAfter(today.plusDays(1))) {
            return null;
        }
        return raw;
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

    private record ReviewDedupeKey(MediaId mediaId, LocalDate watchedAt, String rating, String reviewText) {
        private static ReviewDedupeKey from(MediaId mediaId, LocalDate watchedAt, Rating rating, String text) {
            String normalizedRating = rating == null
                    ? ""
                    : rating.value().setScale(1, RoundingMode.HALF_UP).toPlainString();
            String normalizedText = text == null ? "" : text.trim();
            return new ReviewDedupeKey(mediaId, watchedAt, normalizedRating, normalizedText);
        }
    }

    private record Plan(
            PersonalDataSummary summary,
            List<MediaItem> toSeen,
            List<MediaItem> toInProgress,
            List<RatingWrite> ratingWrites,
            List<Review> reviewsToInsert
    ) {
    }
}
