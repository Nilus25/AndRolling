package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.query.QueryExpression;
import com.imdbselector.domain.query.QueryParser;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public record FilterCriteria(
        Rating minRating,
        Rating maxRating,
        ReleaseYear minYear,
        ReleaseYear maxYear,
        Integer minRuntime,
        Integer maxRuntime,
        Integer minVotes,
        Integer maxVotes,
        Set<Genre> genres,
        Set<MediaType> mediaTypes,
        List<String> keywords,
        boolean excludeSeen,
        boolean startedOnly,
        String query,
        String quickSearch,
        QueryExpression compiledQuery,
        Set<String> originCountries,
        Set<String> certifications,
        Set<String> originalLanguages,
        Integer minSeasons,
        Integer maxSeasons,
        Set<String> seriesStatuses,
        boolean excludeSequels,
        boolean onlyOnMySubscriptions,
        RegionCode watchRegion,
        Set<Integer> subscriptionProviderIds
) {
    public FilterCriteria {
        if (minRating != null && maxRating != null && minRating.compareTo(maxRating) > 0) {
            throw new IllegalArgumentException("minRating must be <= maxRating");
        }
        if (minYear != null && maxYear != null && minYear.compareTo(maxYear) > 0) {
            throw new IllegalArgumentException("minYear must be <= maxYear");
        }
        if (minRuntime != null && minRuntime < 0) {
            throw new IllegalArgumentException("minRuntime must be >= 0");
        }
        if (maxRuntime != null && maxRuntime < 0) {
            throw new IllegalArgumentException("maxRuntime must be >= 0");
        }
        if (minRuntime != null && maxRuntime != null && minRuntime > maxRuntime) {
            throw new IllegalArgumentException("minRuntime must be <= maxRuntime");
        }
        if (minVotes != null && minVotes < 0) {
            throw new IllegalArgumentException("minVotes must be >= 0");
        }
        if (maxVotes != null && maxVotes < 0) {
            throw new IllegalArgumentException("maxVotes must be >= 0");
        }
        if (minVotes != null && maxVotes != null && minVotes > maxVotes) {
            throw new IllegalArgumentException("minVotes must be <= maxVotes");
        }
        if (minSeasons != null && minSeasons < 0) {
            throw new IllegalArgumentException("minSeasons must be >= 0");
        }
        if (maxSeasons != null && maxSeasons < 0) {
            throw new IllegalArgumentException("maxSeasons must be >= 0");
        }
        if (minSeasons != null && maxSeasons != null && minSeasons > maxSeasons) {
            throw new IllegalArgumentException("minSeasons must be <= maxSeasons");
        }
        genres = (genres == null || genres.isEmpty())
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(genres));
        mediaTypes = (mediaTypes == null || mediaTypes.isEmpty())
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(mediaTypes));
        keywords = keywords == null ? List.of() : keywords.stream()
                .filter(k -> k != null && !k.isBlank())
                .map(String::trim)
                .toList();
        query = (query == null || query.isBlank()) ? null : query.trim();
        quickSearch = (quickSearch == null || quickSearch.isBlank()) ? null : quickSearch.trim();
        if (compiledQuery == null && query != null) {
            compiledQuery = QueryParser.parse(query);
        }
        originCountries = normalizeUpperSet(originCountries);
        certifications = normalizeTrimmedSet(certifications);
        originalLanguages = normalizeLowerSet(originalLanguages);
        seriesStatuses = normalizeLowerSet(seriesStatuses);
        subscriptionProviderIds = normalizePositiveIds(subscriptionProviderIds);
    }

    public FilterCriteria(
            Rating minRating,
            Rating maxRating,
            ReleaseYear minYear,
            ReleaseYear maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            Set<Genre> genres,
            Set<MediaType> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            boolean startedOnly,
            String query,
            String quickSearch,
            QueryExpression compiledQuery
    ) {
        this(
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
                compiledQuery,
                Set.of(),
                Set.of(),
                Set.of(),
                null,
                null,
                Set.of(),
                false,
                false,
                null,
                Set.of()
        );
    }

    public FilterCriteria(
            Rating minRating,
            Rating maxRating,
            ReleaseYear minYear,
            ReleaseYear maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            Set<Genre> genres,
            Set<MediaType> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            String query,
            String quickSearch,
            QueryExpression compiledQuery
    ) {
        this(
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
                quickSearch,
                compiledQuery
        );
    }

    public FilterCriteria(
            Rating minRating,
            Rating maxRating,
            ReleaseYear minYear,
            ReleaseYear maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            Set<Genre> genres,
            Set<MediaType> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            boolean startedOnly,
            String query,
            String quickSearch
    ) {
        this(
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
                null
        );
    }

    public FilterCriteria(
            Rating minRating,
            Rating maxRating,
            ReleaseYear minYear,
            ReleaseYear maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            Set<Genre> genres,
            Set<MediaType> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            String query,
            String quickSearch
    ) {
        this(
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
                quickSearch,
                null
        );
    }

    public FilterCriteria(
            Rating minRating,
            Rating maxRating,
            ReleaseYear minYear,
            ReleaseYear maxYear,
            Integer minRuntime,
            Integer maxRuntime,
            Integer minVotes,
            Integer maxVotes,
            Set<Genre> genres,
            Set<MediaType> mediaTypes,
            List<String> keywords,
            boolean excludeSeen,
            String query
    ) {
        this(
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
                null,
                null
        );
    }

    public FilterCriteria(
            Rating minRating,
            Rating maxRating,
            ReleaseYear minYear,
            ReleaseYear maxYear,
            Set<Genre> genres,
            Set<MediaType> mediaTypes,
            List<String> keywords,
            boolean excludeSeen
    ) {
        this(
                minRating,
                maxRating,
                minYear,
                maxYear,
                null,
                null,
                null,
                null,
                genres,
                mediaTypes,
                keywords,
                excludeSeen,
                false,
                null,
                null,
                null
        );
    }

    public FilterCriteria forGuest() {
        if (!excludeSeen && !startedOnly) {
            return this;
        }
        return new FilterCriteria(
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
                false,
                false,
                query,
                quickSearch,
                compiledQuery,
                originCountries,
                certifications,
                originalLanguages,
                minSeasons,
                maxSeasons,
                seriesStatuses,
                excludeSequels,
                onlyOnMySubscriptions,
                watchRegion,
                subscriptionProviderIds
        );
    }

    public static FilterCriteria unfiltered() {
        return new FilterCriteria(null, null, null, null, Set.of(), Set.of(), List.of(), false);
    }

    private static Set<String> normalizeUpperSet(Set<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String value : raw) {
            if (value != null && !value.isBlank()) {
                out.add(value.trim().toUpperCase(Locale.ROOT));
            }
        }
        return Collections.unmodifiableSet(out);
    }

    private static Set<String> normalizeLowerSet(Set<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String value : raw) {
            if (value != null && !value.isBlank()) {
                out.add(value.trim().toLowerCase(Locale.ROOT));
            }
        }
        return Collections.unmodifiableSet(out);
    }

    private static Set<String> normalizeTrimmedSet(Set<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String value : raw) {
            if (value != null && !value.isBlank()) {
                out.add(value.trim());
            }
        }
        return Collections.unmodifiableSet(out);
    }

    private static Set<Integer> normalizePositiveIds(Set<Integer> raw) {
        if (raw == null || raw.isEmpty()) {
            return Set.of();
        }
        Set<Integer> out = new LinkedHashSet<>();
        for (Integer id : raw) {
            if (id != null && id > 0) {
                out.add(id);
            }
        }
        return Collections.unmodifiableSet(out);
    }
}
