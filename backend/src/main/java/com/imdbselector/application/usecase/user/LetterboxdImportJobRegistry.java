package com.imdbselector.application.usecase.user;

import com.imdbselector.application.usecase.user.LetterboxdImportJobStatus.Phase;
import com.imdbselector.domain.exception.DomainException;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.valueobject.UserId;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

public final class LetterboxdImportJobRegistry implements AutoCloseable {
    private static final System.Logger FALLBACK_LOGGER = System.getLogger(LetterboxdImportJobRegistry.class.getName());
    private static final Duration JOB_RETENTION = Duration.ofMinutes(15);
    private static final int MAX_CONCURRENT_JOBS = 2;

    private final Clock clock;
    private final ExecutorService jobExecutor;
    private final BiConsumer<UUID, Throwable> unexpectedFailureObserver;
    private final Map<UUID, JobRecord> jobsById = new ConcurrentHashMap<>();
    private final Map<UserId, UUID> activeJobByUser = new ConcurrentHashMap<>();

    public LetterboxdImportJobRegistry(Clock clock) {
        this(clock, createDefaultExecutor(), defaultFailureObserver());
    }

    public LetterboxdImportJobRegistry(Clock clock, BiConsumer<UUID, Throwable> unexpectedFailureObserver) {
        this(clock, createDefaultExecutor(), unexpectedFailureObserver);
    }

    public LetterboxdImportJobRegistry(Clock clock, ExecutorService jobExecutor) {
        this(clock, jobExecutor, defaultFailureObserver());
    }

    public LetterboxdImportJobRegistry(
            Clock clock,
            ExecutorService jobExecutor,
            BiConsumer<UUID, Throwable> unexpectedFailureObserver
    ) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.jobExecutor = Objects.requireNonNull(jobExecutor, "jobExecutor must not be null");
        this.unexpectedFailureObserver = Objects.requireNonNull(
                unexpectedFailureObserver, "unexpectedFailureObserver must not be null"
        );
    }

    private static BiConsumer<UUID, Throwable> defaultFailureObserver() {
        return (jobId, failure) -> FALLBACK_LOGGER.log(
                System.Logger.Level.ERROR,
                "Letterboxd import job " + jobId + " failed unexpectedly",
                failure
        );
    }

    private static ExecutorService createDefaultExecutor() {
        AtomicInteger counter = new AtomicInteger(1);
        return Executors.newFixedThreadPool(MAX_CONCURRENT_JOBS, runnable -> {
            Thread thread = new Thread(runnable, "letterboxd-import-" + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }

    public LetterboxdImportJobStatus enqueue(
            UserId actorId,
            int totalTitlesToResolve,
            JobRunner runner
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        Objects.requireNonNull(runner, "runner must not be null");
        sweepExpired();

        UUID jobId = UUID.randomUUID();
        UUID previousActive = activeJobByUser.putIfAbsent(actorId, jobId);
        if (previousActive != null) {
            JobRecord existing = jobsById.get(previousActive);
            if (existing != null && !existing.status.phase().isTerminal()) {
                throw new DuplicateResourceException("A Letterboxd import job is already running for this account");
            }
            activeJobByUser.put(actorId, jobId);
        }

        Instant now = clock.instant();
        LetterboxdImportJobStatus initial = new LetterboxdImportJobStatus(
                jobId,
                Phase.QUEUED,
                0,
                totalTitlesToResolve,
                "Queued for import",
                now,
                now,
                null,
                null
        );
        JobRecord record = new JobRecord(actorId, initial);
        jobsById.put(jobId, record);

        JobHandle handle = new JobHandle(jobId);
        jobExecutor.submit(() -> {
            try {
                runner.run(handle);
            } catch (DomainException | IllegalArgumentException ex) {
                handle.fail(sanitizeClientMessage(ex.getMessage()));
            } catch (Throwable ex) {
                unexpectedFailureObserver.accept(jobId, ex);
                handle.fail("Letterboxd import failed due to an unexpected server error. Reference: " + jobId);
            } finally {
                activeJobByUser.remove(actorId, jobId);
            }
        });
        return initial;
    }

    private static String sanitizeClientMessage(String message) {
        if (message == null || message.isBlank()) {
            return "Letterboxd import could not be completed.";
        }
        return message.trim();
    }

    public Optional<LetterboxdImportJobStatus> findJob(UserId actorId, UUID jobId) {
        if (actorId == null || jobId == null) {
            return Optional.empty();
        }
        sweepExpired();
        JobRecord record = jobsById.get(jobId);
        if (record == null || !actorId.equals(record.actorId)) {
            return Optional.empty();
        }
        return Optional.of(record.status);
    }

    public Optional<LetterboxdImportJobStatus> findActiveJob(UserId actorId) {
        if (actorId == null) {
            return Optional.empty();
        }
        sweepExpired();
        UUID activeId = activeJobByUser.get(actorId);
        if (activeId == null) {
            return Optional.empty();
        }
        JobRecord record = jobsById.get(activeId);
        if (record == null || record.status.phase().isTerminal()) {
            return Optional.empty();
        }
        return Optional.of(record.status);
    }

    private void sweepExpired() {
        Instant cutoff = clock.instant().minus(JOB_RETENTION);
        Iterator<Map.Entry<UUID, JobRecord>> it = jobsById.entrySet().iterator();
        while (it.hasNext()) {
            JobRecord record = it.next().getValue();
            if (record.status.phase().isTerminal() && record.status.updatedAt().isBefore(cutoff)) {
                it.remove();
            }
        }
    }

    @Override
    public void close() {
        jobExecutor.shutdownNow();
    }

    @FunctionalInterface
    public interface JobRunner {
        void run(JobHandle handle);
    }

    public final class JobHandle {
        private final UUID jobId;

        private JobHandle(UUID jobId) {
            this.jobId = jobId;
        }

        public void updateProgress(Phase phase, int processedTitles, int totalTitlesToResolve, String stepLabel) {
            Instant now = clock.instant();
            jobsById.computeIfPresent(jobId, (id, rec) -> {
                rec.status = new LetterboxdImportJobStatus(
                        jobId,
                        phase,
                        processedTitles,
                        totalTitlesToResolve,
                        stepLabel,
                        rec.status.startedAt(),
                        now,
                        null,
                        null
                );
                return rec;
            });
        }

        public void complete(LetterboxdImportReport report) {
            Instant now = clock.instant();
            jobsById.computeIfPresent(jobId, (id, rec) -> {
                int total = rec.status.totalTitlesToResolve();
                rec.status = new LetterboxdImportJobStatus(
                        jobId,
                        Phase.COMPLETED,
                        total,
                        total,
                        "Completed",
                        rec.status.startedAt(),
                        now,
                        report,
                        null
                );
                return rec;
            });
        }

        public void fail(String message) {
            Instant now = clock.instant();
            jobsById.computeIfPresent(jobId, (id, rec) -> {
                rec.status = new LetterboxdImportJobStatus(
                        jobId,
                        Phase.FAILED,
                        rec.status.processedTitles(),
                        rec.status.totalTitlesToResolve(),
                        "Failed",
                        rec.status.startedAt(),
                        now,
                        null,
                        message
                );
                return rec;
            });
        }
    }

    private static final class JobRecord {
        private final UserId actorId;
        private volatile LetterboxdImportJobStatus status;

        private JobRecord(UserId actorId, LetterboxdImportJobStatus status) {
            this.actorId = actorId;
            this.status = status;
        }
    }
}
