package com.imdbselector.domain.query;

import java.util.Locale;
import java.util.Optional;

public enum NumericField {
    RATING("rating"),
    IMDB_RATING("imdb"),
    TMDB_RATING("tmdb"),
    RT_SCORE("rt"),
    MC_SCORE("mc"),
    APP_RATING("app_rating"),
    POPULARITY("popularity"),
    YEAR("year"),
    RUNTIME("runtime"),
    VOTES("votes"),
    IMDB_VOTES("imdb_votes"),
    TMDB_VOTES("tmdb_votes"),
    SEASONS("seasons"),
    EPISODES("episodes");

    private final String canonicalName;

    NumericField(String canonicalName) {
        this.canonicalName = canonicalName;
    }

    public String canonicalName() {
        return canonicalName;
    }

    public static Optional<NumericField> fromToken(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace("-", "_");
        return switch (normalized) {
            case "rating" -> Optional.of(RATING);
            case "imdb", "imdb_rating", "imdbrating" -> Optional.of(IMDB_RATING);
            case "tmdb", "tmdb_rating", "tmdbrating" -> Optional.of(TMDB_RATING);
            case "rt", "rt_score", "rotten", "rotten_tomatoes" -> Optional.of(RT_SCORE);
            case "mc", "mc_score", "metacritic" -> Optional.of(MC_SCORE);
            case "app", "app_rating", "apprating", "androlling" -> Optional.of(APP_RATING);
            case "popularity", "pop" -> Optional.of(POPULARITY);
            case "year", "release_year", "releaseyear" -> Optional.of(YEAR);
            case "runtime", "runtime_mins", "runtimemins", "duration", "mins" -> Optional.of(RUNTIME);
            case "votes", "num_votes", "numvotes" -> Optional.of(VOTES);
            case "imdb_votes", "imdbvotes" -> Optional.of(IMDB_VOTES);
            case "tmdb_votes", "tmdbvotes" -> Optional.of(TMDB_VOTES);
            case "seasons", "season" -> Optional.of(SEASONS);
            case "episodes", "episode", "eps" -> Optional.of(EPISODES);
            default -> Optional.empty();
        };
    }
}
