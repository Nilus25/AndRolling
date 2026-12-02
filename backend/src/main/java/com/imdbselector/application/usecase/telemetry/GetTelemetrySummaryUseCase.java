package com.imdbselector.application.usecase.telemetry;

import com.imdbselector.application.port.out.TelemetryRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.admin.AdminAuthorization;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.telemetry.DeviceClass;
import com.imdbselector.domain.telemetry.TelemetryRange;
import com.imdbselector.domain.telemetry.TelemetryRoute;
import com.imdbselector.domain.telemetry.TelemetrySummary;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.util.Objects;

public final class GetTelemetrySummaryUseCase {
    private final UserRepository userRepository;
    private final TelemetryRepository telemetryRepository;
    private final Clock clock;

    public GetTelemetrySummaryUseCase(
            UserRepository userRepository,
            TelemetryRepository telemetryRepository,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.telemetryRepository = Objects.requireNonNull(telemetryRepository, "telemetryRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public TelemetrySummary execute(
            UserId actorId,
            String rawRange,
            String rawRoute,
            String rawDevice
    ) {
        if (actorId == null) {
            throw new UnauthorizedException("Authentication required");
        }
        AdminAuthorization.requireAdmin(userRepository, actorId);
        TelemetryRange range = TelemetryRange.fromWire(rawRange);
        TelemetryRoute routeFilter = (rawRoute == null || rawRoute.isBlank() || "all".equalsIgnoreCase(rawRoute.trim()))
                ? null
                : TelemetryRoute.fromWire(rawRoute);
        DeviceClass deviceFilter = (rawDevice == null || rawDevice.isBlank() || "all".equalsIgnoreCase(rawDevice.trim()))
                ? null
                : DeviceClass.fromWire(rawDevice);
        return telemetryRepository.summarize(range, clock.instant(), routeFilter, deviceFilter);
    }
}
