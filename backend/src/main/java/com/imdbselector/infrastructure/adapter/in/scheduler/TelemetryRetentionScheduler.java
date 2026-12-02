package com.imdbselector.infrastructure.adapter.in.scheduler;

import com.imdbselector.application.usecase.telemetry.PruneTelemetryUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class TelemetryRetentionScheduler implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(TelemetryRetentionScheduler.class);

    private final PruneTelemetryUseCase pruneUseCase;
    private final ScheduledExecutorService executor;

    public TelemetryRetentionScheduler(PruneTelemetryUseCase pruneUseCase, boolean enabled) {
        this.pruneUseCase = Objects.requireNonNull(pruneUseCase, "pruneUseCase must not be null");
        if (!enabled) {
            this.executor = null;
            return;
        }
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "telemetry-retention-scheduler");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.scheduleWithFixedDelay(this::runSafely, 1, 24, TimeUnit.HOURS);
        log.info("TelemetryRetentionScheduler started with 24h interval");
    }

    private void runSafely() {
        try {
            long deleted = pruneUseCase.execute();
            if (deleted > 0) {
                log.info("Pruned {} expired telemetry rollup rows", deleted);
            }
        } catch (Exception ex) {
            log.warn("Telemetry retention prune failed: {}", ex.getMessage());
        }
    }

    @Override
    public void close() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
