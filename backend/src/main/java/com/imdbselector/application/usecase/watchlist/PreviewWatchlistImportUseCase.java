package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.application.port.out.CsvWatchlistParserPort;
import com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvParseResult;
import com.imdbselector.application.port.out.MediaItemRepository;
import com.imdbselector.application.port.out.ReviewRepository;
import com.imdbselector.application.port.out.UserRepository;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution;
import com.imdbselector.application.usecase.catalog.CatalogMediaResolution.LocalMatchPreview;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService;
import com.imdbselector.application.usecase.catalog.PersonalActivityImportService.PersonalDataSummary;
import com.imdbselector.application.usecase.catalog.WatchlistImportReport.SkippedImportItem;
import com.imdbselector.domain.exception.ResourceNotFoundException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.valueobject.UserId;

import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

public final class PreviewWatchlistImportUseCase {
    private final UserRepository userRepository;
    private final MediaItemRepository mediaItemRepository;
    private final ReviewRepository reviewRepository;
    private final CsvWatchlistParserPort csvParser;
    private final Clock clock;

    public PreviewWatchlistImportUseCase(
            UserRepository userRepository,
            MediaItemRepository mediaItemRepository,
            ReviewRepository reviewRepository,
            CsvWatchlistParserPort csvParser,
            Clock clock
    ) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.mediaItemRepository = Objects.requireNonNull(mediaItemRepository);
        this.reviewRepository = reviewRepository;
        this.csvParser = Objects.requireNonNull(csvParser);
        this.clock = Objects.requireNonNull(clock);
    }

    public WatchlistImportPreview execute(
            UserId actorId,
            InputStream csvStream,
            boolean applyPersonalData,
            boolean overwriteConflicts
    ) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + actorId.value()));

        CsvParseResult csvResult = csvParser.parseEntries(csvStream);
        LocalMatchPreview localMatches = CatalogMediaResolution.countLocalMatches(mediaItemRepository, csvResult);
        boolean hasPersonal = PersonalActivityImportService.hasPersonalData(csvResult.validEntries());
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        PersonalDataSummary summary = PersonalActivityImportService.preview(
                actor,
                reviewRepository,
                csvResult.validEntries(),
                localMatches.matchedByEntry(),
                applyPersonalData,
                overwriteConflicts,
                false,
                today
        );

        List<SkippedImportItem> skipped = csvResult.skippedEntries().stream()
                .map(CatalogMediaResolution::mapSkipped)
                .toList();

        int totalRows = csvResult.validEntries().size() + csvResult.skippedEntries().size();
        return new WatchlistImportPreview(
                totalRows,
                localMatches.matchedInCatalog(),
                localMatches.needsExternalLookup(),
                hasPersonal,
                summary.seenAdded(),
                summary.ratingsAdded(),
                summary.ratingsUpdated(),
                summary.reviewsAdded(),
                skipped,
                csvResult.suggestedWatchlistName()
        );
    }
}
