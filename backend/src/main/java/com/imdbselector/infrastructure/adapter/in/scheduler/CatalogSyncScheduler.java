package com.imdbselector.infrastructure.adapter.in.scheduler;

import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase;
import com.imdbselector.application.usecase.catalog.SyncMediaCatalogUseCase.TmdbSyncReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class CatalogSyncScheduler implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(CatalogSyncScheduler.class);

    private final SyncMediaCatalogUseCase syncUseCase;
    private final ScheduledExecutorService tmdbExecutor;
    private final ScheduledExecutorService omdbExecutor;

    public CatalogSyncScheduler(
            SyncMediaCatalogUseCase syncUseCase,
            boolean enabled,
            int tmdbIntervalMinutes
    ) {
        this(syncUseCase, enabled, enabled, tmdbIntervalMinutes, false, tmdbIntervalMinutes);
    }

    public CatalogSyncScheduler(
            SyncMediaCatalogUseCase syncUseCase,
            boolean enabled,
            boolean tmdbEnabled,
            int tmdbIntervalMinutes,
            boolean omdbEnabled,
            int omdbIntervalMinutes
    ) {
        this(
                syncUseCase,
                enabled,
                tmdbEnabled,
                Duration.ofMinutes(Math.max(1, tmdbIntervalMinutes)),
                omdbEnabled,
                omdbIntervalMinutes
        );
    }

    public CatalogSyncScheduler(
            SyncMediaCatalogUseCase syncUseCase,
            boolean enabled,
            boolean tmdbEnabled,
            Duration tmdbInterval,
            boolean omdbEnabled,
            int omdbIntervalMinutes
    ) {
        this.syncUseCase = Objects.requireNonNull(syncUseCase, "syncUseCase must not be null");
        if (!enabled) {
            this.tmdbExecutor = null;
            this.omdbExecutor = null;
            return;
        }
        if (tmdbEnabled) {
            long safeTmdbSeconds = Math.max(1L, tmdbInterval == null ? 60L : tmdbInterval.toSeconds());
            this.tmdbExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "catalog-tmdb-sync-scheduler");
                thread.setDaemon(true);
                return thread;
            });
            this.tmdbExecutor.scheduleWithFixedDelay(
                    this::runTmdbSafely,
                    safeTmdbSeconds,
                    safeTmdbSeconds,
                    TimeUnit.SECONDS
            );
            log.info("CatalogSyncScheduler TMDB pass started with interval={} seconds", safeTmdbSeconds);
        } else {
            this.tmdbExecutor = null;
        }

        if (omdbEnabled) {
            int safeOmdbMinutes = Math.max(1, omdbIntervalMinutes);
            this.omdbExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "catalog-omdb-sync-scheduler");
                thread.setDaemon(true);
                return thread;
            });
            this.omdbExecutor.scheduleWithFixedDelay(
                    this::runOmdbSafely,
                    safeOmdbMinutes,
                    safeOmdbMinutes,
                    TimeUnit.MINUTES
            );
            log.info("CatalogSyncScheduler OMDb pass started with interval={} minutes", safeOmdbMinutes);
        } else {
            this.omdbExecutor = null;
        }
    }

    private void runTmdbSafely() {
        try {
            TmdbSyncReport report = syncUseCase.executeTmdbPass();
            log.info("TMDB sync batch completed: backfilled={} discovered={}",
                    report.backfilledCount(), report.discoveredCount());
        } catch (RuntimeException ex) {
            log.warn("TMDB sync batch failed: {}", ex.getMessage());
        }
    }

    private void runOmdbSafely() {
        try {
            int enrichedCount = syncUseCase.executeOmdbPass();
            log.info("OMDb enrichment batch completed: omdbEnriched={}", enrichedCount);
        } catch (RuntimeException ex) {
            log.warn("OMDb enrichment batch failed: {}", ex.getMessage());
        }
    }

    @Override
    public void close() {
        if (tmdbExecutor != null) {
            tmdbExecutor.shutdownNow();
        }
        if (omdbExecutor != null) {
            omdbExecutor.shutdownNow();
        }
    }
}
