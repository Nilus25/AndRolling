package com.imdbselector.infrastructure.adapter.in.scheduler;

import com.imdbselector.application.usecase.watchlist.PurgeDeletedWatchlistsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class WatchlistPurgeScheduler implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(WatchlistPurgeScheduler.class);

    private final PurgeDeletedWatchlistsUseCase purgeUseCase;
    private final ScheduledExecutorService executor;

    public WatchlistPurgeScheduler(PurgeDeletedWatchlistsUseCase purgeUseCase, boolean enabled) {
        this.purgeUseCase = Objects.requireNonNull(purgeUseCase, "purgeUseCase must not be null");
        if (!enabled) {
            this.executor = null;
            return;
        }
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "watchlist-purge-scheduler");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.scheduleWithFixedDelay(this::runSafely, 1, 24, TimeUnit.HOURS);
        log.info("WatchlistPurgeScheduler started with 24h interval");
    }

    private void runSafely() {
        try {
            int purged = purgeUseCase.execute();
            if (purged > 0) {
                log.info("Purged {} expired soft-deleted watchlists", purged);
            }
        } catch (Exception ex) {
            log.warn("Watchlist purge failed: {}", ex.getMessage());
        }
    }

    @Override
    public void close() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
