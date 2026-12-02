package com.imdbselector.domain.telemetry;

import java.util.Objects;

public record TelemetryEvent(
        TelemetryEventName eventName,
        String dimensionKey
) {
    public TelemetryEvent {
        Objects.requireNonNull(eventName, "eventName must not be null");
        if (dimensionKey == null || dimensionKey.isBlank()) {
            dimensionKey = "none";
        }
        if (dimensionKey.length() > 128) {
            throw new IllegalArgumentException("dimensionKey exceeds 128 characters");
        }
    }
}
