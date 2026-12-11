package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.Franchise;
import com.imdbselector.domain.model.MediaDetails;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Person;
import com.imdbselector.domain.model.StreamingService;
import com.imdbselector.domain.model.Studio;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.valueobject.CastMember;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.CrewJob;
import com.imdbselector.domain.valueobject.CrewMember;
import com.imdbselector.domain.valueobject.FranchisePlacement;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.OfferType;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.StudioKind;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.imdbselector.infrastructure.jooq.Tables.TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.TAG_VOTES;
import static com.imdbselector.infrastructure.jooq.Tables.TITLE_TAGS;
import static com.imdbselector.infrastructure.jooq.Tables.USERS;
import static org.assertj.core.api.Assertions.assertThat;

class JooqCatalogEnrichmentReadAdapterIntegrationTest extends PostgresTestBase {
    private static final Instant FIXED_NOW = Instant.parse("2026-12-04T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void roundTripsEnrichmentAndReadsRegionScopedMediaDetails() {
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, FIXED_CLOCK);
        JooqCatalogEnrichmentRepository writeRepo = new JooqCatalogEnrichmentRepository(dsl, FIXED_CLOCK);
        JooqCatalogEnrichmentReadAdapter readAdapter = new JooqCatalogEnrichmentReadAdapter(dsl, mediaRepo);

        MediaId mediaId = MediaId.random();
        MediaItem seedItem = MediaItem.builder(mediaId, "Dune", MediaType.MOVIE)
                .imdbId(new ImdbId("tt1160419"))
                .tmdbId(438631L)
                .originalTitle("Dune")
                .director("Denis Villeneuve")
                .releaseYear(new ReleaseYear(2021))
                .imdbRating(new Rating(new BigDecimal("8.0")))
                .imdbVotes(900_000)
                .tmdbRating(new Rating(new BigDecimal("7.8")))
                .tmdbVotes(12_000)
                .rtCriticScore(83)
                .metacriticScore(74)
                .runtimeMinutes(155)
                .posterPath("/poster.jpg")
                .originalLanguage("en")
                .originCountry("US")
                .rated("PG-13")
                .overview("A mythic journey.")
                .source(MetadataSource.TMDB)
                .omdbEnrichedAt(FIXED_NOW)
                .build();
        mediaRepo.insertMissing(List.of(seedItem));

        Instant expiresAt = FIXED_NOW.plus(180, ChronoUnit.DAYS);
        Franchise franchise = new Franchise(726871L, "Dune Collection", "/col.jpg", 2, FIXED_NOW, expiresAt);
        Person actor = Person.discovered(1190668L, "Timothee Chalamet", "/tc.jpg");
        Person director = Person.discovered(137427L, "Denis Villeneuve", "/dv.jpg");
        Studio studio = Studio.discovered(923L, StudioKind.PRODUCTION, "Legendary Pictures", "/leg.png");
        RegionalAvailability esAvailability = new RegionalAvailability(
                RegionCode.of("ES"),
                "https://www.themoviedb.org/movie/438631/watch?locale=ES",
                List.of(
                        new StreamingOffer(new StreamingService(8, "Netflix", "/nf.jpg"), OfferType.SUBSCRIPTION),
                        new StreamingOffer(new StreamingService(2, "Apple TV", "/atv.jpg"), OfferType.RENT)
                ),
                FIXED_NOW,
                expiresAt
        );
        RegionalAvailability usAvailability = new RegionalAvailability(
                RegionCode.of("US"),
                "https://www.themoviedb.org/movie/438631/watch?locale=US",
                List.of(new StreamingOffer(new StreamingService(1899, "Max", "/max.jpg"), OfferType.SUBSCRIPTION)),
                FIXED_NOW,
                expiresAt
        );
        Tag tag = Tag.systemSeed(41525L, TagSlug.of("desert-planet"), "Desert Planet");

        CatalogEnrichment enrichment = new CatalogEnrichment(
                "/backdrop.jpg",
                "Beyond fear, destiny awaits.",
                new YoutubeTrailerKey("n9xhJrPXop4"),
                new BigDecimal("145.679"),
                new SeriesRun(null, null, null),
                "Won 6 Oscars",
                franchise,
                new FranchisePlacement(726871L, 1),
                List.of(new CastMember(actor, (short) 0)),
                List.of(new CrewMember(director, CrewJob.DIRECTOR)),
                List.of(studio),
                List.of(esAvailability, usAvailability),
                List.of(tag),
                FIXED_NOW,
                expiresAt
        );
        writeRepo.saveEnrichment(mediaId, enrichment);

        UUID userId = UUID.randomUUID();
        OffsetDateTime nowOffset = FIXED_NOW.atOffset(ZoneOffset.UTC);
        dsl.insertInto(USERS)
                .set(USERS.ID, userId)
                .set(USERS.NAME, "Voter")
                .set(USERS.PASSWORD_HASH, "hash")
                .set(USERS.ROLE, "USER")
                .set(USERS.CREATED_AT, nowOffset)
                .execute();
        UUID tagUuid = dsl.select(TAGS.ID).from(TAGS).where(TAGS.SLUG.eq("desert-planet")).fetchOne(TAGS.ID);
        dsl.insertInto(TAG_VOTES)
                .set(TAG_VOTES.MEDIA_ID, mediaId.value())
                .set(TAG_VOTES.TAG_ID, tagUuid)
                .set(TAG_VOTES.USER_ID, userId)
                .set(TAG_VOTES.VOTE, (short) 1)
                .set(TAG_VOTES.CREATED_AT, nowOffset)
                .execute();
        dsl.update(TITLE_TAGS)
                .set(TITLE_TAGS.VOTE_SCORE, 1)
                .where(TITLE_TAGS.MEDIA_ID.eq(mediaId.value()).and(TITLE_TAGS.TAG_ID.eq(tagUuid)))
                .execute();

        Optional<MediaDetails> esDetails = readAdapter.findDetails(mediaId, RegionCode.of("ES"));
        assertThat(esDetails).isPresent();
        MediaDetails details = esDetails.get();

        assertThat(details.item().backdropPath()).isEqualTo("/backdrop.jpg");
        assertThat(details.item().tagline()).isEqualTo("Beyond fear, destiny awaits.");
        assertThat(details.item().trailer()).isEqualTo(new YoutubeTrailerKey("n9xhJrPXop4"));
        assertThat(details.item().popularity()).isEqualByComparingTo(new BigDecimal("145.679"));
        assertThat(details.item().awardsText()).isEqualTo("Won 6 Oscars");
        assertThat(details.item().franchise()).isEqualTo(new FranchisePlacement(726871L, 1));
        assertThat(details.franchise()).isEqualTo(franchise);
        assertThat(details.cast()).singleElement().satisfies(c -> {
            assertThat(c.person().name()).isEqualTo("Timothee Chalamet");
            assertThat(c.billingOrder()).isEqualTo((short) 0);
        });
        assertThat(details.crew()).singleElement().satisfies(c -> {
            assertThat(c.person().name()).isEqualTo("Denis Villeneuve");
            assertThat(c.job()).isEqualTo(CrewJob.DIRECTOR);
        });
        assertThat(details.studios()).singleElement().extracting(Studio::name).isEqualTo("Legendary Pictures");
        assertThat(details.availability()).isNotNull();
        assertThat(details.availability().region()).isEqualTo(RegionCode.of("ES"));
        assertThat(details.availability().offers())
                .extracting(StreamingOffer::type)
                .containsExactlyInAnyOrder(OfferType.SUBSCRIPTION, OfferType.RENT);
        assertThat(details.tags()).singleElement().satisfies(ct -> {
            assertThat(ct.tag().slug().value()).isEqualTo("desert-planet");
            assertThat(ct.voteScore()).isEqualTo(1);
        });

        Optional<MediaDetails> frDetails = readAdapter.findDetails(mediaId, RegionCode.of("FR"));
        assertThat(frDetails).isPresent();
        assertThat(frDetails.get().availability()).isNull();

        assertThat(readAdapter.findDetails(MediaId.random(), RegionCode.of("ES"))).isEmpty();
    }
}
