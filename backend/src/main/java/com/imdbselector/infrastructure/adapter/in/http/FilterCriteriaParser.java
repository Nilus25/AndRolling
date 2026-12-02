package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.ReleaseYear;
import io.javalin.http.Context;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

final class FilterCriteriaParser {
    private FilterCriteriaParser() {
    }

    static FilterCriteria fromQueryParams(Context ctx) {
        return fromStrings(
                ctx.queryParam("minRating"),
                ctx.queryParam("maxRating"),
                ctx.queryParam("minYear"),
                ctx.queryParam("maxYear"),
                ctx.queryParam("minRuntime"),
                ctx.queryParam("maxRuntime"),
                ctx.queryParam("minVotes"),
                ctx.queryParam("maxVotes"),
                ctx.queryParam("genres"),
                ctx.queryParam("mediaTypes"),
                ctx.queryParam("keywords"),
                Boolean.parseBoolean(ctx.queryParam("excludeSeen")),
                Boolean.parseBoolean(ctx.queryParam("startedOnly")),
                ctx.queryParam("query"),
                ctx.queryParam("quickSearch")
        );
    }

    static FilterCriteria fromTypedValues(
            BigDecimal minRating,
            BigDecimal maxRating,
            Integer minYear,
            Integer maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            List<String> genres,
            List<String> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            String query
    ) {
        return fromTypedValues(
                minRating,
                maxRating,
                minYear,
                maxYear,
                minRuntime,
                maxRuntime,
                minVotes,
                maxVotes,
                genres,
                mediaTypes,
                keywords,
                excludeSeen,
                false,
                query
        );
    }

    static FilterCriteria fromTypedValues(
            BigDecimal minRating,
            BigDecimal maxRating,
            Integer minYear,
            Integer maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            List<String> genres,
            List<String> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            boolean startedOnly,
            String query
    ) {
        Set<Genre> genreSet = genres == null
                ? Set.of()
                : genres.stream().map(Genre::fromLabel).collect(Collectors.toSet());
        Set<MediaType> typeSet = mediaTypes == null
                ? Set.of()
                : mediaTypes.stream().map(MediaType::fromLabel).collect(Collectors.toSet());
        return new FilterCriteria(
                minRating == null ? null : new Rating(minRating),
                maxRating == null ? null : new Rating(maxRating),
                minYear == null ? null : new ReleaseYear(minYear),
                maxYear == null ? null : new ReleaseYear(maxYear),
                minRuntime,
                maxRuntime,
                minVotes,
                maxVotes,
                genreSet,
                typeSet,
                keywords,
                excludeSeen,
                startedOnly,
                query,
                null
        );
    }

    static FilterCriteria fromStrings(
            String minRating,
            String maxRating,
            String minYear,
            String maxYear,
            String minRuntime,
            String maxRuntime,
            String minVotes,
            String maxVotes,
            String genres,
            String mediaTypes,
            String keywords,
            boolean excludeSeen,
            String query,
            String quickSearch
    ) {
        return fromStrings(
                minRating,
                maxRating,
                minYear,
                maxYear,
                minRuntime,
                maxRuntime,
                minVotes,
                maxVotes,
                genres,
                mediaTypes,
                keywords,
                excludeSeen,
                false,
                query,
                quickSearch
        );
    }

    static FilterCriteria fromStrings(
            String minRating,
            String maxRating,
            String minYear,
            String maxYear,
            String minRuntime,
            String maxRuntime,
            String minVotes,
            String maxVotes,
            String genres,
            String mediaTypes,
            String keywords,
            boolean excludeSeen,
            boolean startedOnly,
            String query,
            String quickSearch
    ) {
        Rating minR = isBlank(minRating) ? null : Rating.of(minRating);
        Rating maxR = isBlank(maxRating) ? null : Rating.of(maxRating);
        ReleaseYear minY = isBlank(minYear) ? null : new ReleaseYear(parseIntParam("minYear", minYear));
        ReleaseYear maxY = isBlank(maxYear) ? null : new ReleaseYear(parseIntParam("maxYear", maxYear));
        Integer minRt = parseOptionalInt("minRuntime", minRuntime);
        Integer maxRt = parseOptionalInt("maxRuntime", maxRuntime);
        Integer minV = parseOptionalInt("minVotes", minVotes);
        Integer maxV = parseOptionalInt("maxVotes", maxVotes);

        Set<Genre> genreSet = splitCsv(genres).stream().map(Genre::fromLabel).collect(Collectors.toSet());
        Set<MediaType> typeSet = splitCsv(mediaTypes).stream().map(MediaType::fromLabel).collect(Collectors.toSet());
        List<String> keywordList = splitCsv(keywords);

        return new FilterCriteria(
                minR, maxR, minY, maxY, minRt, maxRt, minV, maxV,
                genreSet, typeSet, keywordList, excludeSeen, startedOnly, query, quickSearch);
    }

    static Integer parseOptionalInt(String paramName, String raw) {
        if (isBlank(raw)) {
            return null;
        }
        return parseIntParam(paramName, raw);
    }

    static int parseIntParam(String paramName, String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid integer for '" + paramName + "': " + raw);
        }
    }

    static Set<MediaId> parseMediaIdSet(String raw) {
        return splitCsv(raw).stream()
                .map(MediaId::fromString)
                .collect(Collectors.toSet());
    }

    private static List<String> splitCsv(String raw) {
        if (isBlank(raw)) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static boolean isBlank(String raw) {
        return raw == null || raw.isBlank();
    }
}
