package com.imdbselector.application.port.out;

import com.imdbselector.domain.telemetry.DeviceClass;
import com.imdbselector.domain.telemetry.TelemetryEvent;
import com.imdbselector.domain.telemetry.TelemetryRange;
import com.imdbselector.domain.telemetry.TelemetryRoute;
import com.imdbselector.domain.telemetry.TelemetrySummary;
import com.imdbselector.domain.telemetry.WebVitalSample;

import java.time.Instant;
import java.time.LocalDate;

public interface TelemetryRepository {
    void incrementEvent(Instant hourBucketUtc, LocalDate dayUtc, TelemetryEvent event);

    void incrementVital(Instant hourBucketUtc, LocalDate dayUtc, WebVitalSample sample);

    TelemetrySummary summarize(
            TelemetryRange range,
            Instant nowUtc,
            TelemetryRoute routeFilter,
            DeviceClass deviceFilter
    );

    long pruneOlderThan(Instant hourlyCutoffUtc, LocalDate dailyCutoffUtc);
}
