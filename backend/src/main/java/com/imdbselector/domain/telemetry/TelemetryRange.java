package com.imdbselector.domain.telemetry;

import java.util.Locale;

public enum TelemetryRange {
    H24("24h", "1h", true),
    D7("7d", "1h", true),
    D30("30d", "1d", false),
    Y1("1y", "1w", false),
    Y5("5y", "1m", false);

    private final String wireName;
    private final String bucketLabel;
    private final boolean hourlySource;

    TelemetryRange(String wireName, String bucketLabel, boolean hourlySource) {
        this.wireName = wireName;
        this.bucketLabel = bucketLabel;
        this.hourlySource = hourlySource;
    }

    public String wireName() {
        return wireName;
    }

    public String bucketLabel() {
        return bucketLabel;
    }

    public boolean isHourlySource() {
        return hourlySource;
    }

    public static TelemetryRange fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            return D7;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (TelemetryRange value : values()) {
            if (value.wireName.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unsupported telemetry range");
    }
}
