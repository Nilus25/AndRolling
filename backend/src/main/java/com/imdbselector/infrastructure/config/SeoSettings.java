package com.imdbselector.infrastructure.config;

import java.net.URI;
import java.util.Map;

public record SeoSettings(
        String publicSiteUrl,
        boolean noIndex
) {
    private static final String DEFAULT_LOCAL_ORIGIN = "http://localhost:5173";

    public SeoSettings {
        publicSiteUrl = normalizeOrigin(publicSiteUrl);
    }

    public static SeoSettings fromConfig(AppConfig.SeoConfigProps props, SecuritySettings security) {
        String candidate = props != null ? props.publicSiteUrl() : null;
        String fallback = security != null ? security.corsOrigin() : DEFAULT_LOCAL_ORIGIN;
        String resolvedUrl = resolveOrigin(candidate, fallback);
        boolean noIndex = props != null && props.noIndex();
        return new SeoSettings(resolvedUrl, noIndex);
    }

    public static SeoSettings fromEnv(Map<String, String> env, SecuritySettings security) {
        String candidate = env != null ? env.get("PUBLIC_SITE_URL") : null;
        String fallback = security != null ? security.corsOrigin() : DEFAULT_LOCAL_ORIGIN;
        String resolvedUrl = resolveOrigin(candidate, fallback);
        boolean noIndex = env != null && Boolean.parseBoolean(env.getOrDefault("SITE_NOINDEX", "false").trim());
        return new SeoSettings(resolvedUrl, noIndex);
    }

    private static String resolveOrigin(String candidate, String fallback) {
        String normalizedCandidate = tryNormalizeHttpOrigin(candidate);
        if (normalizedCandidate != null) {
            return normalizedCandidate;
        }
        String normalizedFallback = tryNormalizeHttpOrigin(fallback);
        if (normalizedFallback != null) {
            return normalizedFallback;
        }
        return DEFAULT_LOCAL_ORIGIN;
    }

    private static String normalizeOrigin(String raw) {
        String normalized = tryNormalizeHttpOrigin(raw);
        return normalized != null ? normalized : DEFAULT_LOCAL_ORIGIN;
    }

    private static String tryNormalizeHttpOrigin(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        try {
            URI parsed = URI.create(trimmed);
            String scheme = parsed.getScheme();
            String host = parsed.getHost();
            if (scheme == null || host == null || host.isBlank()) {
                return null;
            }
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return null;
            }
            return trimmed;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
