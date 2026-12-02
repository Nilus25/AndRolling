package com.imdbselector.domain.telemetry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class TelemetryDimensionAllowlist {
    private static final Map<String, Set<String>> ALLOWED_VALUES = Map.of(
            "cta", Set.of(
                    "guide-nav-guest",
                    "guide-nav-register",
                    "guide-hero-guest",
                    "guide-hero-import",
                    "guide-footer-guest",
                    "guide-footer-import",
                    "guide-ca-open",
                    "help-nav-guest",
                    "help-nav-register",
                    "help-hero-guest",
                    "help-hero-register",
                    "help-export-guide",
                    "help-footer-guest",
                    "help-footer-register"
            ),
            "entry", Set.of("guest_param", "register_param", "direct"),
            "locale", Set.of("en", "ca"),
            "mode", Set.of("guest", "auth"),
            "official", Set.of("true", "false"),
            "rowBucket", Set.of("1-50", "51-250", "251-1000", "1000+"),
            "source", Set.of("basic", "query_constructor"),
            "unseenOnly", Set.of("true", "false"),
            "action", Set.of("imdb_click", "mark_seen", "start_progress", "clear_progress"),
            "surface", Set.of("pick_card", "cinematheque", "last_session")
    );

    private TelemetryDimensionAllowlist() {
    }

    public static String normalize(Map<String, String> properties) {
        if (properties == null || properties.isEmpty()) {
            return "none";
        }
        List<String> pairs = new ArrayList<>();
        List<String> sortedKeys = new ArrayList<>(properties.keySet());
        sortedKeys.sort(Comparator.naturalOrder());
        for (String key : sortedKeys) {
            if (key == null) {
                continue;
            }
            Set<String> allowed = ALLOWED_VALUES.get(key);
            if (allowed == null) {
                continue;
            }
            String rawValue = properties.get(key);
            if (rawValue == null) {
                continue;
            }
            String normalizedValue = rawValue.trim().toLowerCase(Locale.ROOT);
            if (allowed.contains(normalizedValue)) {
                pairs.add(key + "=" + normalizedValue);
            }
        }
        if (pairs.isEmpty()) {
            return "none";
        }
        String joined = String.join("&", pairs);
        return joined.length() <= 128 ? joined : joined.substring(0, 128);
    }
}
