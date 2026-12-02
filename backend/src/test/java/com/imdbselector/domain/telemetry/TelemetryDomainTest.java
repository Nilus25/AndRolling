package com.imdbselector.domain.telemetry;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelemetryDomainTest {
    @Test
    void dimensionAllowlistDropsUnknownKeysAndNormalizesAllowedPairs() {
        String normalized = TelemetryDimensionAllowlist.normalize(Map.of(
                "cta", "GUIDE-HERO-GUEST",
                "locale", "ca",
                "email", "secret@example.com",
                "rawSearch", "inception"
        ));

        assertThat(normalized).isEqualTo("cta=guide-hero-guest&locale=ca");
        assertThat(TelemetryDimensionAllowlist.normalize(Map.of(
                "cta", "help-hero-guest",
                "locale", "en"
        ))).isEqualTo("cta=help-hero-guest&locale=en");
    }

    @Test
    void helpRoutesNormalizeCleanly() {
        assertThat(TelemetryRoute.fromWire("/help")).isEqualTo(TelemetryRoute.HELP_EN);
        assertThat(TelemetryRoute.fromWire("/help/index.html")).isEqualTo(TelemetryRoute.HELP_EN);
        assertThat(TelemetryRoute.fromWire("/ca/help")).isEqualTo(TelemetryRoute.HELP_CA);
        assertThat(TelemetryRoute.fromWire("/ca/help/")).isEqualTo(TelemetryRoute.HELP_CA);
    }

    @Test
    void dimensionAllowlistReturnsNoneWhenNoAllowedKeysPresent() {
        assertThat(TelemetryDimensionAllowlist.normalize(Map.of("userId", "123"))).isEqualTo("none");
        assertThat(TelemetryDimensionAllowlist.normalize(Map.of())).isEqualTo("none");
        assertThat(TelemetryDimensionAllowlist.normalize(null)).isEqualTo("none");
    }

    @Test
    void vitalMetricBucketsAndRatingsFollowWebVitalsThresholds() {
        assertThat(VitalMetricName.LCP.bucketIndexFor(1200.0)).isEqualTo(2);
        assertThat(VitalMetricName.LCP.bucketIndexFor(50000.0)).isEqualTo(15);
        assertThat(VitalMetricName.LCP.ratingFor(2500.0)).isEqualTo("good");
        assertThat(VitalMetricName.LCP.ratingFor(3200.0)).isEqualTo("needs_improvement");
        assertThat(VitalMetricName.LCP.ratingFor(4500.0)).isEqualTo("poor");

        assertThat(VitalMetricName.CLS.ratingFor(0.05)).isEqualTo("good");
        assertThat(VitalMetricName.CLS.ratingFor(0.18)).isEqualTo("needs_improvement");
        assertThat(VitalMetricName.CLS.ratingFor(0.30)).isEqualTo("poor");
    }

    @Test
    void invalidTelemetryInputsFailFast() {
        assertThatThrownBy(() -> TelemetryEventName.fromWire("unknown_event"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TelemetryRoute.fromWire("/secret/path"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VitalMetricName.LCP.bucketIndexFor(-1.0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VitalMetricName.LCP.bucketIndexFor(Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TelemetryRange.fromWire("10y"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
