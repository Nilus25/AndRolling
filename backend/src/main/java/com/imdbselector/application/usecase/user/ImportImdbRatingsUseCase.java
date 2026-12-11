package com.imdbselector.application.usecase.user;

import com.imdbselector.application.port.out.CatalogEnrichmentRepositoryPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaCatalogLookupPort;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.TransactionPort;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.LocalMatchPreview;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.ResolutionResult;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService.PersonalDataSummary;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport.SkippedImportItem;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

public final class ImportImdbRatingsUseCase {
    private final UserRepository userRepository;
    private final MediaItemRepository mediaItemRepository;
    private final ReviewRepository reviewRepository;
    private final CsvWatchlistParserPort csvParser;
    private final MediaCatalogLookupPort catalogLookup;
    private final CatalogEnrichmentRepositoryPort enrichmentRepository;
    private final TransactionPort transactionPort;
    private final Clock clock;

    public ImportImdbRatingsUseCase(
            UserRepository userRepository,
            MediaItemRepository mediaItemRepository,
            ReviewRepository reviewRepository,
            CsvWatchlistParserPort csvParser,
            MediaCatalogLookupPort catalogLookup,
            CatalogEnrichmentRepositoryPort enrichmentRepository,
            TransactionPort transactionPort,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.reviewRepository = Objects.requireNonNull(reviewRepository);
        this.csvParser = Objects.requireNonNull(csvParser);
        this.catalogLookup = catalogLookup;
        this.enrichmentRepository = enrichmentRepository;
        this.transactionPort = Objects.requireNonNull(transactionPort);
        this.clock = Objects.requireNonNull(clock);
    }

    public ImdbRatingsImportReport preview(UserId actorId, InputStream csvStream, boolean overwriteConflicts) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));

        CsvParseResult csvResult = csvParser.parseEntries(csvStream);
        LocalMatchPreview localMatches = CatalogMediaResolution.countLocalMatches(mediaItemRepository, csvResult);
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        PersonalDataSummary summary = PersonalActivityImportService.preview(
                actor,
                reviewRepository,
                csvResult.validEntries(),
                localMatches.matchedByEntry(),
                true,
                overwriteConflicts,
                true,
                today
        );

        List<SkippedImportItem> skipped = csvResult.skippedEntries().stream()
                .map(CatalogMediaResolution::mapSkipped)
                .toList();

        int totalRows = csvResult.validEntries().size() + csvResult.skippedEntries().size();
        return new ImdbRatingsImportReport(
                true,
                overwriteConflicts,
                totalRows,
                localMatches.matchedInCatalog(),
                0,
                localMatches.needsExternalLookup(),
                summary.seenAdded(),
                summary.ratingsAdded(),
                summary.ratingsUpdated(),
                summary.reviewsAdded(),
                summary.reviewsSkippedAsDuplicate(),
                skipped
        );
    }

    public ImdbRatingsImportReport execute(UserId actorId, InputStream csvStream, boolean overwriteConflicts) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        CsvParseResult csvResult = csvParser.parseEntries(csvStream);
        userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
        ResolutionResult resolution = CatalogMediaResolution.resolveEntries(
                mediaItemRepository,
                catalogLookup,
                enrichmentRepository,
                csvResult,
                CatalogMediaResolution.DEFAULT_EXTERNAL_LOOKUP_CAP
        );

        return transactionPort.inTransaction(() -> {
            userRepository.findById(actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));
            Instant now = clock.instant();
            LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

            PersonalDataSummary summary = PersonalActivityImportService.apply(
                    userRepository,
                    reviewRepository,
                    actorId,
                    csvResult.validEntries(),
                    resolution.resolvedByEntry(),
                    true,
                    overwriteConflicts,
                    true,
                    now,
                    today
            );

            int totalRows = csvResult.validEntries().size() + csvResult.skippedEntries().size();
            return new ImdbRatingsImportReport(
                    false,
                    overwriteConflicts,
                    totalRows,
                    resolution.report().linkedCount(),
                    resolution.report().newlyCatalogedCount(),
                    0,
                    summary.seenAdded(),
                    summary.ratingsAdded(),
                    summary.ratingsUpdated(),
                    summary.reviewsAdded(),
                    summary.reviewsSkippedAsDuplicate(),
                    resolution.report().skippedItems()
            );
        });
    }
}
