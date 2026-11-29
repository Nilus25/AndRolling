package com.imdbselector.infrastructure.adapter.in.http.dto;

/**
 * RFC 9457 Problem Details payload for HTTP error responses.
 */
public record ProblemDetail(
        String type,
        String title,
        int status,
        String detail,
        String code,
        String traceId
) {
}
