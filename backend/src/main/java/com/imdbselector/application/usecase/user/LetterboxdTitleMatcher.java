package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdArchive;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdDiaryEntry;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdFilmEntry;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdListExport;
import com.imdbselector.application.port.out.LetterboxdArchiveParserPort.LetterboxdRatingEntry;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReviewText;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LetterboxdTitleMatcher {
    private static final Pattern PARENTHETICAL_SUFFIX = Pattern.compile("\\s*\\([^)]*\\)\\s*$");

    private LetterboxdTitleMatcher() {
    }

    public record CanonicalFilm(
            String key,
            String title,
            Integer releaseYear,
            String filmUri
    ) {
    }

    public record MergedReviewLog(
            String filmKey,
            String title,
            Integer releaseYear,
            LocalDate watchedDate,
            Rating scaledRating,
            String reviewText,
            boolean truncated
    ) {
    }

    public record MergedLogsResult(List<MergedReviewLog> logs, int truncatedCount) {
    }

    public static String canonicalKey(String title, Integer releaseYear, String fallbackUri) {
        String normalized = CatalogMediaResolution.normalizeTitleForMatch(title);
        if (!normalized.isEmpty()) {
            return "t:" + normalized + ":" + (releaseYear == null ? "" : releaseYear);
        }
        return "uri:" + (fallbackUri == null ? "" : fallbackUri.trim());
    }

    public static Map<String, CanonicalFilm> collectSelectedCanonicalFilms(
            LetterboxdArchive archive,
            LetterboxdImportOptions options
    ) {
        Map<String, CanonicalFilm> byKey = new LinkedHashMap<>();
        if (options.importWatched()) {
            for (LetterboxdFilmEntry entry : archive.watched()) {
                registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), true);
            }
        }
        if (options.importRatings()) {
            for (LetterboxdRatingEntry entry : archive.ratings()) {
                registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), true);
            }
        }
        if (options.importDiaryAndReviews()) {
            for (LetterboxdDiaryEntry entry : archive.diary()) {
                registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), false);
            }
            for (LetterboxdDiaryEntry entry : archive.reviews()) {
                registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), false);
            }
            if (options.includeOrphaned()) {
                for (LetterboxdDiaryEntry entry : archive.orphanedDiary()) {
                    registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), false);
                }
                for (LetterboxdDiaryEntry entry : archive.orphanedReviews()) {
                    registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), false);
                }
            }
        }
        if (options.importWatchlist()) {
            for (LetterboxdFilmEntry entry : archive.watchlist()) {
                registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), true);
            }
        }
        Set<String> selectedSlugs = options.selectedListSlugs() == null
                ? null
                : new LinkedHashSet<>(options.selectedListSlugs());
        for (LetterboxdListExport list : archive.lists()) {
            if (selectedSlugs == null || selectedSlugs.contains(list.slug())) {
                for (LetterboxdFilmEntry entry : list.items()) {
                    registerFilm(byKey, entry.title(), entry.releaseYear(), entry.letterboxdUri(), true);
                }
            }
        }
        return byKey;
    }

    public static Set<String> collectLookupLowerTitles(Iterable<CanonicalFilm> films) {
        Set<String> lowerTitles = new LinkedHashSet<>();
        for (CanonicalFilm film : films) {
            if (film.title() == null || film.title().isBlank()) {
                continue;
            }
            String trimmedLower = film.title().trim().toLowerCase(Locale.ROOT);
            lowerTitles.add(trimmedLower);
            String withoutParens = PARENTHETICAL_SUFFIX.matcher(film.title()).replaceAll("").trim().toLowerCase(Locale.ROOT);
            if (!withoutParens.isEmpty()) {
                lowerTitles.add(withoutParens);
            }
        }
        return lowerTitles;
    }

    public static Map<String, List<MediaItem>> indexCatalogItems(List<MediaItem> catalogItems) {
        Map<String, List<MediaItem>> byNormalized = new LinkedHashMap<>();
        for (MediaItem item : catalogItems) {
            addTitleVariant(byNormalized, item.title(), item);
            addTitleVariant(byNormalized, item.originalTitle(), item);
        }
        return byNormalized;
    }

    public static MediaItem pickBestLocalMatch(CanonicalFilm film, Map<String, List<MediaItem>> byNormalizedTitle) {
        if (film == null || film.title() == null || film.title().isBlank()) {
            return null;
        }
        String normalized = CatalogMediaResolution.normalizeTitleForMatch(film.title());
        List<MediaItem> candidates = byNormalizedTitle.get(normalized);
        if ((candidates == null || candidates.isEmpty())) {
            String stripped = stripParenthetical(film.title());
            if (!stripped.equals(film.title())) {
                candidates = byNormalizedTitle.get(CatalogMediaResolution.normalizeTitleForMatch(stripped));
            }
        }
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        MediaItem best = null;
        int bestScore = Integer.MIN_VALUE;
        for (MediaItem candidate : candidates) {
            int score = scoreCandidate(film, candidate);
            if (score < 0) {
                continue;
            }
            if (best == null || score > bestScore || comparePopularity(candidate, best) > 0 && score == bestScore) {
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    public static MergedLogsResult mergeDiaryAndReviews(
            LetterboxdArchive archive,
            boolean includeOrphaned
    ) {
        List<LetterboxdDiaryEntry> diarySource = new ArrayList<>(archive.diary());
        List<LetterboxdDiaryEntry> reviewSource = new ArrayList<>(archive.reviews());
        if (includeOrphaned) {
            diarySource.addAll(archive.orphanedDiary());
            reviewSource.addAll(archive.orphanedReviews());
        }

        Map<EventKey, DiaryAccumulator> grouped = new LinkedHashMap<>();
        for (LetterboxdDiaryEntry diary : diarySource) {
            String filmKey = canonicalKey(diary.title(), diary.releaseYear(), diary.letterboxdUri());
            EventKey key = new EventKey(filmKey, diary.watchedDate());
            DiaryAccumulator acc = grouped.computeIfAbsent(
                    key,
                    ignored -> new DiaryAccumulator(filmKey, diary.title(), diary.releaseYear(), diary.watchedDate())
            );
            if (acc.rating == null && diary.scaledRating() != null) {
                acc.rating = diary.scaledRating();
            }
        }

        int truncatedCount = 0;
        for (LetterboxdDiaryEntry review : reviewSource) {
            String filmKey = canonicalKey(review.title(), review.releaseYear(), review.letterboxdUri());
            EventKey key = new EventKey(filmKey, review.watchedDate());
            DiaryAccumulator acc = grouped.computeIfAbsent(
                    key,
                    ignored -> new DiaryAccumulator(filmKey, review.title(), review.releaseYear(), review.watchedDate())
            );
            if (acc.rating == null && review.scaledRating() != null) {
                acc.rating = review.scaledRating();
            }
            if (review.reviewText() != null && !review.reviewText().isBlank()) {
                TruncatedText clamped = clampReviewText(review.reviewText());
                if (clamped.truncated()) {
                    truncatedCount++;
                }
                if (acc.reviewText == null) {
                    acc.reviewText = clamped.text();
                    acc.truncated = clamped.truncated();
                } else if (!acc.reviewText.contains(clamped.text())) {
                    TruncatedText merged = clampReviewText(acc.reviewText + "\n\n" + clamped.text());
                    acc.reviewText = merged.text();
                    if (merged.truncated()) {
                        truncatedCount++;
                    }
                }
            }
        }

        List<MergedReviewLog> logs = new ArrayList<>(grouped.size());
        for (DiaryAccumulator acc : grouped.values()) {
            if (acc.rating == null && (acc.reviewText == null || acc.reviewText.isBlank())) {
                continue;
            }
            logs.add(new MergedReviewLog(
                    acc.filmKey,
                    acc.title,
                    acc.releaseYear,
                    acc.watchedDate,
                    acc.rating,
                    acc.reviewText,
                    acc.truncated
            ));
        }
        return new MergedLogsResult(List.copyOf(logs), truncatedCount);
    }

    public static String stripParenthetical(String rawTitle) {
        if (rawTitle == null) {
            return "";
        }
        Matcher matcher = PARENTHETICAL_SUFFIX.matcher(rawTitle.trim());
        String stripped = matcher.replaceAll("").trim();
        return stripped.isEmpty() ? rawTitle.trim() : stripped;
    }

    public static boolean isAcceptableTmdbHitTitle(String queryTitle, String hitTitle, String hitOriginalTitle) {
        String target = CatalogMediaResolution.normalizeTitleForMatch(queryTitle);
        if (target.isEmpty()) {
            return false;
        }
        if (target.equals(CatalogMediaResolution.normalizeTitleForMatch(hitTitle))
                || target.equals(CatalogMediaResolution.normalizeTitleForMatch(hitOriginalTitle))) {
            return true;
        }
        String strippedTarget = CatalogMediaResolution.normalizeTitleForMatch(stripParenthetical(queryTitle));
        return !strippedTarget.isEmpty()
                && (strippedTarget.equals(CatalogMediaResolution.normalizeTitleForMatch(hitTitle))
                || strippedTarget.equals(CatalogMediaResolution.normalizeTitleForMatch(hitOriginalTitle)));
    }

    private static void registerFilm(
            Map<String, CanonicalFilm> byKey,
            String title,
            Integer releaseYear,
            String uri,
            boolean isFilmPageUri
    ) {
        String key = canonicalKey(title, releaseYear, uri);
        CanonicalFilm existing = byKey.get(key);
        if (existing == null) {
            byKey.put(key, new CanonicalFilm(key, title, releaseYear, isFilmPageUri ? uri : null));
            return;
        }
        if (existing.filmUri() == null && isFilmPageUri && uri != null) {
            byKey.put(key, new CanonicalFilm(key, existing.title(), existing.releaseYear(), uri));
        }
    }

    private static void addTitleVariant(Map<String, List<MediaItem>> byNormalized, String rawTitle, MediaItem item) {
        String normalized = CatalogMediaResolution.normalizeTitleForMatch(rawTitle);
        if (!normalized.isEmpty()) {
            byNormalized.computeIfAbsent(normalized, ignored -> new ArrayList<>()).add(item);
        }
    }

    private static int scoreCandidate(CanonicalFilm film, MediaItem candidate) {
        int score = 0;
        if (film.releaseYear() != null) {
            if (candidate.releaseYear() == null) {
                score += 10;
            } else {
                int diff = Math.abs(candidate.releaseYear().value() - film.releaseYear());
                if (diff == 0) {
                    score += 100;
                } else if (diff == 1) {
                    score += 45;
                } else {
                    return -1;
                }
            }
        }
        MediaType type = candidate.mediaType();
        if (type == MediaType.MOVIE || type == MediaType.SHORT || type == MediaType.TV_MOVIE) {
            score += 20;
        }
        return score;
    }

    private static int comparePopularity(MediaItem left, MediaItem right) {
        double leftPop = left.popularity() == null ? 0.0 : left.popularity().doubleValue();
        double rightPop = right.popularity() == null ? 0.0 : right.popularity().doubleValue();
        int cmp = Double.compare(leftPop, rightPop);
        if (cmp != 0) {
            return cmp;
        }
        int leftVotes = left.imdbVotes() == null ? 0 : left.imdbVotes();
        int rightVotes = right.imdbVotes() == null ? 0 : right.imdbVotes();
        return Integer.compare(leftVotes, rightVotes);
    }

    private record TruncatedText(String text, boolean truncated) {
    }

    private static TruncatedText clampReviewText(String raw) {
        String trimmed = raw.trim();
        if (trimmed.length() <= ReviewText.MAX_LENGTH) {
            return new TruncatedText(trimmed, false);
        }
        return new TruncatedText(trimmed.substring(0, ReviewText.MAX_LENGTH - 1) + "\u2026", true);
    }

    private record EventKey(String filmKey, LocalDate watchedDate) {
    }

    private static final class DiaryAccumulator {
        private final String filmKey;
        private final String title;
        private final Integer releaseYear;
        private final LocalDate watchedDate;
        private Rating rating;
        private String reviewText;
        private boolean truncated;

        private DiaryAccumulator(String filmKey, String title, Integer releaseYear, LocalDate watchedDate) {
            this.filmKey = filmKey;
            this.title = title;
            this.releaseYear = releaseYear;
            this.watchedDate = watchedDate;
        }
    }
}
