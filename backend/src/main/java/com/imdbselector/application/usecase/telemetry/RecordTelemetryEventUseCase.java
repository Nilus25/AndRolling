package com.imdbselector.application.usecase.telemetry;

import com.imdbselector.application.port.out.TelemetryRepository;
import com.imdbselector.domain.telemetry.TelemetryDimensionAllowlist;
import com.imdbselector.domain.telemetry.TelemetryEvent;
import com.imdbselector.domain.telemetry.TelemetryEventName;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;

public final class RecordTelemetryEventUseCase {
    private final TelemetryRepository telemetryRepository;
    private final Clock clock;

    public RecordTelemetryEventUseCase(TelemetryRepository telemetryRepository, Clock clock) {
        this.telemetryRepository = Objects.requireNonNull(telemetryRepository, "telemetryRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public void execute(String rawEventName, Map<String, String> properties) {
        TelemetryEventName eventName = TelemetryEventName.fromWire(rawEventName);
        String dimensionKey = TelemetryDimensionAllowlist.normalize(properties);
        Instant now = clock.instant();
        Instant hourBucket = now.truncatedTo(ChronoUnit.HOURS);
        LocalDate day = now.atZone(ZoneOffset.UTC).toLocalDate();
        telemetryRepository.incrementEvent(hourBucket, day, new TelemetryEvent(eventName, dimensionKey));
    }
}
