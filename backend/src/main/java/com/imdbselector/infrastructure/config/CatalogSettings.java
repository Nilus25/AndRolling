package com.imdbselector.infrastructure.config;

import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase;
import com.imdbselector.domain.valueobject.FeaturedWatchProviderRule;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
        int syncIntervalSeconds,
        int omdbSyncIntervalMinutes,
        int tmdbBatchSize,
        int syncMaxItems,
        int discoveryMinVotes,
        ScoreSourcePreference scoreSource,
        Set<String> watchRegions,
        RegionCode defaultWatchRegion,
        List<FeaturedWatchProviderRule> featuredWatchProviders
) {
    public CatalogSettings(
            String tmdbAccessToken,
            String tmdbBaseUrl,
            String omdbApiKey,
            String omdbBaseUrl,
            boolean enableOmdb,
            int omdbDailyBudget,
            boolean syncEnabled,
            boolean tmdbSyncEnabled,
            int syncIntervalMinutes,
            int syncIntervalSeconds,
            int omdbSyncIntervalMinutes,
            int tmdbBatchSize,
            int syncMaxItems,
            int discoveryMinVotes,
            ScoreSourcePreference scoreSource,
            Set<String> watchRegions
    ) {
        this(
                tmdbAccessToken,
                tmdbBaseUrl,
                omdbApiKey,
                omdbBaseUrl,
                enableOmdb,
                omdbDailyBudget,
                syncEnabled,
                tmdbSyncEnabled,
                syncIntervalMinutes,
                syncIntervalSeconds,
                omdbSyncIntervalMinutes,
                tmdbBatchSize,
                syncMaxItems,
                discoveryMinVotes,
                scoreSource,
                watchRegions,
                RegionCode.of("ES"),
                List.of()
        );
    }
    public int effectiveTmdbIntervalSeconds() {
        if (syncIntervalSeconds > 0) {
            return syncIntervalSeconds;
        }
        return Math.max(1, syncIntervalMinutes) * 60;
    }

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
                0,
                60,
                SyncMediaCatalogUseCase.DEFAULT_BACKFILL_BATCH_SIZE,
                50_000,
                5,
                ScoreSourcePreference.TMDB,
                Set.of()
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
                Math.max(0, props.syncIntervalSeconds()),
                props.omdbSyncIntervalMinutes() > 0 ? props.omdbSyncIntervalMinutes() : 60,
                props.tmdbBatchSize() > 0 ? props.tmdbBatchSize() : SyncMediaCatalogUseCase.DEFAULT_BACKFILL_BATCH_SIZE,
                props.syncMaxItems() > 0 ? props.syncMaxItems() : 50_000,
                props.discoveryMinVotes() >= 0 ? props.discoveryMinVotes() : 5,
                parseScoreSource(props.scoreSource(), ScoreSourcePreference.TMDB),
                parseWatchRegions(props.watchRegions()),
                parseDefaultWatchRegion(props.defaultWatchRegion()),
                parseFeaturedProviders(props.featuredWatchProviders())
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
                parseNonNegativeInt(env.get("CATALOG_SYNC_INTERVAL_SECONDS"), 0),
                parsePositiveInt(env.get("OMDB_SYNC_INTERVAL_MINUTES"), 60),
                parsePositiveInt(env.get("CATALOG_TMDB_BATCH_SIZE"), SyncMediaCatalogUseCase.DEFAULT_BACKFILL_BATCH_SIZE),
                parsePositiveInt(env.get("CATALOG_SYNC_MAX_ITEMS"), 50_000),
                parseNonNegativeInt(env.get("CATALOG_DISCOVERY_MIN_VOTES"), 5),
                parseScoreSource(env.get("CATALOG_SCORE_SOURCE"), ScoreSourcePreference.TMDB),
                parseWatchRegions(env.get("CATALOG_WATCH_REGIONS")),
                parseDefaultWatchRegion(env.get("CATALOG_DEFAULT_WATCH_REGION")),
                parseFeaturedProviders(env.get("CATALOG_FEATURED_WATCH_PROVIDERS"))
        );
    }

    private static RegionCode parseDefaultWatchRegion(String raw) {
        if (raw == null || raw.isBlank()) {
            return RegionCode.of("ES");
        }
        return RegionCode.of(raw);
    }

    private static List<FeaturedWatchProviderRule> parseFeaturedProviders(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<FeaturedWatchProviderRule> rules = new ArrayList<>();
        for (String entry : raw.split(",")) {
            if (entry != null && !entry.isBlank()) {
                rules.add(FeaturedWatchProviderRule.parse(entry));
            }
        }
        return List.copyOf(rules);
    }

    private static Set<String> parseWatchRegions(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        Set<String> regions = new LinkedHashSet<>();
        for (String token : raw.split(",")) {
            String trimmed = token.trim().toUpperCase(Locale.ROOT);
            if (trimmed.length() == 2) {
                regions.add(trimmed);
            }
        }
        return Set.copyOf(regions);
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
