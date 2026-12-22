package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.UserSubscription;
import com.imdbselector.infrastructure.adapter.in.http.dto.FilterCriteriaRequest;
import com.imdbselector.infrastructure.adapter.in.http.dto.UserDtos;
import io.javalin.http.Context;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

final class FilterCriteriaParser {
    private FilterCriteriaParser() {
    }

    static FilterCriteria fromRequest(FilterCriteriaRequest req) {
        if (req == null) {
            return FilterCriteria.unfiltered();
        }
        return fromTypedValues(
                req.minRating(),
                req.maxRating(),
                req.minYear(),
                req.maxYear(),
                req.minRuntime(),
                req.maxRuntime(),
                req.minVotes(),
                req.maxVotes(),
                req.genres(),
                req.mediaTypes(),
                req.keywords(),
                req.excludeSeen(),
                req.startedOnly(),
                req.query(),
                req.quickSearch(),
                req.originCountries(),
                req.certifications(),
                req.originalLanguages(),
                req.minSeasons(),
                req.maxSeasons(),
                req.seriesStatuses(),
                req.excludeSequels(),
                req.onlyOnMySubscriptions(),
                req.watchRegion(),
                req.subscriptions(),
                req.includeLists(),
                req.excludeLists()
        );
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
                ctx.queryParam("quickSearch"),
                ctx.queryParam("originCountries"),
                ctx.queryParam("certifications"),
                ctx.queryParam("originalLanguages"),
                ctx.queryParam("minSeasons"),
                ctx.queryParam("maxSeasons"),
                ctx.queryParam("seriesStatuses"),
                Boolean.parseBoolean(ctx.queryParam("excludeSequels")),
                Boolean.parseBoolean(ctx.queryParam("onlyOnMySubscriptions")),
                ctx.queryParam("watchRegion"),
                ctx.queryParam("subscriptions"),
                collectMultiParam(ctx, "includeLists"),
                collectMultiParam(ctx, "excludeLists")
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
                startedOnly,
                query,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                false,
                null,
                null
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
            String query,
            List<String> originCountries,
            List<String> certifications,
            List<String> originalLanguages,
            Integer minSeasons,
            Integer maxSeasons,
            List<String> seriesStatuses,
            boolean excludeSequels,
            boolean onlyOnMySubscriptions,
            String watchRegion,
            List<UserDtos.SubscriptionDto> subscriptions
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
                startedOnly,
                query,
                null,
                originCountries,
                certifications,
                originalLanguages,
                minSeasons,
                maxSeasons,
                seriesStatuses,
                excludeSequels,
                onlyOnMySubscriptions,
                watchRegion,
                subscriptions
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
            String query,
            String quickSearch,
            List<String> originCountries,
            List<String> certifications,
            List<String> originalLanguages,
            Integer minSeasons,
            Integer maxSeasons,
            List<String> seriesStatuses,
            boolean excludeSequels,
            boolean onlyOnMySubscriptions,
            String watchRegion,
            List<UserDtos.SubscriptionDto> subscriptions
    ) {
        return fromTypedValues(
                minRating, maxRating, minYear, maxYear, minRuntime, maxRuntime, minVotes, maxVotes,
                genres, mediaTypes, keywords, excludeSeen, startedOnly, query, quickSearch,
                originCountries, certifications, originalLanguages, minSeasons, maxSeasons, seriesStatuses,
                excludeSequels, onlyOnMySubscriptions, watchRegion, subscriptions, null, null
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
            String query,
            String quickSearch,
            List<String> originCountries,
            List<String> certifications,
            List<String> originalLanguages,
            Integer minSeasons,
            Integer maxSeasons,
            List<String> seriesStatuses,
            boolean excludeSequels,
            boolean onlyOnMySubscriptions,
            String watchRegion,
            List<UserDtos.SubscriptionDto> subscriptions,
            List<String> includeLists,
            List<String> excludeLists
    ) {
        Set<Genre> genreSet = genres == null
                ? Set.of()
                : genres.stream().map(Genre::fromLabel).collect(Collectors.toSet());
        Set<MediaType> typeSet = mediaTypes == null
                ? Set.of()
                : mediaTypes.stream().map(MediaType::fromLabel).collect(Collectors.toSet());
        Set<String> countrySet = originCountries == null ? Set.of() : Set.copyOf(originCountries);
        Set<String> certSet = certifications == null ? Set.of() : Set.copyOf(certifications);
        Set<String> langSet = originalLanguages == null ? Set.of() : Set.copyOf(originalLanguages);
        Set<String> statusSet = seriesStatuses == null ? Set.of() : Set.copyOf(seriesStatuses);
        RegionCode region = isBlank(watchRegion) ? null : RegionCode.of(watchRegion);
        Set<UserSubscription> subSet = parseSubscriptionDtos(subscriptions);
        String trimmedQuickSearch = isBlank(quickSearch) ? null : quickSearch.trim();
        Set<String> includeListSet = includeLists == null ? Set.of() : new LinkedHashSet<>(includeLists);
        Set<String> excludeListSet = excludeLists == null ? Set.of() : new LinkedHashSet<>(excludeLists);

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
                trimmedQuickSearch,
                null,
                countrySet,
                certSet,
                langSet,
                minSeasons,
                maxSeasons,
                statusSet,
                excludeSequels,
                onlyOnMySubscriptions,
                region,
                subSet,
                includeListSet,
                excludeListSet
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
                startedOnly,
                query,
                quickSearch,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                false,
                null,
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
            boolean startedOnly,
            String query,
            String quickSearch,
            String originCountries,
            String certifications,
            String originalLanguages,
            String minSeasons,
            String maxSeasons,
            String seriesStatuses,
            boolean excludeSequels,
            boolean onlyOnMySubscriptions,
            String watchRegion,
            String subscriptions
    ) {
        return fromStrings(
                minRating, maxRating, minYear, maxYear, minRuntime, maxRuntime, minVotes, maxVotes,
                genres, mediaTypes, keywords, excludeSeen, startedOnly, query, quickSearch,
                originCountries, certifications, originalLanguages, minSeasons, maxSeasons, seriesStatuses,
                excludeSequels, onlyOnMySubscriptions, watchRegion, subscriptions, List.of(), List.of()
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
            String quickSearch,
            String originCountries,
            String certifications,
            String originalLanguages,
            String minSeasons,
            String maxSeasons,
            String seriesStatuses,
            boolean excludeSequels,
            boolean onlyOnMySubscriptions,
            String watchRegion,
            String subscriptions,
            List<String> includeLists,
            List<String> excludeLists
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
        Set<String> countrySet = Set.copyOf(splitCsv(originCountries));
        Set<String> certSet = Set.copyOf(splitCsv(certifications));
        Set<String> langSet = Set.copyOf(splitCsv(originalLanguages));
        Integer minS = parseOptionalInt("minSeasons", minSeasons);
        Integer maxS = parseOptionalInt("maxSeasons", maxSeasons);
        Set<String> statusSet = Set.copyOf(splitCsv(seriesStatuses));
        RegionCode region = isBlank(watchRegion) ? null : RegionCode.of(watchRegion);
        Set<UserSubscription> subSet = parseSubscriptionsParam(subscriptions);
        Set<String> includeListSet = includeLists == null ? Set.of() : new LinkedHashSet<>(includeLists);
        Set<String> excludeListSet = excludeLists == null ? Set.of() : new LinkedHashSet<>(excludeLists);

        return new FilterCriteria(
                minR, maxR, minY, maxY, minRt, maxRt, minV, maxV,
                genreSet, typeSet, keywordList, excludeSeen, startedOnly, query, quickSearch, null,
                countrySet, certSet, langSet, minS, maxS, statusSet,
                excludeSequels, onlyOnMySubscriptions, region, subSet, includeListSet, excludeListSet);
    }

    private static List<String> collectMultiParam(Context ctx, String paramName) {
        List<String> values = ctx.queryParams(paramName);
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String raw : values) {
            if (isBlank(raw)) {
                continue;
            }
            for (String token : raw.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
            }
        }
        return List.copyOf(result);
    }

    private static Set<UserSubscription> parseSubscriptionDtos(List<UserDtos.SubscriptionDto> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        if (raw.size() > 100) {
            throw new IllegalArgumentException("At most 100 subscriptions are allowed");
        }
        Set<UserSubscription> out = new LinkedHashSet<>();
        for (UserDtos.SubscriptionDto dto : raw) {
            if (dto != null && dto.providerId() > 0 && !isBlank(dto.regionCode())) {
                out.add(UserSubscription.of(dto.providerId(), dto.regionCode()));
            }
        }
        return out;
    }

    private static Set<UserSubscription> parseSubscriptionsParam(String raw) {
        List<String> tokens = splitCsv(raw);
        if (tokens.isEmpty()) {
            return Set.of();
        }
        if (tokens.size() > 100) {
            throw new IllegalArgumentException("At most 100 subscriptions are allowed");
        }
        Set<UserSubscription> out = new LinkedHashSet<>();
        for (String token : tokens) {
            int colon = token.indexOf(':');
            if (colon <= 0 || colon >= token.length() - 1) {
                throw new IllegalArgumentException("Invalid subscription token: " + token);
            }
            int providerId = parseIntParam("subscriptions", token.substring(0, colon));
            String regionCode = token.substring(colon + 1);
            out.add(UserSubscription.of(providerId, regionCode));
        }
        return out;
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
