package com.imdbselector.infrastructure.config;

import java.util.Map;

public record SecuritySettings(
        boolean prod,
        String jwtSecret,
        String corsOrigin,
        boolean cookieSecure,
        boolean trustProxy,
        long maxUploadBytes,
        boolean seedOfficialWatchlists
) {
    public static final String DEV_FALLBACK_SECRET = "dev-only-change-me-in-prod-cinema-roulette-secret";
    public static final long DEFAULT_MAX_UPLOAD_BYTES = 5L * 1024 * 1024;
    private static final int MIN_PROD_SECRET_LENGTH = 32;

    public SecuritySettings(
            boolean prod,
            String jwtSecret,
            String corsOrigin,
            boolean cookieSecure,
            boolean trustProxy,
            long maxUploadBytes
    ) {
        this(prod, jwtSecret, corsOrigin, cookieSecure, trustProxy, maxUploadBytes, false);
    }

    public static SecuritySettings fromConfig(AppConfig.SecurityConfigProps props) {
        String appEnv = props.appEnv() != null ? props.appEnv().trim() : "dev";
        boolean isProd = "prod".equalsIgnoreCase(appEnv);
        int minSecretLength = props.minProdSecretLength() > 0 ? props.minProdSecretLength() : MIN_PROD_SECRET_LENGTH;

        String rawSecret = props.jwtSecret();
        String resolvedSecret;
        if (isProd) {
            if (rawSecret == null || rawSecret.isBlank()
                    || DEV_FALLBACK_SECRET.equals(rawSecret)
                    || rawSecret.length() < minSecretLength) {
                throw new IllegalStateException(
                        "JWT_SECRET must be set to a strong secret (>= " + minSecretLength + " chars) when APP_ENV=prod");
            }
            resolvedSecret = rawSecret;
        } else {
            resolvedSecret = (rawSecret == null || rawSecret.isBlank()) ? DEV_FALLBACK_SECRET : rawSecret;
        }

        String resolvedOrigin = props.corsOrigin() != null ? props.corsOrigin().trim() : "http://localhost:5173";
        if (isProd && ("*".equals(resolvedOrigin) || resolvedOrigin.isBlank())) {
            throw new IllegalStateException("CORS_ORIGIN must be an explicit origin (not '*') when APP_ENV=prod");
        }

        boolean cookieSecure = parseBooleanOrDefault(props.cookieSecure(), isProd);
        boolean trustProxy = parseBooleanOrDefault(props.trustProxy(), isProd);
        long maxUploadBytes = props.maxUploadBytes() > 0 ? props.maxUploadBytes() : DEFAULT_MAX_UPLOAD_BYTES;

        return new SecuritySettings(
                isProd,
                resolvedSecret,
                resolvedOrigin,
                cookieSecure,
                trustProxy,
                maxUploadBytes,
                props.seedOfficialWatchlists()
        );
    }

    public static SecuritySettings fromEnv(Map<String, String> env, String corsOriginOverride) {
        String appEnv = env.getOrDefault("APP_ENV", "dev").trim();
        boolean isProd = "prod".equalsIgnoreCase(appEnv);

        String rawSecret = env.get("JWT_SECRET");
        String resolvedSecret;
        if (isProd) {
            if (rawSecret == null || rawSecret.isBlank()
                    || DEV_FALLBACK_SECRET.equals(rawSecret)
                    || rawSecret.length() < MIN_PROD_SECRET_LENGTH) {
                throw new IllegalStateException(
                        "JWT_SECRET must be set to a strong secret (>= 32 chars) when APP_ENV=prod");
            }
            resolvedSecret = rawSecret;
        } else {
            resolvedSecret = (rawSecret == null || rawSecret.isBlank()) ? DEV_FALLBACK_SECRET : rawSecret;
        }

        String resolvedOrigin = corsOriginOverride != null && !corsOriginOverride.isBlank()
                ? corsOriginOverride.trim()
                : env.getOrDefault("CORS_ORIGIN", "http://localhost:5173").trim();

        if (isProd && ("*".equals(resolvedOrigin) || resolvedOrigin.isBlank())) {
            throw new IllegalStateException("CORS_ORIGIN must be an explicit origin (not '*') when APP_ENV=prod");
        }

        boolean cookieSecure = parseBooleanOrDefault(env.get("COOKIE_SECURE"), isProd);
        boolean trustProxy = parseBooleanOrDefault(env.get("TRUST_PROXY"), isProd);
        boolean seedOfficialWatchlists = parseBooleanOrDefault(env.get("SEED_OFFICIAL_WATCHLISTS"), true);

        return new SecuritySettings(
                isProd,
                resolvedSecret,
                resolvedOrigin,
                cookieSecure,
                trustProxy,
                DEFAULT_MAX_UPLOAD_BYTES,
                seedOfficialWatchlists
        );
    }

    private static boolean parseBooleanOrDefault(String raw, boolean fallback) {
        return (raw != null && !raw.isBlank()) ? Boolean.parseBoolean(raw.trim()) : fallback;
    }
}
