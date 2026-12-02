package com.imdbselector.infrastructure.adapter.in.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.imdbselector.domain.exception.DomainException;
import com.imdbselector.domain.exception.DuplicateResourceException;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.InvalidCsvException;
import com.imdbselector.domain.exception.InvalidQueryException;
import com.imdbselector.domain.exception.NoMatchingMediaException;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.exception.UnprocessableEntityException;
import com.imdbselector.infrastructure.adapter.in.http.dto.ProblemDetail;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpResponseException;
import org.jooq.exception.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

public final class HttpObservability {
    private static final Logger log = LoggerFactory.getLogger(HttpObservability.class);
    private static final String TRACE_ID_HEADER = "X-Trace-Id";
    private static final String TRACE_ID_ATTR = "traceId";
    private static final String START_NANOS_ATTR = "startNanos";
    private static final Pattern SAFE_TRACE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    private HttpObservability() {
    }

    public static void register(Javalin app) {
        app.before(ctx -> {
            String traceId = resolveTraceId(ctx.header(TRACE_ID_HEADER));
            ctx.attribute(TRACE_ID_ATTR, traceId);
            ctx.attribute(START_NANOS_ATTR, System.nanoTime());
            ctx.header(TRACE_ID_HEADER, traceId);
            MDC.put(TRACE_ID_ATTR, traceId);
        });

        app.after(ctx -> {
            Long start = ctx.attribute(START_NANOS_ATTR);
            long durationMs = start == null ? -1 : (System.nanoTime() - start) / 1_000_000;
            log.info("{} {} -> {} ({} ms)", ctx.method(), ctx.path(), ctx.status().getCode(), durationMs);
            MDC.remove(TRACE_ID_ATTR);
        });

        app.exception(DomainException.class, (e, ctx) -> {
            String traceId = traceIdOf(ctx);
            ProblemDetail problem = switch (e) {
                case ResourceNotFoundException ex -> problem(404, "Not Found", "NOT_FOUND", ex.getMessage(), traceId);
                case NoMatchingMediaException ex -> problem(404, "No Matching Media", "NO_MATCHING_MEDIA", ex.getMessage(), traceId);
                case DuplicateResourceException ex -> problem(409, "Conflict", "CONFLICT", ex.getMessage(), traceId);
                case InvalidCsvException ex -> problem(400, "Invalid CSV", "INVALID_CSV", ex.getMessage(), traceId);
                case InvalidQueryException ex -> problem(400, "Invalid Query", "INVALID_QUERY", ex.getMessage(), traceId);
                case UnauthorizedException ex -> problem(401, "Unauthorized", "UNAUTHORIZED", ex.getMessage(), traceId);
                case ForbiddenException ex -> problem(403, "Forbidden", "FORBIDDEN", ex.getMessage(), traceId);
                case UnprocessableEntityException ex -> problem(422, "Unprocessable Entity", "UNPROCESSABLE_ENTITY", ex.getMessage(), traceId);
            };
            writeProblem(ctx, problem);
        });

        app.exception(IllegalArgumentException.class, (e, ctx) ->
                writeProblem(ctx, problem(400, "Bad Request", "BAD_REQUEST", e.getMessage(), traceIdOf(ctx))));

        app.exception(JsonProcessingException.class, (e, ctx) ->
                writeProblem(ctx, problem(400, "Bad Request", "BAD_REQUEST", "Malformed JSON request body", traceIdOf(ctx))));

        app.exception(HttpResponseException.class, (e, ctx) -> {
            int status = e.getStatus();
            String code = status == 400 ? "BAD_REQUEST" : "HTTP_" + status;
            String title = status == 400 ? "Bad Request" : "HTTP Error";
            String detail = status >= 500 ? "An unexpected error occurred." : e.getMessage();
            writeProblem(ctx, problem(status, title, code, detail, traceIdOf(ctx)));
        });

        app.exception(DataAccessException.class, (e, ctx) -> {
            String traceId = traceIdOf(ctx);
            String sqlState = e.sqlState();
            if ("23505".equals(sqlState)) {
                writeProblem(ctx, problem(409, "Conflict", "CONFLICT", "Resource already exists.", traceId));
                return;
            }
            if ("23503".equals(sqlState)) {
                writeProblem(ctx, problem(409, "Conflict", "CONFLICT", "Referenced resource constraint violation.", traceId));
                return;
            }
            log.error("Unhandled persistence error on {} {}", ctx.method(), ctx.path(), e);
            writeProblem(ctx, problem(500, "Internal Server Error", "INTERNAL_ERROR", "An unexpected error occurred.", traceId));
        });

        app.exception(Exception.class, (e, ctx) -> {
            String traceId = traceIdOf(ctx);
            log.error("Unhandled technical error on {} {}", ctx.method(), ctx.path(), e);
            writeProblem(ctx, problem(
                    500,
                    "Internal Server Error",
                    "INTERNAL_ERROR",
                    "An unexpected error occurred.",
                    traceId
            ));
        });
    }

    static String resolveTraceId(String incoming) {
        if (incoming != null) {
            String trimmed = incoming.trim();
            if (SAFE_TRACE_ID_PATTERN.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static void writeProblem(Context ctx, ProblemDetail problem) {
        ctx.status(problem.status())
                .contentType("application/problem+json")
                .json(problem);
    }

    private static ProblemDetail problem(int status, String title, String code, String detail, String traceId) {
        return new ProblemDetail(
                "https://imdbselector.local/errors/" + code.toLowerCase().replace('_', '-'),
                title,
                status,
                detail,
                code,
                traceId
        );
    }

    private static String traceIdOf(Context ctx) {
        String traceId = ctx.attribute(TRACE_ID_ATTR);
        return traceId != null ? traceId : "unknown";
    }
}
