package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CatalogSearchReadPort;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.query.QueryParser;
import com.imdbselector.domain.valueobject.FilterCriteria;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.TagSlug;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JooqCatalogSearchReadAdapterIntegrationTest extends PostgresTestBase {
    private static final Instant FIXED_NOW = Instant.parse("2026-12-04T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void searchLocalCatalogMatchesAndPrioritizesCollectionName() {
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, FIXED_CLOCK);
        JooqCatalogEnrichmentRepository writeRepo = new JooqCatalogEnrichmentRepository(dsl, FIXED_CLOCK);
        JooqCatalogSearchReadAdapter searchAdapter = new JooqCatalogSearchReadAdapter(dsl);

        MediaId predatorId = MediaId.random();
        MediaItem predator = new MediaItem(
                predatorId,
                new ImdbId("tt0093773"),
                106L,
                "Predator",
                "Predator",
                "John McTiernan",
                new ReleaseYear(1987),
                new Rating(new BigDecimal("7.8")),
                450_000,
                new Rating(new BigDecimal("7.5")),
                5_000,
                70,
                70,
                107,
                MediaType.MOVIE,
                "/predator.jpg",
                "en",
                "US",
                "R",
                "A team of commandos in a Central American jungle.",
                null,
                Set.of(),
                MetadataSource.TMDB,
                FIXED_NOW
        );

        MediaId preyId = MediaId.random();
        MediaItem prey = new MediaItem(
                preyId,
                new ImdbId("tt11866324"),
                766507L,
                "Prey",
                "Prey",
                "Dan Trachtenberg",
                new ReleaseYear(2022),
                new Rating(new BigDecimal("7.1")),
                230_000,
                new Rating(new BigDecimal("7.7")),
                6_000,
                90,
                71,
                100,
                MediaType.MOVIE,
                "/prey.jpg",
                "en",
                "US",
                "R",
                "Set in the Comanche Nation 300 years ago.",
                null,
                Set.of(),
                MetadataSource.TMDB,
                FIXED_NOW
        );

        MediaId tagOnlyId = MediaId.random();
        MediaItem tagOnly = new MediaItem(
                tagOnlyId,
                new ImdbId("tt0000999"),
                999999L,
                "Jungle Survival",
                "Jungle Survival",
                "Someone Else",
                new ReleaseYear(2020),
                new Rating(new BigDecimal("6.5")),
                10_000,
                new Rating(new BigDecimal("6.5")),
                1_000,
                10,
                50,
                95,
                MediaType.MOVIE,
                "/jungle.jpg",
                "en",
                "US",
                "PG-13",
                "Unrelated movie with a matching tag.",
                null,
                Set.of(),
                MetadataSource.TMDB,
                FIXED_NOW
        );

        mediaRepo.insertMissing(List.of(predator, prey, tagOnly));

        Instant expiresAt = FIXED_NOW.plus(180, ChronoUnit.DAYS);
        Franchise predatorCollection = new Franchise(
                399L,
                "Predator Collection",
                "/predator-col.jpg",
                5,
                FIXED_NOW,
                expiresAt
        );
        writeRepo.saveEnrichment(predatorId, new CatalogEnrichment(
                null, null, null, new BigDecimal("85.0"),
                new SeriesRun(null, null, null), null,
                predatorCollection, new FranchisePlacement(399L, 1),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                FIXED_NOW, expiresAt
        ));
        writeRepo.saveEnrichment(preyId, new CatalogEnrichment(
                null, null, null, new BigDecimal("95.0"),
                new SeriesRun(null, null, null), null,
                predatorCollection, new FranchisePlacement(399L, 5),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                FIXED_NOW, expiresAt
        ));
        writeRepo.saveEnrichment(tagOnlyId, new CatalogEnrichment(
                null, null, null, new BigDecimal("100.0"),
                new SeriesRun(null, null, null), null,
                null, null,
                List.of(), List.of(), List.of(), List.of(),
                List.of(Tag.systemSeed(8888L, TagSlug.of("predator"), "Predator")),
                FIXED_NOW, expiresAt
        ));

        List<CatalogSearchReadPort.LocalSearchHit> hits = searchAdapter.searchLocalCatalog(
                "predator",
                CatalogSearchReadPort.MediaTypeFilter.ALL,
                10
        );

        assertThat(hits)
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Predator", "Prey", "Jungle Survival");

        FilterCriteria noSequelsHighRating = new FilterCriteria(
                new Rating(new BigDecimal("7.0")), null,
                null, null,
                null, null,
                null, null,
                Set.of(), Set.of(), List.of(),
                false, false,
                null, null, null,
                Set.of(), Set.of(), Set.of(),
                null, null, Set.of(),
                true, false,
                RegionCode.of("ES"), Set.of()
        );
        CatalogSearchReadPort.CatalogFilterContext noSequelsContext =
                new CatalogSearchReadPort.CatalogFilterContext(
                        noSequelsHighRating, null, RegionCode.of("ES"), Set.of(), ScoreSourcePreference.OMDB);

        CatalogSearchReadPort.LocalBrowsePage filteredSearch = searchAdapter.searchLocalCatalog(
                "predator",
                CatalogSearchReadPort.MediaTypeFilter.ALL,
                noSequelsContext,
                0,
                10
        );
        assertThat(filteredSearch.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Predator");

        FilterCriteria tagFilter = new FilterCriteria(
                null, null,
                null, null,
                null, null,
                null, null,
                Set.of(), Set.of(), List.of(),
                false, false,
                "tag:predator", null, QueryParser.parse("tag:predator"),
                Set.of(), Set.of(), Set.of(),
                null, null, Set.of(),
                false, false,
                RegionCode.of("ES"), Set.of()
        );
        CatalogSearchReadPort.CatalogFilterContext tagContext =
                new CatalogSearchReadPort.CatalogFilterContext(
                        tagFilter, null, RegionCode.of("ES"), Set.of(), ScoreSourcePreference.OMDB);

        CatalogSearchReadPort.LocalBrowsePage filteredBrowse = searchAdapter.browseLocalCatalog(
                CatalogSearchReadPort.MediaTypeFilter.ALL,
                tagContext,
                0,
                10
        );
        assertThat(filteredBrowse.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Jungle Survival");

        assertThat(searchAdapter.searchLocalCatalog("tag:predator", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Jungle Survival");

        assertThat(searchAdapter.searchLocalCatalog("collection:\"Predator Collection\"", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Prey", "Predator");

        assertThat(searchAdapter.searchLocalCatalog("director:\"Dan Trachtenberg\"", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Prey");

        assertThat(searchAdapter.searchLocalCatalog("country:US", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactlyInAnyOrder("Prey", "Predator", "Jungle Survival");

        assertThat(searchAdapter.searchLocalCatalog("lang:en", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactlyInAnyOrder("Prey", "Predator", "Jungle Survival");
    }
}
