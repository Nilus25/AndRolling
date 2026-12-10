package com.imdbselector.infrastructure.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record AppConfig(
        ServerConfig server,
        DatabaseConfigProps database,
        SecurityConfigProps security,
        RateLimitConfig rateLimit,
        CatalogConfigProps catalog,
        SeoConfigProps seo
) {
    public AppConfig(
            ServerConfig server,
            DatabaseConfigProps database,
            SecurityConfigProps security,
            RateLimitConfig rateLimit,
            CatalogConfigProps catalog
    ) {
        this(server, database, security, rateLimit, catalog, new SeoConfigProps("", false));
    }
    private static final String CONFIG_RESOURCE = "/application.yml";
    private static final Pattern ENV_PLACEHOLDER = Pattern.compile("\\$\\{([^:}]+)(?::([^}]*))?}");

    public record ServerConfig(int port) {
    }

    public record DatabaseConfigProps(
            String url,
            String user,
            String password,
            PoolConfig pool
    ) {
    }

    public record PoolConfig(
            String name,
            int maximumPoolSize,
            long connectionTimeoutMs,
            long idleTimeoutMs,
            long maxLifetimeMs,
            long leakDetectionThresholdMs
    ) {
    }

    public record SecurityConfigProps(
            String appEnv,
            String jwtSecret,
            int minProdSecretLength,
            String corsOrigin,
            String cookieSecure,
            String trustProxy,
            long maxUploadBytes,
            boolean seedOfficialWatchlists
    ) {
    }

    public record RateLimitConfig(
            int maxTrackedKeys,
            int authMaxRequests,
            int authWindowSeconds
    ) {
    }

    public record CatalogConfigProps(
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
            String scoreSource,
            String watchRegions,
            String defaultWatchRegion,
            String featuredWatchProviders
    ) {
    }

    public record SeoConfigProps(
            String publicSiteUrl,
            boolean noIndex
    ) {
    }

    public static AppConfig load() {
        return load(System.getenv());
    }

    public static AppConfig load(Map<String, String> env) {
        YAMLMapper mapper = new YAMLMapper();
        try (InputStream stream = AppConfig.class.getResourceAsStream(CONFIG_RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Missing configuration resource: " + CONFIG_RESOURCE);
            }
            JsonNode root = mapper.readTree(stream);
            JsonNode resolved = resolvePlaceholders(root, env, mapper);
            return mapper.treeToValue(resolved, AppConfig.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to load " + CONFIG_RESOURCE, e);
        }
    }

    private static JsonNode resolvePlaceholders(JsonNode node, Map<String, String> env, YAMLMapper mapper) {
        if (node.isObject()) {
            ObjectNode copy = mapper.createObjectNode();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                copy.set(entry.getKey(), resolvePlaceholders(entry.getValue(), env, mapper));
            }
            return copy;
        }
        if (node.isTextual()) {
            String resolved = interpolate(node.asText(), env);
            return mapper.getNodeFactory().textNode(resolved);
        }
        return node;
    }

    private static String interpolate(String raw, Map<String, String> env) {
        Matcher matcher = ENV_PLACEHOLDER.matcher(raw);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String defaultValue = matcher.group(2) != null ? matcher.group(2) : "";
            String value = env.getOrDefault(key, defaultValue);
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
