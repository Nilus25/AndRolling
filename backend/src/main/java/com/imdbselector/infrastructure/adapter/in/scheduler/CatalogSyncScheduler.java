package com.imdbselector.infrastructure.adapter.in.scheduler;

import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase.SyncReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class CatalogSyncScheduler implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(CatalogSyncScheduler.class);

    private final SyncMediaCatalogUseCase syncUseCase;
    private final ScheduledExecutorService executor;

    public CatalogSyncScheduler(
            SyncMediaCatalogUseCase syncUseCase,
            boolean enabled,
            int intervalMinutes
    ) {
        this.syncUseCase = Objects.requireNonNull(syncUseCase, "syncUseCase must not be null");
        if (!enabled) {
            this.executor = null;
            return;
        }
        int safeIntervalMinutes = Math.max(1, intervalMinutes);
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "catalog-sync-scheduler");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.scheduleWithFixedDelay(
                this::runSafely,
                safeIntervalMinutes,
                safeIntervalMinutes,
                TimeUnit.MINUTES
        );
        log.info("CatalogSyncScheduler started with interval={} minutes", safeIntervalMinutes);
    }

    private void runSafely() {
        try {
            SyncReport report = syncUseCase.execute();
            log.info("Catalog sync batch completed: backfilled={} discovered={} omdbEnriched={}",
                    report.backfilledCount(), report.discoveredCount(), report.omdbEnrichedCount());
        } catch (RuntimeException ex) {
            log.warn("Catalog sync batch failed: {}", ex.getMessage());
        }
    }

    @Override
    public void close() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
