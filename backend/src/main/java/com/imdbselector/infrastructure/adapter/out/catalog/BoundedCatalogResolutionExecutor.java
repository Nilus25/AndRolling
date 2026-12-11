package com.imdbselector.infrastructure.adapter.out.catalog;

import com.imdbselector.application.port.out.AsyncCatalogResolutionExecutor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

public final class BoundedCatalogResolutionExecutor implements AsyncCatalogResolutionExecutor {

    @Override
    public RatePermit createRatePermit(int requestsPerSecond) {
        return new RatePacer(requestsPerSecond);
    }

    @Override
    public <I, O> List<O> runConcurrentBatch(
            List<I> inputs,
            int maxWorkers,
            String threadNamePrefix,
            Function<I, O> task
    ) {
        Objects.requireNonNull(inputs, "inputs must not be null");
        Objects.requireNonNull(task, "task must not be null");
        if (inputs.isEmpty()) {
            return List.of();
        }
        String prefix = threadNamePrefix == null || threadNamePrefix.isBlank()
                ? "catalog-resolve-worker"
                : threadNamePrefix;
        int threads = Math.min(Math.max(1, maxWorkers), inputs.size());
        ExecutorService pool = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, prefix);
            thread.setDaemon(true);
            return thread;
        });
        try {
            List<CompletableFuture<O>> futures = new ArrayList<>(inputs.size());
            for (I input : inputs) {
                futures.add(CompletableFuture.supplyAsync(() -> task.apply(input), pool));
            }
            List<O> results = new ArrayList<>(futures.size());
            for (CompletableFuture<O> future : futures) {
                results.add(future.join());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static final class RatePacer implements RatePermit {
        private final long intervalNanos;
        private long nextAllowedNanos;

        private RatePacer(int requestsPerSecond) {
            this.intervalNanos = 1_000_000_000L / Math.max(1, requestsPerSecond);
            this.nextAllowedNanos = System.nanoTime();
        }

        @Override
        public void acquire() {
            long waitNanos;
            synchronized (this) {
                long now = System.nanoTime();
                if (now >= nextAllowedNanos) {
                    nextAllowedNanos = now + intervalNanos;
                    waitNanos = 0L;
                } else {
                    waitNanos = nextAllowedNanos - now;
                    nextAllowedNanos += intervalNanos;
                }
            }
            sleepNanos(waitNanos);
        }

        @Override
        public void pauseSeconds(int seconds) {
            long delayNanos = Math.max(1L, seconds) * 1_000_000_000L;
            synchronized (this) {
                long target = System.nanoTime() + delayNanos;
                if (target > nextAllowedNanos) {
                    nextAllowedNanos = target;
                }
            }
            sleepNanos(delayNanos);
        }

        private static void sleepNanos(long nanos) {
            if (nanos <= 0L) {
                return;
            }
            long millis = nanos / 1_000_000L;
            int extraNanos = (int) (nanos % 1_000_000L);
            try {
                Thread.sleep(millis, extraNanos);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
