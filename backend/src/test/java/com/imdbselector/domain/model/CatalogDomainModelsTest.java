package com.imdbselector.domain.model;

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
import com.imdbselector.domain.valueobject.PersonId;
import com.imdbselector.domain.valueobject.Rating;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.RegionalAvailability;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.StreamingOffer;
import com.imdbselector.domain.valueobject.StudioId;
import com.imdbselector.domain.valueobject.StudioKind;
import com.imdbselector.domain.valueobject.TagId;
import com.imdbselector.domain.valueobject.TagOrigin;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.TagVote;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.VoteDirection;
import com.imdbselector.domain.valueobject.WatchlistId;
import com.imdbselector.domain.valueobject.WatchlistPin;
import com.imdbselector.domain.valueobject.YoutubeTrailerKey;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogDomainModelsTest {
    private static final Instant T0 = Instant.parse("2026-12-04T12:00:00Z");
    private static final Instant T1 = T0.plusSeconds(3600);

    @Test
    void personStudioAndTagUseNaturalKeyEquality() {
        Person p1 = Person.discovered(42L, "Denis Villeneuve", "/dv.jpg");
        Person p2 = new Person(PersonId.random(), 42L, "Denis Villeneuve", null);
        assertThat(p1).isEqualTo(p2).hasSameHashCodeAs(p2);

        Studio s1 = Studio.discovered(923L, StudioKind.PRODUCTION, "Legendary", "/leg.png");
        Studio s2 = new Studio(StudioId.random(), 923L, StudioKind.PRODUCTION, "Legendary", null);
        Studio s3 = Studio.discovered(923L, StudioKind.NETWORK, "Legendary", null);
        assertThat(s1).isEqualTo(s2).hasSameHashCodeAs(s2);
        assertThat(s1).isNotEqualTo(s3);

        Tag t1 = Tag.systemSeed(100L, TagSlug.of("time-travel"), "Time Travel");
        Tag t2 = new Tag(TagId.random(), TagSlug.of("time-travel"), "Time travel", TagOrigin.SYSTEM, 100L);
        assertThat(t1).isEqualTo(t2).hasSameHashCodeAs(t2);
    }

    @Test
    void tagRejectsKeywordIdForUserOrigin() {
        assertThatThrownBy(() -> new Tag(
                TagId.random(),
                TagSlug.of("cozy"),
                "Cozy",
                TagOrigin.USER,
                123L
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void valueObjectsValidateAndNormalizeInputs() {
        assertThat(RegionCode.of(" es ").value()).isEqualTo("ES");
        assertThatThrownBy(() -> RegionCode.of("ESP")).isInstanceOf(IllegalArgumentException.class);

        assertThat(YoutubeTrailerKey.ofNullable("n9xhJrPXop4")).isNotNull();
        assertThat(YoutubeTrailerKey.ofNullable("bad!")).isNull();
        assertThatThrownBy(() -> new YoutubeTrailerKey("bad!")).isInstanceOf(IllegalArgumentException.class);

        assertThat(SeriesRun.ofNullable(null, null, "   ")).isNull();
        SeriesRun run = SeriesRun.ofNullable(-1, 62, " Ended ");
        assertThat(run).isNotNull();
        assertThat(run.seasons()).isNull();
        assertThat(run.episodes()).isEqualTo(62);
        assertThat(run.status()).isEqualTo("Ended");

        assertThat(FranchisePlacement.ofNullable(null, 1)).isNull();
        FranchisePlacement placement = FranchisePlacement.ofNullable(726871L, -2);
        assertThat(placement).isNotNull();
        assertThat(placement.partNumber()).isNull();
    }

    @Test
    void regionalAvailabilityDropsNonHttpsLinksAndRejectsInvalidExpiry() {
        StreamingOffer offer = new StreamingOffer(
                new StreamingService(8, "Netflix", "/nf.jpg"),
                OfferType.SUBSCRIPTION
        );
        RegionalAvailability availability = new RegionalAvailability(
                RegionCode.of("es"),
                "http://insecure.example/watch",
                List.of(offer),
                T0,
                T1
        );
        assertThat(availability.region().value()).isEqualTo("ES");
        assertThat(availability.justWatchLink()).isNull();
        assertThat(availability.offers()).containsExactly(offer);

        assertThatThrownBy(() -> new RegionalAvailability(
                RegionCode.of("ES"),
                "https://www.justwatch.com/es/movie/dune",
                List.of(),
                T1,
                T0
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void franchiseRejectsInvalidExpiryAndSupportsNaturalEquality() {
        Franchise f1 = new Franchise(726871L, "Dune Collection", "/col.jpg", 2, T0, T1);
        Franchise f2 = new Franchise(726871L, "Dune Collection", null, null, T0, T1);
        assertThat(f1).isEqualTo(f2).hasSameHashCodeAs(f2);

        assertThatThrownBy(() -> new Franchise(726871L, "Dune", null, 2, T1, T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void voteDirectionTagVoteAndWatchlistPinEnforceInvariants() {
        assertThat(VoteDirection.fromValue(1)).isEqualTo(VoteDirection.UP);
        assertThat(VoteDirection.fromValue(-1)).isEqualTo(VoteDirection.DOWN);
        assertThatThrownBy(() -> VoteDirection.fromValue(0)).isInstanceOf(IllegalArgumentException.class);

        TagVote vote = new TagVote(MediaId.random(), TagId.random(), UserId.random(), VoteDirection.UP, T0);
        assertThat(vote.direction().value()).isEqualTo(1);

        WatchlistPin pin = new WatchlistPin(UserId.random(), WatchlistId.random(), T0);
        assertThat(pin.pinnedAt()).isEqualTo(T0);
    }

    @Test
    void mediaItemLegacyConstructorsDefaultEnrichmentFieldsAndCanonicalNormalizes() {
        MediaId id = MediaId.random();
        MediaItem legacy = new MediaItem(
                id,
                new ImdbId("tt1160419"),
                "Dune",
                "Denis Villeneuve",
                new ReleaseYear(2021),
                new Rating(new BigDecimal("8.0")),
                MediaType.MOVIE,
                null,
                Set.of(),
                MetadataSource.TMDB
        );
        assertThat(legacy.backdropPath()).isNull();
        assertThat(legacy.seriesRun()).isNull();
        assertThat(legacy.franchise()).isNull();

        MediaItem enriched = new MediaItem(
                id,
                new ImdbId("tt1160419"),
                438631L,
                "Dune",
                null,
                "Denis Villeneuve",
                new ReleaseYear(2021),
                new Rating(new BigDecimal("8.0")),
                900_000,
                null,
                null,
                null,
                null,
                155,
                MediaType.MOVIE,
                "/poster.jpg",
                "en",
                "US",
                "PG-13",
                "Overview",
                null,
                Set.of(),
                MetadataSource.TMDB,
                T0,
                null,
                0,
                "  /backdrop.jpg  ",
                "  ",
                new YoutubeTrailerKey("n9xhJrPXop4"),
                new BigDecimal("-5.000"),
                null,
                " Won 6 Oscars ",
                new FranchisePlacement(726871L, 1),
                T1,
                T0
        );
        assertThat(enriched.backdropPath()).isEqualTo("/backdrop.jpg");
        assertThat(enriched.tagline()).isNull();
        assertThat(enriched.popularity()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(enriched.awardsText()).isEqualTo("Won 6 Oscars");
        assertThat(enriched.tmdbExpiresAt()).isEqualTo(T1);

        MediaDetails details = new MediaDetails(
                enriched,
                new Franchise(726871L, "Dune Collection", "/col.jpg", 2, T0, T1),
                List.of(new CastMember(Person.discovered(101L, "Timothee Chalamet", null), (short) 0)),
                List.of(new CrewMember(Person.discovered(201L, "Denis Villeneuve", null), CrewJob.DIRECTOR)),
                List.of(Studio.discovered(923L, StudioKind.PRODUCTION, "Legendary", null)),
                null,
                List.of(new CommunityTag(Tag.systemSeed(1L, TagSlug.of("desert"), "Desert"), 3))
        );
        assertThat(details.cast()).hasSize(1);
        assertThat(details.crew()).hasSize(1);
        assertThat(details.tags()).singleElement().extracting(CommunityTag::voteScore).isEqualTo(3);
    }

    @Test
    void catalogEnrichmentHelpersPreserveFields() {
        Franchise franchise = new Franchise(726871L, "Dune Collection", "/col.jpg", 2, T0, T1);
        CatalogEnrichment updated = CatalogEnrichment.empty()
                .withAwardsText("Won 6 Oscars")
                .withFranchise(franchise, 1);

        assertThat(updated.awardsText()).isEqualTo("Won 6 Oscars");
        assertThat(updated.franchise()).isEqualTo(franchise);
        assertThat(updated.franchisePlacement()).isEqualTo(new FranchisePlacement(726871L, 1));
    }
}
