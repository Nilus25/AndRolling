package com.imdbselector.application.usecase.telemetry;

import com.imdbselector.application.port.out.TelemetryRepository;
import com.imdbselector.domain.telemetry.DeviceClass;
import com.imdbselector.domain.telemetry.TelemetryRoute;
import com.imdbselector.domain.telemetry.VitalMetricName;
import com.imdbselector.domain.telemetry.WebVitalSample;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class RecordWebVitalUseCase {
    private final TelemetryRepository telemetryRepository;
    private final Clock clock;

    public RecordWebVitalUseCase(TelemetryRepository telemetryRepository, Clock clock) {
        this.telemetryRepository = Objects.requireNonNull(telemetryRepository, "telemetryRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public void execute(String rawRoute, String rawMetricName, String rawDeviceClass, double value) {
        TelemetryRoute route = TelemetryRoute.fromWire(rawRoute);
        VitalMetricName metricName = VitalMetricName.fromWire(rawMetricName);
        DeviceClass deviceClass = DeviceClass.fromWire(rawDeviceClass);
        int bucketIndex = metricName.bucketIndexFor(value);
        Instant now = clock.instant();
        Instant hourBucket = now.truncatedTo(ChronoUnit.HOURS);
        LocalDate day = now.atZone(ZoneOffset.UTC).toLocalDate();
        telemetryRepository.incrementVital(
                hourBucket,
                day,
                new WebVitalSample(route, metricName, deviceClass, bucketIndex)
        );
    }
}
