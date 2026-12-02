package com.imdbselector.infrastructure.config;

import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.util.Map;

public record CatalogSettings(
        String tmdbAccessToken,
        String tmdbBaseUrl,
        String omdbApiKey,
        String omdbBaseUrl,
        boolean enableOmdb,
        int omdbDailyBudget,
        boolean syncEnabled,
        boolean tmdbSyncEnabled,
        int syncIntervalMinutes,
        int omdbSyncIntervalMinutes,
        int syncMaxItems,
        int discoveryMinVotes,
        ScoreSourcePreference scoreSource
) {
    public static CatalogSettings disabled() {
        return new CatalogSettings(
                "",
                "https://api.themoviedb.org/3",
                "",
                "https://www.omdbapi.com",
                false,
                950,
                false,
                true,
                60,
                60,
                50_000,
                5,
                ScoreSourcePreference.TMDB
        );
    }

    public static CatalogSettings fromConfig(AppConfig.CatalogConfigProps props) {
        if (props == null) {
            return disabled();
        }
        return new CatalogSettings(
                props.tmdbAccessToken() == null ? "" : props.tmdbAccessToken().trim(),
                defaultIfBlank(props.tmdbBaseUrl(), "https://api.themoviedb.org/3"),
                props.omdbApiKey() == null ? "" : props.omdbApiKey().trim(),
                defaultIfBlank(props.omdbBaseUrl(), "https://www.omdbapi.com"),
                props.enableOmdb(),
                props.omdbDailyBudget() > 0 ? props.omdbDailyBudget() : 950,
                props.syncEnabled(),
                props.tmdbSyncEnabled(),
                props.syncIntervalMinutes() > 0 ? props.syncIntervalMinutes() : 60,
                props.omdbSyncIntervalMinutes() > 0 ? props.omdbSyncIntervalMinutes() : 60,
                props.syncMaxItems() > 0 ? props.syncMaxItems() : 50_000,
                props.discoveryMinVotes() >= 0 ? props.discoveryMinVotes() : 5,
                parseScoreSource(props.scoreSource(), ScoreSourcePreference.TMDB)
        );
    }

    public static CatalogSettings fromEnv(Map<String, String> env) {
        if (env == null) {
            return disabled();
        }
        return new CatalogSettings(
                env.getOrDefault("TMDB_ACCESS_TOKEN", "").trim(),
                defaultIfBlank(env.get("TMDB_BASE_URL"), "https://api.themoviedb.org/3"),
                env.getOrDefault("OMDB_API_KEY", "").trim(),
                defaultIfBlank(env.get("OMDB_BASE_URL"), "https://www.omdbapi.com"),
                Boolean.parseBoolean(env.getOrDefault("CATALOG_ENABLE_OMDB", "false")),
                parsePositiveInt(env.get("OMDB_DAILY_BUDGET"), 950),
                Boolean.parseBoolean(env.getOrDefault("CATALOG_SYNC_ENABLED", "false")),
                Boolean.parseBoolean(env.getOrDefault("TMDB_SYNC_ENABLED", "true")),
                parsePositiveInt(env.get("CATALOG_SYNC_INTERVAL_MINUTES"), 60),
                parsePositiveInt(env.get("OMDB_SYNC_INTERVAL_MINUTES"), 60),
                parsePositiveInt(env.get("CATALOG_SYNC_MAX_ITEMS"), 50_000),
                parseNonNegativeInt(env.get("CATALOG_DISCOVERY_MIN_VOTES"), 5),
                parseScoreSource(env.get("CATALOG_SCORE_SOURCE"), ScoreSourcePreference.TMDB)
        );
    }

    private static ScoreSourcePreference parseScoreSource(String raw, ScoreSourcePreference fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return ScoreSourcePreference.fromString(raw);
    }

    private static String defaultIfBlank(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private static int parsePositiveInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return val > 0 ? val : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static int parseNonNegativeInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return val >= 0 ? val : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
