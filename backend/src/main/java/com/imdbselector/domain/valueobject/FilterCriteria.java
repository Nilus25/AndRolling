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
        Set<UserSubscription> subscriptions,
        Set<String> includeLists,
        Set<String> excludeLists
) {
    public static final int MAX_LIST_FILTERS = 10;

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
            Set<UserSubscription> subscriptions
    ) {
        this(
                minRating, maxRating, minYear, maxYear, minRuntime, maxRuntime, minVotes, maxVotes,
                genres, mediaTypes, keywords, excludeSeen, startedOnly, query, quickSearch, compiledQuery,
                originCountries, certifications, originalLanguages, minSeasons, maxSeasons, seriesStatuses,
                excludeSequels, onlyOnMySubscriptions, watchRegion, subscriptions, Set.of(), Set.of()
        );
    }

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
        subscriptions = subscriptions == null || subscriptions.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(subscriptions));
        includeLists = normalizeTrimmedSet(includeLists);
        excludeLists = normalizeTrimmedSet(excludeLists);
        if (includeLists.size() > MAX_LIST_FILTERS) {
            throw new IllegalArgumentException("includeLists exceeds maximum of " + MAX_LIST_FILTERS);
        }
        if (excludeLists.size() > MAX_LIST_FILTERS) {
            throw new IllegalArgumentException("excludeLists exceeds maximum of " + MAX_LIST_FILTERS);
        }
    }

    public static Builder builder() {
        return new Builder();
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
                subscriptions,
                includeLists,
                excludeLists
        );
    }

    public static FilterCriteria unfiltered() {
        return builder().build();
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

    public static final class Builder {
        private Rating minRating;
        private Rating maxRating;
        private ReleaseYear minYear;
        private ReleaseYear maxYear;
        private Integer minRuntime;
        private Integer maxRuntime;
        private Integer minVotes;
        private Integer maxVotes;
        private Set<Genre> genres = Set.of();
        private Set<MediaType> mediaTypes = Set.of();
        private List<String> keywords = List.of();
        private boolean excludeSeen;
        private boolean startedOnly;
        private String query;
        private String quickSearch;
        private QueryExpression compiledQuery;
        private Set<String> originCountries = Set.of();
        private Set<String> certifications = Set.of();
        private Set<String> originalLanguages = Set.of();
        private Integer minSeasons;
        private Integer maxSeasons;
        private Set<String> seriesStatuses = Set.of();
        private boolean excludeSequels;
        private boolean onlyOnMySubscriptions;
        private RegionCode watchRegion;
        private Set<UserSubscription> subscriptions = Set.of();
        private Set<String> includeLists = Set.of();
        private Set<String> excludeLists = Set.of();

        private Builder() {
        }

        public Builder minRating(Rating minRating) { this.minRating = minRating; return this; }
        public Builder maxRating(Rating maxRating) { this.maxRating = maxRating; return this; }
        public Builder minYear(ReleaseYear minYear) { this.minYear = minYear; return this; }
        public Builder maxYear(ReleaseYear maxYear) { this.maxYear = maxYear; return this; }
        public Builder minRuntime(Integer minRuntime) { this.minRuntime = minRuntime; return this; }
        public Builder maxRuntime(Integer maxRuntime) { this.maxRuntime = maxRuntime; return this; }
        public Builder minVotes(Integer minVotes) { this.minVotes = minVotes; return this; }
        public Builder maxVotes(Integer maxVotes) { this.maxVotes = maxVotes; return this; }
        public Builder genres(Set<Genre> genres) { this.genres = genres; return this; }
        public Builder mediaTypes(Set<MediaType> mediaTypes) { this.mediaTypes = mediaTypes; return this; }
        public Builder keywords(List<String> keywords) { this.keywords = keywords; return this; }
        public Builder excludeSeen(boolean excludeSeen) { this.excludeSeen = excludeSeen; return this; }
        public Builder startedOnly(boolean startedOnly) { this.startedOnly = startedOnly; return this; }
        public Builder query(String query) { this.query = query; return this; }
        public Builder quickSearch(String quickSearch) { this.quickSearch = quickSearch; return this; }
        public Builder compiledQuery(QueryExpression compiledQuery) { this.compiledQuery = compiledQuery; return this; }
        public Builder originCountries(Set<String> originCountries) { this.originCountries = originCountries; return this; }
        public Builder certifications(Set<String> certifications) { this.certifications = certifications; return this; }
        public Builder originalLanguages(Set<String> originalLanguages) { this.originalLanguages = originalLanguages; return this; }
        public Builder minSeasons(Integer minSeasons) { this.minSeasons = minSeasons; return this; }
        public Builder maxSeasons(Integer maxSeasons) { this.maxSeasons = maxSeasons; return this; }
        public Builder seriesStatuses(Set<String> seriesStatuses) { this.seriesStatuses = seriesStatuses; return this; }
        public Builder excludeSequels(boolean excludeSequels) { this.excludeSequels = excludeSequels; return this; }
        public Builder onlyOnMySubscriptions(boolean onlyOnMySubscriptions) { this.onlyOnMySubscriptions = onlyOnMySubscriptions; return this; }
        public Builder watchRegion(RegionCode watchRegion) { this.watchRegion = watchRegion; return this; }
        public Builder subscriptions(Set<UserSubscription> subscriptions) { this.subscriptions = subscriptions; return this; }
        public Builder includeLists(Set<String> includeLists) { this.includeLists = includeLists; return this; }
        public Builder excludeLists(Set<String> excludeLists) { this.excludeLists = excludeLists; return this; }

        public FilterCriteria build() {
            return new FilterCriteria(
                    minRating, maxRating, minYear, maxYear, minRuntime, maxRuntime, minVotes, maxVotes,
                    genres, mediaTypes, keywords, excludeSeen, startedOnly, query, quickSearch, compiledQuery,
                    originCountries, certifications, originalLanguages, minSeasons, maxSeasons, seriesStatuses,
                    excludeSequels, onlyOnMySubscriptions, watchRegion, subscriptions, includeLists, excludeLists
            );
        }
    }
}
