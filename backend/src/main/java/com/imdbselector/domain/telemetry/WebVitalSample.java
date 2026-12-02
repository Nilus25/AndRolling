package com.imdbselector.domain.telemetry;

import java.util.Objects;

public record WebVitalSample(
        TelemetryRoute route,
        VitalMetricName metricName,
        DeviceClass deviceClass,
        int bucketIndex
) {
    public WebVitalSample {
        Objects.requireNonNull(route, "route must not be null");
        Objects.requireNonNull(metricName, "metricName must not be null");
        Objects.requireNonNull(deviceClass, "deviceClass must not be null");
        if (bucketIndex < 0 || bucketIndex > 15) {
            throw new IllegalArgumentException("bucketIndex must be between 0 and 15");
        }
    }
}
