package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.SkipReason;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.SkippedCsvEntry;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.TmdbSearchHit;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport.SkippedImportItem;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.TitleRef;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class CatalogMediaResolution {
    public static final int DEFAULT_EXTERNAL_LOOKUP_CAP = 50;

    private CatalogMediaResolution() {
    }

    public record ResolutionResult(List<MediaItem> resolvedItems, WatchlistImportReport report) {
    }

    public record LocalMatchPreview(
            List<MediaItem> matchedItems,
            Map<CsvWatchlistEntry, MediaItem> matchedByEntry,
            int matchedInCatalog,
            int needsExternalLookup
    ) {
    }

    public record TmdbKey(long tmdbId, MediaType mediaType) {
    }

    public record TitleRefResolutionResult(
            Map<String, MediaItem> resolvedByKey,
            List<TitleRef> unresolvedTitles
    ) {
    }

    public static String keyFor(TitleRef ref) {
        if (ref == null) {
            return "";
        }
        return keyFor(ref.imdbId(), ref.tmdbId(), ref.mediaType());
    }

    public static String keyFor(ImdbId imdbId, Long tmdbId, MediaType mediaType) {
        if (imdbId != null) {
            return "imdb:" + imdbId.value();
        }
        if (tmdbId != null) {
            return "tmdb:" + tmdbId + ":" + (mediaType == null ? "*" : mediaType.name());
        }
        return "";
    }

    public static String entryKey(CsvWatchlistEntry entry) {
        if (entry == null) {
            return "";
        }
        String idKey = keyFor(entry.imdbId(), entry.tmdbId(), entry.mediaType());
        if (!idKey.isEmpty()) {
            return idKey;
        }
        String normalizedTitle = normalizeTitleForMatch(entry.title());
        return "title:" + normalizedTitle + ":" + (entry.releaseYear() == null ? "" : entry.releaseYear())
                + ":" + (entry.mediaType() == null ? "" : entry.mediaType().name());
    }

    public static LocalMatchPreview countLocalMatches(
            MediaItemRepository mediaItemRepository,
            CsvParseResult csvResult
    ) {
        Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        Objects.requireNonNull(csvResult, "csvResult must not be null");
        List<CsvWatchlistEntry> validEntries = csvResult.validEntries();
        if (validEntries.isEmpty()) {
            return new LocalMatchPreview(List.of(), Map.of(), 0, 0);
        }

        List<TitleRef> refs = validEntries.stream()
                .map(entry -> new TitleRef(entry.imdbId(), entry.tmdbId(), entry.mediaType(), entry.title(), entry.releaseYear()))
                .toList();
        CatalogBatchLookup cache = loadLocalMatches(mediaItemRepository, refs);

        List<MediaItem> matchedItems = new ArrayList<>();
        Map<CsvWatchlistEntry, MediaItem> matchedByEntry = new LinkedHashMap<>();
        int matchedCount = 0;
        int needsLookupCount = 0;
        Set<String> seenMissingKeys = new LinkedHashSet<>();

        for (CsvWatchlistEntry entry : validEntries) {
            MediaItem local = findLocalMatch(cache, entry.imdbId(), entry.tmdbId(), entry.mediaType(), entry.title(), entry.releaseYear());
            if (local != null) {
                matchedItems.add(local);
                matchedByEntry.put(entry, local);
                matchedCount++;
            } else {
                String key = entryKey(entry);
                if (seenMissingKeys.add(key)) {
                    needsLookupCount++;
                }
            }
        }
        return new LocalMatchPreview(List.copyOf(matchedItems), Map.copyOf(matchedByEntry), matchedCount, needsLookupCount);
    }

    public static ResolutionResult resolveEntries(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CsvParseResult csvResult,
            int lookupCap
    ) {
        return resolveEntries(mediaItemRepository, catalogLookup, null, csvResult, lookupCap);
    }

    public static ResolutionResult resolveEntries(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            CsvParseResult csvResult,
            int lookupCap
    ) {
        Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        Objects.requireNonNull(csvResult, "csvResult must not be null");

        List<SkippedImportItem> skipped = new ArrayList<>();
        for (SkippedCsvEntry entry : csvResult.skippedEntries()) {
            skipped.add(mapSkipped(entry));
        }

        List<CsvWatchlistEntry> validEntries = csvResult.validEntries();
        if (validEntries.isEmpty()) {
            return new ResolutionResult(List.of(), new WatchlistImportReport(0, 0, List.copyOf(skipped)));
        }

        List<TitleRef> refs = validEntries.stream()
                .map(entry -> new TitleRef(entry.imdbId(), entry.tmdbId(), entry.mediaType(), entry.title(), entry.releaseYear()))
                .toList();

        CatalogBatchLookup cache = loadLocalMatches(mediaItemRepository, refs);

        Map<String, MediaItem> newlyCatalogedByKey = new LinkedHashMap<>();
        Map<String, WatchlistImportReport.SkipReason> failedLookups = new LinkedHashMap<>();
        List<MediaItem> newlyCataloged = new ArrayList<>();
        Map<MediaId, CatalogEnrichment> pendingEnrichments = new LinkedHashMap<>();
        List<MediaItem> resolved = new ArrayList<>();
        int linkedCount = 0;
        int externalLookupsAttempted = 0;

        for (CsvWatchlistEntry entry : validEntries) {
            String key = entryKey(entry);
            String identifierLabel = entry.imdbId() != null
                    ? entry.imdbId().value()
                    : (entry.tmdbId() != null ? "tmdb:" + entry.tmdbId() : "");
            String typeLabel = entry.mediaType() == null ? "" : entry.mediaType().label();

            MediaItem localMatch = findLocalMatch(
                    cache, entry.imdbId(), entry.tmdbId(), entry.mediaType(), entry.title(), entry.releaseYear());
            if (localMatch != null) {
                resolved.add(localMatch);
                linkedCount++;
                continue;
            }
            if (!key.isEmpty() && newlyCatalogedByKey.containsKey(key)) {
                resolved.add(newlyCatalogedByKey.get(key));
                continue;
            }
            if (!key.isEmpty() && failedLookups.containsKey(key)) {
                continue;
            }
            if (catalogLookup == null) {
                failedLookups.put(key, WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE);
                skipped.add(new SkippedImportItem(
                        identifierLabel,
                        safeTitle(entry.title()),
                        typeLabel,
                        WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE
                ));
                continue;
            }
            if (externalLookupsAttempted >= lookupCap) {
                failedLookups.put(key, WatchlistImportReport.SkipReason.LOOKUP_CAP_REACHED);
                skipped.add(new SkippedImportItem(
                        identifierLabel,
                        safeTitle(entry.title()),
                        typeLabel,
                        WatchlistImportReport.SkipReason.LOOKUP_CAP_REACHED
                ));
                continue;
            }

            LookupOutcome outcome;
            if (entry.imdbId() != null || entry.tmdbId() != null) {
                externalLookupsAttempted++;
                outcome = performLookup(catalogLookup, entry.imdbId(), entry.tmdbId(), entry.mediaType());
                if (outcome instanceof LookupOutcome.NotFound
                        && entry.title() != null
                        && !entry.title().isBlank()
                        && externalLookupsAttempted < lookupCap) {
                    LookupOutcome fallbackOutcome = tryTitleYearFallback(
                            catalogLookup, entry.title(), entry.releaseYear(), entry.mediaType());
                    if (fallbackOutcome != null) {
                        externalLookupsAttempted++;
                        outcome = fallbackOutcome;
                    }
                }
            } else if (entry.title() != null && !entry.title().isBlank()) {
                externalLookupsAttempted++;
                LookupOutcome fallbackOutcome = tryTitleYearFallback(
                        catalogLookup, entry.title(), entry.releaseYear(), entry.mediaType());
                outcome = fallbackOutcome == null ? new LookupOutcome.NotFound() : fallbackOutcome;
            } else {
                outcome = new LookupOutcome.NotFound();
            }

            switch (outcome) {
                case LookupOutcome.Found found -> {
                    MediaItem item = found.item();
                    if (!key.isEmpty()) {
                        newlyCatalogedByKey.put(key, item);
                    }
                    cache.register(item);
                    newlyCataloged.add(item);
                    if (found.enrichment() != null) {
                        pendingEnrichments.putIfAbsent(item.id(), found.enrichment());
                    }
                    resolved.add(item);
                }
                case LookupOutcome.UnsupportedMediaType unsupported -> {
                    failedLookups.put(key, WatchlistImportReport.SkipReason.UNSUPPORTED_MEDIA_TYPE);
                    skipped.add(new SkippedImportItem(
                            identifierLabel,
                            safeTitle(entry.title()),
                            unsupported.rawType(),
                            WatchlistImportReport.SkipReason.UNSUPPORTED_MEDIA_TYPE
                    ));
                }
                case LookupOutcome.NotFound ignored -> {
                    failedLookups.put(key, WatchlistImportReport.SkipReason.NOT_FOUND);
                    skipped.add(new SkippedImportItem(
                            identifierLabel,
                            safeTitle(entry.title()),
                            typeLabel,
                            WatchlistImportReport.SkipReason.NOT_FOUND
                    ));
                }
                case LookupOutcome.RateLimited ignored -> {
                    failedLookups.put(key, WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE);
                    skipped.add(new SkippedImportItem(
                            identifierLabel,
                            safeTitle(entry.title()),
                            typeLabel,
                            WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE
                    ));
                }
                case LookupOutcome.Unavailable ignored -> {
                    failedLookups.put(key, WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE);
                    skipped.add(new SkippedImportItem(
                            identifierLabel,
                            safeTitle(entry.title()),
                            typeLabel,
                            WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE
                    ));
                }
            }
        }

        if (!newlyCataloged.isEmpty()) {
            Map<MediaId, MediaItem> canonicalByRequestedId = persistMissingAndResolveCanonical(
                    mediaItemRepository,
                    enrichmentRepository,
                    newlyCataloged,
                    pendingEnrichments
            );
            for (int i = 0; i < resolved.size(); i++) {
                MediaItem item = resolved.get(i);
                MediaItem canonical = canonicalByRequestedId.get(item.id());
                if (canonical != null && !canonical.id().equals(item.id())) {
                    resolved.set(i, canonical);
                }
            }
        }
        WatchlistImportReport report = new WatchlistImportReport(
                linkedCount,
                newlyCataloged.size(),
                List.copyOf(skipped)
        );
        return new ResolutionResult(resolved, report);
    }

    public static Map<MediaId, MediaItem> persistMissingAndResolveCanonical(
            MediaItemRepository mediaItemRepository,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            List<MediaItem> candidateItems,
            Map<MediaId, CatalogEnrichment> pendingEnrichments
    ) {
        if (candidateItems == null || candidateItems.isEmpty()) {
            return Map.of();
        }
        mediaItemRepository.insertMissing(candidateItems);

        Set<ImdbId> imdbIds = new LinkedHashSet<>();
        Set<Long> tmdbIds = new LinkedHashSet<>();
        for (MediaItem candidate : candidateItems) {
            if (candidate.imdbId() != null) {
                imdbIds.add(candidate.imdbId());
            }
            if (candidate.tmdbId() != null) {
                tmdbIds.add(candidate.tmdbId());
            }
        }

        CatalogBatchLookup persistedLookup = new CatalogBatchLookup();
        Map<MediaId, MediaItem> persistedById = new LinkedHashMap<>();
        if (!imdbIds.isEmpty()) {
            for (MediaItem row : mediaItemRepository.findByImdbIds(imdbIds)) {
                persistedLookup.register(row);
                persistedById.putIfAbsent(row.id(), row);
            }
        }
        if (!tmdbIds.isEmpty()) {
            for (MediaItem row : mediaItemRepository.findByTmdbIds(tmdbIds)) {
                persistedLookup.register(row);
                persistedById.putIfAbsent(row.id(), row);
            }
        }

        Map<MediaId, MediaItem> canonicalByRequestedId = new LinkedHashMap<>();
        Set<MediaId> enrichedThisBatch = new LinkedHashSet<>();
        for (MediaItem candidate : candidateItems) {
            MediaItem persisted = persistedById.get(candidate.id());
            if (persisted == null) {
                persisted = findLocalMatch(
                        persistedLookup,
                        candidate.imdbId(),
                        candidate.tmdbId(),
                        candidate.mediaType(),
                        candidate.title(),
                        candidate.releaseYear() == null ? null : candidate.releaseYear().value()
                );
            }
            if (persisted != null) {
                canonicalByRequestedId.put(candidate.id(), persisted);
                if (enrichmentRepository != null && pendingEnrichments != null) {
                    CatalogEnrichment enrichment = pendingEnrichments.get(candidate.id());
                    if (enrichment != null && enrichedThisBatch.add(persisted.id())) {
                        enrichmentRepository.saveEnrichment(persisted.id(), enrichment);
                    }
                }
            }
        }
        return Map.copyOf(canonicalByRequestedId);
    }

    public static TitleRefResolutionResult resolveByTitleRefsReadOnly(
            MediaItemRepository mediaItemRepository,
            Collection<TitleRef> refs
    ) {
        return resolveByTitleRefs(mediaItemRepository, null, refs, 0);
    }

    public static TitleRefResolutionResult resolveByTitleRefs(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            Collection<TitleRef> refs,
            int lookupCap
    ) {
        Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        if (refs == null || refs.isEmpty()) {
            return new TitleRefResolutionResult(Map.of(), List.of());
        }

        CatalogBatchLookup cache = loadLocalMatches(mediaItemRepository, refs);
        Map<String, MediaItem> resolvedByKey = new LinkedHashMap<>();
        Map<String, TitleRef> unresolvedByKey = new LinkedHashMap<>();
        List<MediaItem> newlyCataloged = new ArrayList<>();
        int externalLookupsAttempted = 0;

        for (TitleRef ref : refs) {
            if (ref == null || !ref.hasIdentifier()) {
                if (ref != null) {
                    unresolvedByKey.putIfAbsent("missing:" + safeTitle(ref.title()) + ":" + ref.year(), ref);
                }
                continue;
            }
            String key = keyFor(ref);
            if (resolvedByKey.containsKey(key) || unresolvedByKey.containsKey(key)) {
                continue;
            }
            MediaItem local = findLocalMatch(cache, ref.imdbId(), ref.tmdbId(), ref.mediaType());
            if (local != null) {
                resolvedByKey.put(key, local);
                continue;
            }
            if (catalogLookup != null && externalLookupsAttempted < lookupCap) {
                externalLookupsAttempted++;
                LookupOutcome outcome = performLookup(catalogLookup, ref.imdbId(), ref.tmdbId(), ref.mediaType());
                if (outcome instanceof LookupOutcome.Found found) {
                    MediaItem item = found.item();
                    cache.register(item);
                    newlyCataloged.add(item);
                    resolvedByKey.put(key, item);
                    continue;
                }
            }
            unresolvedByKey.put(key, ref);
        }

        if (!newlyCataloged.isEmpty()) {
            mediaItemRepository.insertMissing(newlyCataloged);
        }
        return new TitleRefResolutionResult(Map.copyOf(resolvedByKey), List.copyOf(unresolvedByKey.values()));
    }

    public static List<MediaItem> resolveAndInsertMissing(
            MediaItemRepository mediaItemRepository,
            List<MediaItem> parsedItems
    ) {
        if (parsedItems == null || parsedItems.isEmpty()) {
            return List.of();
        }
        List<ImdbId> imdbIds = parsedItems.stream()
                .map(MediaItem::imdbId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<ImdbId, MediaItem> existingByImdbId = new LinkedHashMap<>();
        if (!imdbIds.isEmpty()) {
            for (MediaItem existing : mediaItemRepository.findByImdbIds(imdbIds)) {
                if (existing.imdbId() != null) {
                    existingByImdbId.putIfAbsent(existing.imdbId(), existing);
                }
            }
        }

        Map<ImdbId, MediaItem> newlyResolvedByImdbId = new LinkedHashMap<>();
        List<MediaItem> missing = new ArrayList<>();
        List<MediaItem> resolved = new ArrayList<>(parsedItems.size());

        for (MediaItem candidate : parsedItems) {
            ImdbId imdbId = candidate.imdbId();
            if (imdbId != null && existingByImdbId.containsKey(imdbId)) {
                resolved.add(existingByImdbId.get(imdbId));
            } else if (imdbId != null && newlyResolvedByImdbId.containsKey(imdbId)) {
                resolved.add(newlyResolvedByImdbId.get(imdbId));
            } else {
                if (imdbId != null) {
                    newlyResolvedByImdbId.put(imdbId, candidate);
                }
                missing.add(candidate);
                resolved.add(candidate);
            }
        }

        if (!missing.isEmpty()) {
            mediaItemRepository.insertMissing(missing);
        }
        return resolved;
    }

    private static LookupOutcome tryTitleYearFallback(
            MediaCatalogLookupPort catalogLookup,
            String rawTitle,
            Integer releaseYear,
            MediaType expectedType
    ) {
        boolean includeMovies = expectedType == null || !expectedType.isEpisodic();
        boolean includeTv = expectedType == null || expectedType.isEpisodic();
        List<TmdbSearchHit> hits = catalogLookup.searchByText(rawTitle.trim(), includeMovies, includeTv, 8);
        if (hits == null || hits.isEmpty()) {
            return null;
        }
        String normalizedTarget = normalizeTitleForMatch(rawTitle);
        for (TmdbSearchHit hit : hits) {
            if (hit == null || hit.tmdbId() <= 0 || hit.mediaType() == null) {
                continue;
            }
            if (expectedType != null && hit.mediaType().isEpisodic() != expectedType.isEpisodic()) {
                continue;
            }
            boolean titleMatches = normalizedTarget.equals(normalizeTitleForMatch(hit.title()))
                    || normalizedTarget.equals(normalizeTitleForMatch(hit.originalTitle()));
            if (!titleMatches) {
                continue;
            }
            if (releaseYear != null && hit.releaseYear() != null && Math.abs(hit.releaseYear() - releaseYear) > 1) {
                continue;
            }
            MediaType resolveType = expectedType != null && !expectedType.isEpisodic() && !hit.mediaType().isEpisodic()
                    ? hit.mediaType()
                    : hit.mediaType();
            return catalogLookup.lookupByTmdbId(hit.tmdbId(), resolveType);
        }
        return null;
    }

    public static String normalizeTitleForMatch(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String sanitized = raw.trim().replace('\u00A0', ' ');
        String decomposed = Normalizer.normalize(sanitized, Normalizer.Form.NFKD);
        return decomposed
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "");
    }

    private static CatalogBatchLookup loadLocalMatches(
            MediaItemRepository mediaItemRepository,
            Collection<TitleRef> refs
    ) {
        Set<ImdbId> imdbIds = new LinkedHashSet<>();
        Set<Long> tmdbIds = new LinkedHashSet<>();
        Set<String> lowerTitles = new LinkedHashSet<>();
        for (TitleRef ref : refs) {
            if (ref == null) {
                continue;
            }
            if (ref.imdbId() != null) {
                imdbIds.add(ref.imdbId());
            }
            if (ref.tmdbId() != null) {
                tmdbIds.add(ref.tmdbId());
            }
            if (ref.imdbId() == null && ref.tmdbId() == null && ref.title() != null && !ref.title().isBlank()) {
                lowerTitles.add(ref.title().trim().toLowerCase(Locale.ROOT));
            }
        }
        CatalogBatchLookup cache = new CatalogBatchLookup();
        if (!imdbIds.isEmpty()) {
            for (MediaItem item : mediaItemRepository.findByImdbIds(imdbIds)) {
                cache.register(item);
            }
        }
        if (!tmdbIds.isEmpty()) {
            for (MediaItem item : mediaItemRepository.findByTmdbIds(tmdbIds)) {
                cache.register(item);
            }
        }
        if (!lowerTitles.isEmpty()) {
            for (MediaItem item : mediaItemRepository.findByLowerTitles(lowerTitles)) {
                cache.register(item);
            }
        }
        return cache;
    }

    private static MediaItem findLocalMatch(
            CatalogBatchLookup cache,
            ImdbId imdbId,
            Long tmdbId,
            MediaType mediaType
    ) {
        return findLocalMatch(cache, imdbId, tmdbId, mediaType, null, null);
    }

    private static MediaItem findLocalMatch(
            CatalogBatchLookup cache,
            ImdbId imdbId,
            Long tmdbId,
            MediaType mediaType,
            String title,
            Integer releaseYear
    ) {
        if (imdbId != null && cache.byImdbId.containsKey(imdbId)) {
            return cache.byImdbId.get(imdbId);
        }
        if (tmdbId != null) {
            if (mediaType != null) {
                MediaItem exact = cache.byTmdbKey.get(new TmdbKey(tmdbId, mediaType));
                if (exact != null) {
                    return exact;
                }
            }
            MediaItem tmdbHit = cache.byTmdbOnly.get(tmdbId);
            if (tmdbHit != null) {
                return tmdbHit;
            }
        }
        if (imdbId == null && tmdbId == null && title != null && !title.isBlank()) {
            String normalizedTitle = normalizeTitleForMatch(title);
            List<MediaItem> candidates = cache.byNormalizedTitle.get(normalizedTitle);
            if (candidates != null && !candidates.isEmpty()) {
                for (MediaItem candidate : candidates) {
                    if (mediaType != null && candidate.mediaType() != null
                            && candidate.mediaType().isEpisodic() != mediaType.isEpisodic()) {
                        continue;
                    }
                    if (releaseYear == null || candidate.releaseYear() == null
                            || Math.abs(candidate.releaseYear().value() - releaseYear) <= 1) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private static LookupOutcome performLookup(
            MediaCatalogLookupPort catalogLookup,
            ImdbId imdbId,
            Long tmdbId,
            MediaType mediaType
    ) {
        if (imdbId != null) {
            return catalogLookup.lookupByImdbId(imdbId, mediaType);
        }
        if (tmdbId != null) {
            MediaType effectiveType = mediaType == null ? MediaType.MOVIE : mediaType;
            return catalogLookup.lookupByTmdbId(tmdbId, effectiveType);
        }
        return new LookupOutcome.NotFound();
    }

    private static final class CatalogBatchLookup {
        private final Map<ImdbId, MediaItem> byImdbId = new LinkedHashMap<>();
        private final Map<TmdbKey, MediaItem> byTmdbKey = new LinkedHashMap<>();
        private final Map<Long, MediaItem> byTmdbOnly = new LinkedHashMap<>();
        private final Map<String, List<MediaItem>> byNormalizedTitle = new LinkedHashMap<>();

        private void register(MediaItem item) {
            if (item == null) {
                return;
            }
            if (item.imdbId() != null) {
                byImdbId.putIfAbsent(item.imdbId(), item);
            }
            if (item.tmdbId() != null) {
                if (item.mediaType() != null) {
                    byTmdbKey.putIfAbsent(new TmdbKey(item.tmdbId(), item.mediaType()), item);
                }
                byTmdbOnly.putIfAbsent(item.tmdbId(), item);
            }
            registerNormalizedTitle(item.title(), item);
            registerNormalizedTitle(item.originalTitle(), item);
        }

        private void registerNormalizedTitle(String rawTitle, MediaItem item) {
            String normalized = normalizeTitleForMatch(rawTitle);
            if (!normalized.isEmpty()) {
                byNormalizedTitle.computeIfAbsent(normalized, ignored -> new ArrayList<>()).add(item);
            }
        }
    }

    public static SkippedImportItem mapSkipped(SkippedCsvEntry entry) {
        WatchlistImportReport.SkipReason reason = entry.reason() == SkipReason.INVALID_IMDB_ID
                ? WatchlistImportReport.SkipReason.INVALID_IMDB_ID
                : WatchlistImportReport.SkipReason.UNSUPPORTED_MEDIA_TYPE;
        return new SkippedImportItem(entry.imdbId(), entry.title(), entry.rawType(), reason);
    }

    private static String safeTitle(String title) {
        return title == null ? "" : title;
    }
}
