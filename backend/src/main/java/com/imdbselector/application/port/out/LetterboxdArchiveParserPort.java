package com.imdbselector.application.port.out;

import com.imdbselector.domain.valueobject.Rating;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;

public interface LetterboxdArchiveParserPort {

    record LetterboxdFilmEntry(
            String title,
            Integer releaseYear,
            String letterboxdUri,
            LocalDate loggedDate
    ) {
    }

    record LetterboxdRatingEntry(
            String title,
            Integer releaseYear,
            String letterboxdUri,
            LocalDate ratedDate,
            Rating scaledRating
    ) {
    }

    record LetterboxdDiaryEntry(
            String title,
            Integer releaseYear,
            String letterboxdUri,
            LocalDate watchedDate,
            Rating scaledRating,
            boolean rewatch,
            String reviewText
    ) {
    }

    record LetterboxdListExport(
            String slug,
            String name,
            List<String> tags,
            List<LetterboxdFilmEntry> items
    ) {
        public LetterboxdListExport {
            tags = tags == null ? List.of() : List.copyOf(tags);
            items = items == null ? List.of() : List.copyOf(items);
        }
    }

    record LetterboxdArchive(
            List<LetterboxdFilmEntry> watched,
            List<LetterboxdRatingEntry> ratings,
            List<LetterboxdDiaryEntry> diary,
            List<LetterboxdDiaryEntry> reviews,
            List<LetterboxdFilmEntry> watchlist,
            List<LetterboxdListExport> lists,
            List<LetterboxdDiaryEntry> orphanedDiary,
            List<LetterboxdDiaryEntry> orphanedReviews,
            List<String> warnings
    ) {
        public LetterboxdArchive {
            watched = watched == null ? List.of() : List.copyOf(watched);
            ratings = ratings == null ? List.of() : List.copyOf(ratings);
            diary = diary == null ? List.of() : List.copyOf(diary);
            reviews = reviews == null ? List.of() : List.copyOf(reviews);
            watchlist = watchlist == null ? List.of() : List.copyOf(watchlist);
            lists = lists == null ? List.of() : List.copyOf(lists);
            orphanedDiary = orphanedDiary == null ? List.of() : List.copyOf(orphanedDiary);
            orphanedReviews = orphanedReviews == null ? List.of() : List.copyOf(orphanedReviews);
            warnings = warnings == null ? List.of() : List.copyOf(warnings);
        }
    }

    LetterboxdArchive parse(InputStream zipStream);
}
