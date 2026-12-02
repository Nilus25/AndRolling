package com.imdbselector.infrastructure.adapter.in.http.dto;

import com.imdbselector.domain.telemetry.TelemetrySummary;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class TelemetryDtos {
    private TelemetryDtos() {
    }

    public record EventIngestRequest(
            String eventName,
            Map<String, String> properties
    ) {
    }

    public record VitalIngestRequest(
            String route,
            String metricName,
            String deviceClass,
            double value
    ) {
    }

    public record TelemetrySummaryResponse(
            String range,
            String bucketResolution,
            Map<String, Long> eventTotals,
            List<EventBreakdownDto> eventBreakdowns,
            List<TimeSeriesPointDto> timeSeries,
            List<VitalSummaryDto> vitals
    ) {
        public static TelemetrySummaryResponse from(TelemetrySummary summary) {
            List<EventBreakdownDto> breakdowns = summary.eventBreakdowns().stream()
                    .map(b -> new EventBreakdownDto(b.eventName(), b.dimensionKey(), b.count()))
                    .toList();
            List<TimeSeriesPointDto> series = summary.timeSeries().stream()
                    .map(p -> new TimeSeriesPointDto(
                            p.bucketStart(),
                            p.guideCtaClicks(),
                            p.guestActivations(),
                            p.signups(),
                            p.spinsCompleted(),
                            p.titleActions()
                    ))
                    .toList();
            List<VitalSummaryDto> vitalDtos = summary.vitals().stream()
                    .map(v -> new VitalSummaryDto(
                            v.route(),
                            v.metricName(),
                            v.deviceClass(),
                            v.sampleCount(),
                            v.p75Value(),
                            v.rating(),
                            v.trend().stream()
                                    .map(t -> new VitalTrendPointDto(t.bucketStart(), t.p75Value(), t.sampleCount()))
                                    .toList()
                    ))
                    .toList();
            return new TelemetrySummaryResponse(
                    summary.range().wireName(),
                    summary.bucketResolution(),
                    summary.eventTotals(),
                    breakdowns,
                    series,
                    vitalDtos
            );
        }
    }

    public record EventBreakdownDto(
            String eventName,
            String dimensionKey,
            long count
    ) {
    }

    public record TimeSeriesPointDto(
            Instant bucketStart,
            long guideCtaClicks,
            long guestActivations,
            long signups,
            long spinsCompleted,
            long titleActions
    ) {
    }

    public record VitalSummaryDto(
            String route,
            String metricName,
            String deviceClass,
            long sampleCount,
            double p75Value,
            String rating,
            List<VitalTrendPointDto> trend
    ) {
    }

    public record VitalTrendPointDto(
            Instant bucketStart,
            double p75Value,
            long sampleCount
    ) {
    }
}
