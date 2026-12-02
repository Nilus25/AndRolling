package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.usecase.telemetry.RecordTelemetryEventUseCase;
import com.imdbselector.application.usecase.telemetry.RecordWebVitalUseCase;
import com.imdbselector.infrastructure.adapter.in.http.dto.TelemetryDtos;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.util.Objects;

public final class TelemetryController {
    private static final int MAX_BODY_BYTES = 4096;

    private final RecordTelemetryEventUseCase recordEvent;
    private final RecordWebVitalUseCase recordVital;

    public TelemetryController(
            RecordTelemetryEventUseCase recordEvent,
            RecordWebVitalUseCase recordVital
    ) {
        this.recordEvent = Objects.requireNonNull(recordEvent, "recordEvent must not be null");
        this.recordVital = Objects.requireNonNull(recordVital, "recordVital must not be null");
    }

    public void registerRoutes(Javalin app) {
        app.post("/api/telemetry/events", this::ingestEvent);
        app.post("/api/telemetry/vitals", this::ingestVital);
    }

    private void ingestEvent(Context ctx) {
        if (ctx.bodyAsBytes().length > MAX_BODY_BYTES) {
            throw new IllegalArgumentException("Telemetry payload exceeds maximum size");
        }
        TelemetryDtos.EventIngestRequest req = ctx.bodyAsClass(TelemetryDtos.EventIngestRequest.class);
        if (req == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        recordEvent.execute(req.eventName(), req.properties());
        ctx.status(204);
    }

    private void ingestVital(Context ctx) {
        if (ctx.bodyAsBytes().length > MAX_BODY_BYTES) {
            throw new IllegalArgumentException("Telemetry payload exceeds maximum size");
        }
        TelemetryDtos.VitalIngestRequest req = ctx.bodyAsClass(TelemetryDtos.VitalIngestRequest.class);
        if (req == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        recordVital.execute(req.route(), req.metricName(), req.deviceClass(), req.value());
        ctx.status(204);
    }
}
