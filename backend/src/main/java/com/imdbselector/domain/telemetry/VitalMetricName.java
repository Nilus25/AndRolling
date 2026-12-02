package com.imdbselector.domain.telemetry;

import java.util.Locale;

public enum VitalMetricName {
    LCP("LCP", 2500.0, 4000.0, new double[]{500, 1000, 1500, 2000, 2500, 3000, 3500, 4000, 5000, 6000, 8000, 10000, 15000, 20000, 30000}),
    INP("INP", 200.0, 500.0, new double[]{25, 50, 75, 100, 150, 200, 250, 300, 400, 500, 750, 1000, 1500, 2000, 3000}),
    CLS("CLS", 0.10, 0.25, new double[]{0.01, 0.025, 0.05, 0.075, 0.10, 0.15, 0.20, 0.25, 0.35, 0.50, 0.75, 1.0, 1.5, 2.0, 3.0}),
    FCP("FCP", 1800.0, 3000.0, new double[]{300, 600, 900, 1200, 1500, 1800, 2200, 2600, 3000, 4000, 5000, 7000, 10000, 15000, 20000}),
    TTFB("TTFB", 800.0, 1800.0, new double[]{50, 100, 200, 400, 600, 800, 1000, 1200, 1500, 1800, 2500, 3500, 5000, 7500, 10000});

    private final String wireName;
    private final double goodThreshold;
    private final double poorThreshold;
    private final double[] upperBounds;

    VitalMetricName(String wireName, double goodThreshold, double poorThreshold, double[] upperBounds) {
        this.wireName = wireName;
        this.goodThreshold = goodThreshold;
        this.poorThreshold = poorThreshold;
        this.upperBounds = upperBounds;
    }

    public String wireName() {
        return wireName;
    }

    public double goodThreshold() {
        return goodThreshold;
    }

    public double poorThreshold() {
        return poorThreshold;
    }

    public int bucketIndexFor(double value) {
        if (!Double.isFinite(value) || value < 0.0) {
            throw new IllegalArgumentException("Vital value must be finite and non-negative");
        }
        for (int i = 0; i < upperBounds.length; i++) {
            if (value <= upperBounds[i]) {
                return i;
            }
        }
        return upperBounds.length;
    }

    public double representativeValueForBucket(int bucketIndex) {
        if (bucketIndex < 0) {
            return 0.0;
        }
        if (bucketIndex >= upperBounds.length) {
            return upperBounds[upperBounds.length - 1] * 1.25;
        }
        return upperBounds[bucketIndex];
    }

    public String ratingFor(double value) {
        if (value <= goodThreshold) {
            return "good";
        }
        if (value <= poorThreshold) {
            return "needs_improvement";
        }
        return "poor";
    }

    public static VitalMetricName fromWire(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Vital metric name is required");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (VitalMetricName value : values()) {
            if (value.wireName.equals(normalized)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unsupported vital metric name");
    }
}
