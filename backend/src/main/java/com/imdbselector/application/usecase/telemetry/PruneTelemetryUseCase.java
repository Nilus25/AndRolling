package com.imdbselector.application.usecase.telemetry;

import com.imdbselector.application.port.out.TelemetryRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class PruneTelemetryUseCase {
    private static final long HOURLY_RETENTION_DAYS = 90L;
    private static final long DAILY_RETENTION_YEARS = 5L;

    private final TelemetryRepository telemetryRepository;
    private final Clock clock;

    public PruneTelemetryUseCase(TelemetryRepository telemetryRepository, Clock clock) {
        this.telemetryRepository = Objects.requireNonNull(telemetryRepository, "telemetryRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public long execute() {
        Instant now = clock.instant();
        Instant hourlyCutoff = now.minus(HOURLY_RETENTION_DAYS, ChronoUnit.DAYS);
        LocalDate dailyCutoff = now.atZone(ZoneOffset.UTC).toLocalDate().minusYears(DAILY_RETENTION_YEARS);
        return telemetryRepository.pruneOlderThan(hourlyCutoff, dailyCutoff);
    }
}
