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
import com.imdbselector.domain.valueobject.ProgressStatus;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.ScoreSourcePreference;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import static com.imdbselector.infrastructure.jooq.Tables.USERS;
import static com.imdbselector.infrastructure.jooq.Tables.USER_SEEN_MEDIA;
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
        MediaItem predator = MediaItem.builder(predatorId, "Predator", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0093773"))
                .tmdbId(106L)
                .originalTitle("Predator")
                .director("John McTiernan")
                .releaseYear(new ReleaseYear(1987))
                .imdbRating(new Rating(new BigDecimal("7.8")))
                .imdbVotes(450_000)
                .tmdbRating(new Rating(new BigDecimal("7.5")))
                .tmdbVotes(5_000)
                .rtCriticScore(70)
                .metacriticScore(70)
                .runtimeMinutes(107)
                .posterPath("/predator.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("R")
                .overview("A team of commandos in a Central American jungle.")
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

        MediaId preyId = MediaId.random();
        MediaItem prey = MediaItem.builder(preyId, "Prey", MediaType.MOVIE)
                .imdbId(new ImdbId("tt11866324"))
                .tmdbId(766507L)
                .originalTitle("Prey")
                .director("Dan Trachtenberg")
                .releaseYear(new ReleaseYear(2022))
                .imdbRating(new Rating(new BigDecimal("7.1")))
                .imdbVotes(230_000)
                .tmdbRating(new Rating(new BigDecimal("7.7")))
                .tmdbVotes(6_000)
                .rtCriticScore(90)
                .metacriticScore(71)
                .runtimeMinutes(100)
                .posterPath("/prey.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("R")
                .overview("Set in the Comanche Nation 300 years ago.")
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

        MediaId tagOnlyId = MediaId.random();
        MediaItem tagOnly = MediaItem.builder(tagOnlyId, "Jungle Survival", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0000999"))
                .tmdbId(999999L)
                .originalTitle("Jungle Survival")
                .director("Someone Else")
                .releaseYear(new ReleaseYear(2020))
                .imdbRating(new Rating(new BigDecimal("6.5")))
                .imdbVotes(10_000)
                .tmdbRating(new Rating(new BigDecimal("6.5")))
                .tmdbVotes(1_000)
                .rtCriticScore(10)
                .metacriticScore(50)
                .runtimeMinutes(95)
                .posterPath("/jungle.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("PG-13")
                .overview("Unrelated movie with a matching tag.")
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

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
                .containsExactly("Predator", "Prey");

        assertThat(searchAdapter.searchLocalCatalog("franchise:\"Predator Collection\"", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Predator", "Prey");

        assertThat(searchAdapter.searchLocalCatalog("Comanche", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Prey");

        assertThat(searchAdapter.searchLocalCatalog("plot:Comanche", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Prey");

        assertThat(searchAdapter.searchLocalCatalog("synopsis:\"Comanche Nation\"", CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Prey");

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

    @Test
    void sameTmdbIdAcrossDifferentMediaTypesCoexistsAndCompositeNullTmdbIdQualifiesForEnrichment() {
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(
                dsl,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
        MediaItem tvSeries = MediaItem.builder(MediaId.random(), "Silk Stalkings", MediaType.TV_SERIES)
                .imdbId(new ImdbId("tt0101198"))
                .tmdbId(3114L)
                .originalTitle("Silk Stalkings")
                .releaseYear(new ReleaseYear(1991))
                .imdbRating(new Rating(new BigDecimal("6.8")))
                .imdbVotes(3_000)
                .tmdbRating(new Rating(new BigDecimal("6.5")))
                .tmdbVotes(50)
                .runtimeMinutes(45)
                .posterPath("/silk.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("TV-14")
                .overview("Detectives.")
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();
        MediaItem movie = MediaItem.builder(MediaId.random(), "The Searchers", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0049730"))
                .tmdbId(3114L)
                .originalTitle("The Searchers")
                .director("John Ford")
                .releaseYear(new ReleaseYear(1956))
                .imdbRating(new Rating(new BigDecimal("7.8")))
                .imdbVotes(104_018)
                .tmdbRating(new Rating(new BigDecimal("7.7")))
                .tmdbVotes(1_675)
                .metacriticScore(94)
                .runtimeMinutes(119)
                .posterPath("/searchers.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("Approved")
                .overview("Civil War veteran.")
                .source(MetadataSource.COMPOSITE)
                .omdbEnrichedAt(FIXED_NOW)
                .build();
        MediaItem compositeMissingTmdb = MediaItem.builder(MediaId.random(), "Needs Rebackfill", MediaType.MOVIE)
                .imdbId(new ImdbId("tt0050000"))
                .originalTitle("Needs Rebackfill")
                .releaseYear(new ReleaseYear(1957))
                .imdbRating(new Rating(new BigDecimal("7.1")))
                .imdbVotes(1_200)
                .tmdbRating(new Rating(new BigDecimal("7.0")))
                .tmdbVotes(40)
                .runtimeMinutes(90)
                .posterPath("/rebackfill.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("Approved")
                .overview("Composite row with null tmdb_id.")
                .source(MetadataSource.COMPOSITE)
                .omdbEnrichedAt(FIXED_NOW)
                .build();

        mediaRepo.insertMissing(List.of(tvSeries, movie, compositeMissingTmdb));

        assertThat(mediaRepo.findByTmdbId(3114L, MediaType.TV_SERIES))
                .map(MediaItem::title)
                .contains("Silk Stalkings");
        assertThat(mediaRepo.findByTmdbId(3114L, MediaType.MOVIE))
                .map(MediaItem::title)
                .contains("The Searchers");
        assertThat(mediaRepo.findItemsNeedingTmdbEnrichment(10))
                .extracting(MediaItem::title)
                .contains("Needs Rebackfill");
    }

    @Test
    void searchLocalCatalogAppliesSevenTierHierarchyAndShortQueryGuardrail() {
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, FIXED_CLOCK);
        JooqCatalogEnrichmentRepository writeRepo = new JooqCatalogEnrichmentRepository(dsl, FIXED_CLOCK);
        JooqCatalogSearchReadAdapter searchAdapter = new JooqCatalogSearchReadAdapter(dsl);

        MediaItem exactBee = testMovie("tt1000001", 1000001L, "Bee", "Other", "Plot.", new BigDecimal("10.0"));
        MediaItem startsWordBee = testMovie("tt1000002", 1000002L, "Bee Movie", "Other", "Plot.", new BigDecimal("10.0"));
        MediaItem containsWordBee = testMovie("tt1000003", 1000003L, "The Bee Keeper", "Other", "Plot.", new BigDecimal("10.0"));
        MediaItem prefixBee = testMovie("tt1000004", 1000004L, "Beethoven", "Other", "Plot.", new BigDecimal("50.0"));
        MediaItem overviewBee = testMovie("tt1000005", 1000005L, "Honey Story", "Other", "A bee saves the hive.", new BigDecimal("10.0"));
        MediaItem substringBee = testMovie("tt1000006", 1000006L, "Frisbee", "Other", "Plot.", new BigDecimal("99.0"));
        MediaItem noisyDirectorBee = testMovie("tt1000007", 1000007L, "Noisy Director", "William Beebe", "Plot.", new BigDecimal("99.0"));
        MediaItem wordStartDirectorBee = testMovie("tt1000008", 1000008L, "WordStart Director", "John Bee", "Plot.", new BigDecimal("10.0"));

        mediaRepo.insertMissing(List.of(
                exactBee, startsWordBee, containsWordBee, prefixBee,
                overviewBee, substringBee, noisyDirectorBee, wordStartDirectorBee
        ));

        CatalogSearchReadPort.LocalBrowsePage beePage = searchAdapter.searchLocalCatalog(
                "bee", CatalogSearchReadPort.MediaTypeFilter.ALL, 0, 20);
        assertThat(beePage.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly(
                        "Bee",
                        "Bee Movie",
                        "The Bee Keeper",
                        "Beethoven",
                        "Honey Story",
                        "Frisbee",
                        "WordStart Director"
                );
        assertThat(beePage.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::matchTier)
                .containsExactly(0, 1, 2, 3, 4, 5, 6);

        MediaItem miraculous = testMovie(
                "tt2000001", 2000001L, "Miraculous", "Thomas Astruc",
                "A teenager transforms into Ladybug to protect Paris.", new BigDecimal("15.0"));
        MediaItem substringLadybug = testMovie(
                "tt2000002", 2000002L, "Superladybug", "Someone", "Unrelated.", new BigDecimal("80.0"));
        mediaRepo.insertMissing(List.of(miraculous, substringLadybug));

        CatalogSearchReadPort.LocalBrowsePage ladybugPage = searchAdapter.searchLocalCatalog(
                "ladybug", CatalogSearchReadPort.MediaTypeFilter.ALL, 0, 10);
        assertThat(ladybugPage.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Miraculous", "Superladybug");
        assertThat(ladybugPage.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::matchTier)
                .containsExactly(4, 5);

        MediaItem kenLoachFilm = testMovie(
                "tt3000001", 3000001L, "I, Daniel Blake", "Ken Loach",
                "Carpenter navigates benefits system.", new BigDecimal("12.0"));
        MediaItem anthologySeries = new MediaItem(
                MediaId.random(),
                new ImdbId("tt3000002"),
                3000002L,
                "Play for Today",
                "Play for Today",
                "",
                new ReleaseYear(1970),
                new Rating(new BigDecimal("6.5")),
                500,
                new Rating(new BigDecimal("6.5")),
                20,
                null,
                null,
                60,
                MediaType.TV_SERIES,
                "/pft.jpg",
                "en",
                "GB",
                "TV-PG",
                "British television anthology drama series.",
                null,
                Set.of(),
                MetadataSource.TMDB,
                FIXED_NOW,
                null,
                0,
                null,
                null,
                null,
                new BigDecimal("95.0"),
                new SeriesRun(14, 300, "Ended"),
                null,
                null,
                FIXED_NOW,
                FIXED_NOW.plus(30, ChronoUnit.DAYS)
        );
        mediaRepo.insertMissing(List.of(kenLoachFilm, anthologySeries));
        writeRepo.saveEnrichment(
                anthologySeries.id(),
                new CatalogEnrichment(
                        null, null, null, new BigDecimal("95.0"),
                        new SeriesRun(14, 300, "Ended"), null, null, null,
                        List.of(),
                        List.of(new com.imdbselector.domain.valueobject.CrewMember(
                                com.imdbselector.domain.model.Person.discovered(15488L, "Ken Loach", null),
                                com.imdbselector.domain.valueobject.CrewJob.DIRECTOR
                        )),
                        List.of(), List.of(), List.of(),
                        FIXED_NOW, FIXED_NOW.plus(30, ChronoUnit.DAYS)
                )
        );

        CatalogSearchReadPort.LocalBrowsePage kenLoachPage = searchAdapter.searchLocalCatalog(
                "Ken Loach", CatalogSearchReadPort.MediaTypeFilter.ALL, 0, 10);
        assertThat(kenLoachPage.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("I, Daniel Blake", "Play for Today");
        assertThat(kenLoachPage.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::matchTier)
                .containsExactly(6, 7);

        CatalogSearchReadPort.LocalBrowsePage fuzzyTypoPage = searchAdapter.searchLocalCatalog(
                "Ken Loch", CatalogSearchReadPort.MediaTypeFilter.ALL, 0, 10);
        assertThat(fuzzyTypoPage.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("I, Daniel Blake", "Play for Today");
    }

    @Test
    void noSequelsAllowsSequelWhenImmediatePreviousPartIsSeen() {
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, FIXED_CLOCK);
        JooqCatalogEnrichmentRepository enrichmentRepo = new JooqCatalogEnrichmentRepository(dsl, FIXED_CLOCK);
        JooqCatalogSearchReadAdapter searchAdapter = new JooqCatalogSearchReadAdapter(dsl);

        Franchise trilogy = new Franchise(
                777L,
                "Test Trilogy",
                "/trilogy.jpg",
                3,
                FIXED_NOW,
                FIXED_NOW.plus(30, ChronoUnit.DAYS)
        );
        MediaItem partOne = testMovie("tt7770001", 77701L, "Trilogy Part 1", "Director", "Overview", new BigDecimal("50.000"));
        MediaItem partTwo = testMovie("tt7770002", 77702L, "Trilogy Part 2", "Director", "Overview", new BigDecimal("40.000"));
        MediaItem partThree = testMovie("tt7770003", 77703L, "Trilogy Part 3", "Director", "Overview", new BigDecimal("30.000"));
        mediaRepo.upsertAuthoritative(List.of(partOne, partTwo, partThree));

        enrichmentRepo.saveEnrichment(partOne.id(), new CatalogEnrichment(
                null, null, null, null, null, null, trilogy, new FranchisePlacement(777L, 1),
                List.of(), List.of(), List.of(), List.of(), List.of(), FIXED_NOW, FIXED_NOW.plus(30, ChronoUnit.DAYS)));
        enrichmentRepo.saveEnrichment(partTwo.id(), new CatalogEnrichment(
                null, null, null, null, null, null, trilogy, new FranchisePlacement(777L, 2),
                List.of(), List.of(), List.of(), List.of(), List.of(), FIXED_NOW, FIXED_NOW.plus(30, ChronoUnit.DAYS)));
        enrichmentRepo.saveEnrichment(partThree.id(), new CatalogEnrichment(
                null, null, null, null, null, null, trilogy, new FranchisePlacement(777L, 3),
                List.of(), List.of(), List.of(), List.of(), List.of(), FIXED_NOW, FIXED_NOW.plus(30, ChronoUnit.DAYS)));

        UserId actorId = UserId.random();
        dsl.insertInto(USERS)
                .set(USERS.ID, actorId.value())
                .set(USERS.NAME, "sequel-tester-" + actorId.value())
                .execute();
        dsl.insertInto(USER_SEEN_MEDIA)
                .set(USER_SEEN_MEDIA.USER_ID, actorId.value())
                .set(USER_SEEN_MEDIA.MEDIA_ID, partOne.id().value())
                .set(USER_SEEN_MEDIA.STATUS, ProgressStatus.SEEN.name())
                .execute();

        FilterCriteria noSequelsToggle = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false,
                null, null, null,
                Set.of(), Set.of(), Set.of(), null, null, Set.of(),
                true, false, RegionCode.of("ES"), Set.of()
        );
        CatalogSearchReadPort.CatalogFilterContext userContext = new CatalogSearchReadPort.CatalogFilterContext(
                noSequelsToggle, actorId, RegionCode.of("ES"), Set.of(), ScoreSourcePreference.OMDB);
        CatalogSearchReadPort.LocalBrowsePage userResults = searchAdapter.searchLocalCatalog(
                "Trilogy", CatalogSearchReadPort.MediaTypeFilter.ALL, userContext, 0, 10);

        assertThat(userResults.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Trilogy Part 1", "Trilogy Part 2");

        FilterCriteria noSequelsQuery = new FilterCriteria(
                null, null, null, null, null, null, null, null,
                Set.of(), Set.of(), List.of(), false, false,
                "no_sequels", null, QueryParser.parse("no_sequels"),
                Set.of(), Set.of(), Set.of(), null, null, Set.of(),
                false, false, RegionCode.of("ES"), Set.of()
        );
        CatalogSearchReadPort.CatalogFilterContext queryContext = new CatalogSearchReadPort.CatalogFilterContext(
                noSequelsQuery, actorId, RegionCode.of("ES"), Set.of(), ScoreSourcePreference.OMDB);
        CatalogSearchReadPort.LocalBrowsePage queryResults = searchAdapter.searchLocalCatalog(
                "Trilogy", CatalogSearchReadPort.MediaTypeFilter.ALL, queryContext, 0, 10);

        assertThat(queryResults.hits())
                .extracting(CatalogSearchReadPort.LocalSearchHit::title)
                .containsExactly("Trilogy Part 1", "Trilogy Part 2");
    }

    private static MediaItem testMovie(
            String imdbId,
            long tmdbId,
            String title,
            String director,
            String overview,
            BigDecimal popularity
    ) {
        return new MediaItem(
                MediaId.random(),
                new ImdbId(imdbId),
                tmdbId,
                title,
                title,
                director,
                new ReleaseYear(2020),
                new Rating(new BigDecimal("7.0")),
                10_000,
                new Rating(new BigDecimal("7.0")),
                1_000,
                null,
                null,
                100,
                MediaType.MOVIE,
                "/poster.jpg",
                "en",
                "US",
                "PG-13",
                overview,
                null,
                Set.of(),
                MetadataSource.TMDB,
                FIXED_NOW,
                null,
                0,
                null,
                null,
                null,
                popularity,
                null,
                null,
                null,
                FIXED_NOW,
                FIXED_NOW.plus(30, ChronoUnit.DAYS)
        );
    }
}
