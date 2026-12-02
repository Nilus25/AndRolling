package com.imdbselector.domain.telemetry;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record TelemetrySummary(
        TelemetryRange range,
        String bucketResolution,
        Map<String, Long> eventTotals,
        List<EventBreakdown> eventBreakdowns,
        List<TimeSeriesPoint> timeSeries,
        List<VitalSummary> vitals
) {
    public record EventBreakdown(
            String eventName,
            String dimensionKey,
            long count
    ) {
    }

    public record TimeSeriesPoint(
            Instant bucketStart,
            long guideCtaClicks,
            long guestActivations,
            long signups,
            long spinsCompleted,
            long titleActions
    ) {
    }

    public record VitalSummary(
            String route,
            String metricName,
            String deviceClass,
            long sampleCount,
            double p75Value,
            String rating,
            List<VitalTrendPoint> trend
    ) {
    }

    public record VitalTrendPoint(
            Instant bucketStart,
            double p75Value,
            long sampleCount
    ) {
    }
}
