package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.MediaItem;

import java.util.Locale;

public enum ScoreSourcePreference {
    OMDB {
        @Override
        public Rating resolveRating(MediaItem item) {
            return item.imdbRating() != null ? item.imdbRating() : item.tmdbRating();
        }

        @Override
        public Integer resolveVotes(MediaItem item) {
            return item.imdbVotes() != null ? item.imdbVotes() : item.tmdbVotes();
        }
    },
    TMDB {
        @Override
        public Rating resolveRating(MediaItem item) {
            return item.tmdbRating() != null ? item.tmdbRating() : item.imdbRating();
        }

        @Override
        public Integer resolveVotes(MediaItem item) {
            return item.tmdbVotes() != null ? item.tmdbVotes() : item.imdbVotes();
        }
    },
    ANDROLLING {
        @Override
        public Rating resolveRating(MediaItem item) {
            if (item.appRatingCount() > 0 && item.appRating() != null) {
                return new Rating(item.appRating());
            }
            return item.tmdbRating() != null ? item.tmdbRating() : item.imdbRating();
        }

        @Override
        public Integer resolveVotes(MediaItem item) {
            if (item.appRatingCount() > 0) {
                return item.appRatingCount();
            }
            return item.tmdbVotes() != null ? item.tmdbVotes() : item.imdbVotes();
        }
    };

    public abstract Rating resolveRating(MediaItem item);

    public abstract Integer resolveVotes(MediaItem item);

    public static ScoreSourcePreference fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("scoreSource must not be blank");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "OMDB" -> OMDB;
            case "TMDB" -> TMDB;
            case "ANDROLLING" -> ANDROLLING;
            default -> throw new IllegalArgumentException("Unsupported scoreSource value: " + raw);
        };
    }
}
