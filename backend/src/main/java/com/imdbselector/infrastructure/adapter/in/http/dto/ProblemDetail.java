package com.imdbselector.infrastructure.adapter.in.http.dto;

public record ProblemDetail(
        String type,
        String title,
        int status,
        String detail,
        String code,
        String traceId
) {
}
