package com.imdbselector.application.usecase.catalog;

import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.SkipReason;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.SkippedCsvEntry;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaCatalogLookupPort.LookupOutcome;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport.SkippedImportItem;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.ImdbId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class CatalogMediaResolution {
    public static final int DEFAULT_EXTERNAL_LOOKUP_CAP = 50;

    private CatalogMediaResolution() {
    }

    public record ResolutionResult(List<MediaItem> resolvedItems, WatchlistImportReport report) {
    }

    public static ResolutionResult resolveEntries(
            MediaItemRepository mediaItemRepository,
            MediaCatalogLookupPort catalogLookup,
            CsvParseResult csvResult,
            int lookupCap
    ) {
        Objects.requireNonNull(mediaItemRepository, "mediaItemRepository must not be null");
        Objects.requireNonNull(csvResult, "csvResult must not be null");

        List<SkippedImportItem> skipped = new ArrayList<>();
        for (SkippedCsvEntry entry : csvResult.skippedEntries()) {
            WatchlistImportReport.SkipReason reason = entry.reason() == SkipReason.INVALID_IMDB_ID
                    ? WatchlistImportReport.SkipReason.INVALID_IMDB_ID
                    : WatchlistImportReport.SkipReason.UNSUPPORTED_MEDIA_TYPE;
            skipped.add(new SkippedImportItem(entry.imdbId(), entry.title(), entry.rawType(), reason));
        }

        List<CsvWatchlistEntry> validEntries = csvResult.validEntries();
        if (validEntries.isEmpty()) {
            return new ResolutionResult(List.of(), new WatchlistImportReport(0, 0, List.copyOf(skipped)));
        }

        List<ImdbId> imdbIds = validEntries.stream()
                .map(CsvWatchlistEntry::imdbId)
                .distinct()
                .toList();

        Map<ImdbId, MediaItem> existingByImdbId = new LinkedHashMap<>();
        for (MediaItem existing : mediaItemRepository.findByImdbIds(imdbIds)) {
            if (existing.imdbId() != null) {
                existingByImdbId.putIfAbsent(existing.imdbId(), existing);
            }
        }

        Map<ImdbId, MediaItem> newlyCatalogedByImdbId = new LinkedHashMap<>();
        Map<ImdbId, WatchlistImportReport.SkipReason> failedLookups = new LinkedHashMap<>();
        List<MediaItem> newlyCataloged = new ArrayList<>();
        List<MediaItem> resolved = new ArrayList<>();
        int linkedCount = 0;
        int externalLookupsAttempted = 0;

        for (CsvWatchlistEntry entry : validEntries) {
            ImdbId imdbId = entry.imdbId();
            if (existingByImdbId.containsKey(imdbId)) {
                resolved.add(existingByImdbId.get(imdbId));
                linkedCount++;
                continue;
            }
            if (newlyCatalogedByImdbId.containsKey(imdbId)) {
                resolved.add(newlyCatalogedByImdbId.get(imdbId));
                continue;
            }
            if (failedLookups.containsKey(imdbId)) {
                continue;
            }
            if (catalogLookup == null) {
                failedLookups.put(imdbId, WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE);
                skipped.add(new SkippedImportItem(
                        imdbId.value(),
                        safeTitle(entry.title()),
                        entry.mediaType().label(),
                        WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE
                ));
                continue;
            }
            if (externalLookupsAttempted >= lookupCap) {
                failedLookups.put(imdbId, WatchlistImportReport.SkipReason.LOOKUP_CAP_REACHED);
                skipped.add(new SkippedImportItem(
                        imdbId.value(),
                        safeTitle(entry.title()),
                        entry.mediaType().label(),
                        WatchlistImportReport.SkipReason.LOOKUP_CAP_REACHED
                ));
                continue;
            }

            externalLookupsAttempted++;
            LookupOutcome outcome = catalogLookup.lookupByImdbId(imdbId, entry.mediaType());
            switch (outcome) {
                case LookupOutcome.Found found -> {
                    MediaItem item = found.item();
                    newlyCatalogedByImdbId.put(imdbId, item);
                    newlyCataloged.add(item);
                    resolved.add(item);
                }
                case LookupOutcome.UnsupportedMediaType unsupported -> {
                    failedLookups.put(imdbId, WatchlistImportReport.SkipReason.UNSUPPORTED_MEDIA_TYPE);
                    skipped.add(new SkippedImportItem(
                            imdbId.value(),
                            safeTitle(entry.title()),
                            unsupported.rawType(),
                            WatchlistImportReport.SkipReason.UNSUPPORTED_MEDIA_TYPE
                    ));
                }
                case LookupOutcome.NotFound ignored -> {
                    failedLookups.put(imdbId, WatchlistImportReport.SkipReason.NOT_FOUND);
                    skipped.add(new SkippedImportItem(
                            imdbId.value(),
                            safeTitle(entry.title()),
                            entry.mediaType().label(),
                            WatchlistImportReport.SkipReason.NOT_FOUND
                    ));
                }
                case LookupOutcome.RateLimited ignored -> {
                    failedLookups.put(imdbId, WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE);
                    skipped.add(new SkippedImportItem(
                            imdbId.value(),
                            safeTitle(entry.title()),
                            entry.mediaType().label(),
                            WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE
                    ));
                }
                case LookupOutcome.Unavailable ignored -> {
                    failedLookups.put(imdbId, WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE);
                    skipped.add(new SkippedImportItem(
                            imdbId.value(),
                            safeTitle(entry.title()),
                            entry.mediaType().label(),
                            WatchlistImportReport.SkipReason.PROVIDER_UNAVAILABLE
                    ));
                }
            }
        }

        if (!newlyCataloged.isEmpty()) {
            mediaItemRepository.insertMissing(newlyCataloged);
        }
        WatchlistImportReport report = new WatchlistImportReport(
                linkedCount,
                newlyCataloged.size(),
                List.copyOf(skipped)
        );
        return new ResolutionResult(resolved, report);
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

    private static String safeTitle(String title) {
        return title == null ? "" : title;
    }
}
