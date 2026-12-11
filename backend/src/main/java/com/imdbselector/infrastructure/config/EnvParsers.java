package com.imdbselector.infrastructure.config;

final class EnvParsers {
    private EnvParsers() {
    }

    static int resolvePositiveInt(String key, int fallback) {
        String raw = System.getenv(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.max(1, parsed);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    static int resolveNonNegativeInt(String key, int fallback) {
        String raw = System.getenv(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.max(0, parsed);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    static long resolvePositiveLong(String key, long fallback) {
        String raw = System.getenv(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return Math.max(1L, parsed);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
