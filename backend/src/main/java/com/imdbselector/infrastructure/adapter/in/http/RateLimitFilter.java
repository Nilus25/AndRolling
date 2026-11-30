package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.infrastructure.adapter.in.http.dto.ProblemDetail;
import io.javalin.Javalin;
import io.javalin.http.Context;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * Bounded in-memory sliding-window IP rate limiter for sensitive public endpoints.
 */
public final class RateLimitFilter {
    public static final int DEFAULT_MAX_TRACKED_KEYS = 10_000;

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final boolean trustProxy;
    private final int maxTrackedKeys;
    private final Set<String> methods;
    private final ConcurrentHashMap<String, Deque<Instant>> hitsByKey = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> lastSweep = new AtomicReference<>(Instant.EPOCH);

    public RateLimitFilter(int maxRequests, Duration window, Clock clock) {
        this(maxRequests, window, clock, false, DEFAULT_MAX_TRACKED_KEYS, Set.of("POST"));
    }

    public RateLimitFilter(int maxRequests, Duration window, Clock clock, Set<String> methods) {
        this(maxRequests, window, clock, false, DEFAULT_MAX_TRACKED_KEYS, methods);
    }

    public RateLimitFilter(int maxRequests, Duration window, Clock clock, boolean trustProxy, int maxTrackedKeys) {
        this(maxRequests, window, clock, trustProxy, maxTrackedKeys, Set.of("POST"));
    }

    public RateLimitFilter(
            int maxRequests,
            Duration window,
            Clock clock,
            boolean trustProxy,
            int maxTrackedKeys,
            Set<String> methods
    ) {
        if (maxRequests <= 0) {
            throw new IllegalArgumentException("maxRequests must be positive");
        }
        if (maxTrackedKeys <= 0) {
            throw new IllegalArgumentException("maxTrackedKeys must be positive");
        }
        if (methods == null || methods.isEmpty()) {
            throw new IllegalArgumentException("methods must not be empty");
        }
        this.maxRequests = maxRequests;
        this.window = Objects.requireNonNull(window);
        this.clock = Objects.requireNonNull(clock);
        this.trustProxy = trustProxy;
        this.maxTrackedKeys = maxTrackedKeys;
        this.methods = methods.stream()
                .map(m -> Objects.requireNonNull(m, "method must not be null").trim().toUpperCase(Locale.ROOT))
                .filter(m -> !m.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        if (this.methods.isEmpty()) {
            throw new IllegalArgumentException("methods must not be empty");
        }
    }

    public void register(Javalin app, String... paths) {
        for (String path : paths) {
            app.before(path, this::enforce);
        }
    }

    private void enforce(Context ctx) {
        String method = ctx.method().name().toUpperCase(Locale.ROOT);
        if (!methods.contains(method)) {
            return;
        }
        Instant now = clock.instant();
        Instant cutoff = now.minus(window);
        sweepIfDue(now, cutoff);

        String matched = ctx.matchedPath();
        String routeKey = (matched == null || matched.isBlank()) ? ctx.path() : matched;
        String key = clientIp(ctx) + ":" + method + ":" + routeKey;
        if (!hitsByKey.containsKey(key) && hitsByKey.size() >= maxTrackedKeys) {
            evictExpired(cutoff);
            if (hitsByKey.size() >= maxTrackedKeys) {
                reject(ctx);
                return;
            }
        }

        Deque<Instant> timestamps = hitsByKey.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            pruneDeque(timestamps, cutoff);
            if (timestamps.size() >= maxRequests) {
                reject(ctx);
                return;
            }
            timestamps.addLast(now);
        }
    }

    private void sweepIfDue(Instant now, Instant cutoff) {
        Instant previous = lastSweep.get();
        if (Duration.between(previous, now).compareTo(window) >= 0 && lastSweep.compareAndSet(previous, now)) {
            evictExpired(cutoff);
        }
    }

    private void evictExpired(Instant cutoff) {
        Iterator<Map.Entry<String, Deque<Instant>>> iterator = hitsByKey.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Deque<Instant>> entry = iterator.next();
            Deque<Instant> timestamps = entry.getValue();
            synchronized (timestamps) {
                pruneDeque(timestamps, cutoff);
                if (timestamps.isEmpty()) {
                    iterator.remove();
                }
            }
        }
    }

    private static void pruneDeque(Deque<Instant> timestamps, Instant cutoff) {
        while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
            timestamps.pollFirst();
        }
    }

    private void reject(Context ctx) {
        String traceId = ctx.attribute("traceId");
        if (traceId == null) {
            traceId = UUID.randomUUID().toString();
            ctx.header("X-Trace-Id", traceId);
        }
        ProblemDetail problem = new ProblemDetail(
                "https://imdbselector.local/errors/rate-limited",
                "Too Many Requests",
                429,
                "Too many requests. Please try again later.",
                "RATE_LIMITED",
                traceId
        );
        ctx.header("Retry-After", String.valueOf(window.toSeconds()));
        ctx.status(429).contentType("application/problem+json").json(problem);
        ctx.skipRemainingHandlers();
    }

    private String clientIp(Context ctx) {
        if (!trustProxy) {
            return ctx.ip();
        }
        String forwarded = ctx.header("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] parts = forwarded.split(",");
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = parts[i].trim();
                if (!candidate.isEmpty()) {
                    return candidate;
                }
            }
        }
        return ctx.ip();
    }
}
