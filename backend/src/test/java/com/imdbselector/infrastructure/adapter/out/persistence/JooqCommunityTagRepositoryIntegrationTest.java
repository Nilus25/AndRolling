package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.CommunityTagRepository;
import com.imdbselector.application.usecase.catalog.GetMediaDetailsUseCase;
import com.imdbselector.application.usecase.catalog.MediaDetailsView;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.domain.model.CatalogEnrichment;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.CommunityTag;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.ImdbId;
import com.imdbselector.domain.valueobject.MediaId;
import com.imdbselector.domain.valueobject.MediaType;
import com.imdbselector.domain.valueobject.MetadataSource;
import com.imdbselector.domain.valueobject.RegionCode;
import com.imdbselector.domain.valueobject.ReleaseYear;
import com.imdbselector.domain.valueobject.SeriesRun;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JooqCommunityTagRepositoryIntegrationTest extends PostgresTestBase {
    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void handlesVotingAutoUnlinkTmdbPreservationUserDeletionAndAdminModerationMerge() {
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, CLOCK);
        JooqUserRepository userRepo = new JooqUserRepository(dsl, CLOCK);
        JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);
        JooqWatchlistSubscriptionRepository subRepo = new JooqWatchlistSubscriptionRepository(dsl, CLOCK);
        JooqWatchlistTagRepository watchlistTagRepo = new JooqWatchlistTagRepository(dsl);
        JooqReviewRepository reviewRepo = new JooqReviewRepository(dsl);
        JooqCatalogEnrichmentRepository enrichmentRepo = new JooqCatalogEnrichmentRepository(dsl, CLOCK);
        JooqCatalogEnrichmentReadAdapter enrichmentRead = new JooqCatalogEnrichmentReadAdapter(dsl, mediaRepo);
        JooqCommunityTagRepository communityTagRepo = new JooqCommunityTagRepository(dsl);
        JooqMediaFilterLookupAdapter filterLookup = new JooqMediaFilterLookupAdapter(dsl);
        JooqCatalogSearchReadAdapter catalogSearch = new JooqCatalogSearchReadAdapter(dsl);

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User alice = User.register("alice_ct_" + suffix, "hash", NOW);
        User bob = User.register("bob_ct_" + suffix, "hash", NOW);
        userRepo.save(alice);
        userRepo.save(bob);

        MediaItem movie = MediaItem.builder(MediaId.random(), "Neon Rain " + suffix, MediaType.MOVIE)
                .imdbId(new ImdbId("tt88" + String.format("%05d", Math.abs(suffix.hashCode()) % 100000)))
                .tmdbId(770_000L + Math.abs(suffix.hashCode() % 10000))
                .director("Ridley Scott")
                .releaseYear(new ReleaseYear(1982))
                .genres(Set.of(Genre.SCI_FI))
                .source(MetadataSource.TMDB)
                .build();
        mediaRepo.upsertAuthoritative(List.of(movie));

        enrichmentRepo.saveEnrichment(movie.id(), new CatalogEnrichment(
                null, null, null, BigDecimal.TEN, new SeriesRun(null, null, null),
                null, null, null, List.of(), List.of(), List.of(), List.of(),
                List.of(
                        Tag.systemSeed(990001L + Math.abs(suffix.hashCode() % 1000), TagSlug.of("neon-city-" + suffix), "Neon City"),
                        Tag.systemSeed(990002L + Math.abs(suffix.hashCode() % 1000), TagSlug.of("bad-kw-" + suffix), "Bad Keyword")
                ),
                NOW, NOW.plus(180, ChronoUnit.DAYS)
        ));

        TagSlug sysSlug = TagSlug.of("neon-city-" + suffix);
        TagSlug badSlug = TagSlug.of("bad-kw-" + suffix);
        TagSlug userSlug = TagSlug.of("rainy-vibe-" + suffix);
        TagSlug dupSlug = TagSlug.of("rainy-mood-" + suffix);

        CommunityTagRepository.VoteMutationResult downBad =
                communityTagRepo.castOrClearVote(alice.id(), movie.id(), badSlug, (short) -1, NOW);
        assertThat(downBad.voteScore()).isEqualTo(-1);
        assertThat(downBad.hidden()).isTrue();
        assertThat(downBad.removed()).isFalse();

        enrichmentRepo.saveEnrichment(movie.id(), new CatalogEnrichment(
                null, null, null, BigDecimal.TEN, new SeriesRun(null, null, null),
                null, null, null, List.of(), List.of(), List.of(), List.of(),
                List.of(Tag.systemSeed(990002L + Math.abs(suffix.hashCode() % 1000), badSlug, "Bad Keyword")),
                NOW, NOW.plus(180, ChronoUnit.DAYS)
        ));

        GetMediaDetailsUseCase detailsUseCase = new GetMediaDetailsUseCase(
                enrichmentRead, userRepo, reviewRepo, catalogSearch, communityTagRepo, RegionCode.of("ES"));
        MediaDetailsView guestDetails = detailsUseCase.execute(null, movie.id(), RegionCode.of("ES")).orElseThrow();
        assertThat(guestDetails.tagViews()).extracting(v -> v.slug()).contains(sysSlug.value()).doesNotContain(badSlug.value());

        MediaDetailsView aliceDetails = detailsUseCase.execute(alice.id(), movie.id(), RegionCode.of("ES")).orElseThrow();
        assertThat(aliceDetails.tagViews())
                .anySatisfy(v -> {
                    assertThat(v.slug()).isEqualTo(badSlug.value());
                    assertThat(v.hidden()).isTrue();
                    assertThat(v.userVote()).isEqualTo((short) -1);
                });

        assertThat(catalogSearch.searchLocalCatalog("tags:" + badSlug.value(),
                com.imdbselector.application.port.out.CatalogSearchReadPort.MediaTypeFilter.ALL, 10)).isEmpty();
        assertThat(catalogSearch.searchLocalCatalog("tags:" + sysSlug.value(),
                com.imdbselector.application.port.out.CatalogSearchReadPort.MediaTypeFilter.ALL, 10))
                .extracting(h -> h.mediaId()).contains(movie.id());

        CommunityTag attached = communityTagRepo.attachAndUpvote(alice.id(), movie.id(), userSlug, "Rainy Vibe", NOW);
        assertThat(attached.voteScore()).isEqualTo(1);
        assertThat(communityTagRepo.countUserAttachedTags(movie.id())).isEqualTo(1);
        assertThat(communityTagRepo.countTagsCreatedByUser(alice.id())).isEqualTo(1);

        CommunityTagRepository.VoteMutationResult clearedUserTag =
                communityTagRepo.castOrClearVote(alice.id(), movie.id(), userSlug, (short) 0, NOW);
        assertThat(clearedUserTag.removed()).isTrue();
        assertThat(communityTagRepo.findVisibleByMediaId(movie.id()))
                .extracting(ct -> ct.tag().slug()).doesNotContain(userSlug);

        communityTagRepo.attachAndUpvote(alice.id(), movie.id(), userSlug, "Rainy Vibe", NOW);
        communityTagRepo.castOrClearVote(bob.id(), movie.id(), userSlug, (short) 1, NOW);
        communityTagRepo.attachAndUpvote(alice.id(), movie.id(), dupSlug, "Rainy Mood", NOW);

        Watchlist bobList = Watchlist.create(bob.id(), "Bob Rainy " + suffix, List.of(movie.id()), NOW);
        watchlistRepo.save(bobList);
        watchlistTagRepo.replaceTags(bobList.id(), List.of(dupSlug), List.of());

        CommunityTagRepository.MergeTagsResult merged = communityTagRepo.mergeTags(dupSlug, userSlug);
        assertThat(merged.sourceSlug()).isEqualTo(dupSlug);
        assertThat(merged.targetSlug()).isEqualTo(userSlug);
        assertThat(communityTagRepo.findBySlug(dupSlug)).isEmpty();
        assertThat(communityTagRepo.findVisibleByMediaId(movie.id()))
                .filteredOn(ct -> ct.tag().slug().equals(userSlug))
                .singleElement()
                .extracting(CommunityTag::voteScore)
                .isEqualTo(2);
        assertThat(watchlistTagRepo.findTagsByWatchlistId(bobList.id()))
                .extracting(Tag::slug)
                .containsExactly(userSlug);

        DeleteUserUseCase deleteUserUseCase = new DeleteUserUseCase(
                userRepo, watchlistRepo, subRepo, reviewRepo, null, null, null, communityTagRepo, new NoopTransactionPort());
        deleteUserUseCase.execute(alice.id());

        assertThat(communityTagRepo.findVisibleByMediaId(movie.id()))
                .filteredOn(ct -> ct.tag().slug().equals(userSlug))
                .singleElement()
                .extracting(CommunityTag::voteScore)
                .isEqualTo(1);
        assertThat(communityTagRepo.findVisibleByMediaId(movie.id()))
                .extracting(ct -> ct.tag().slug())
                .contains(badSlug);

        Tag blocked = communityTagRepo.setTagBlocked(userSlug, true);
        assertThat(blocked.blocked()).isTrue();
        assertThat(communityTagRepo.findVisibleByMediaId(movie.id()))
                .extracting(ct -> ct.tag().slug())
                .doesNotContain(userSlug);
        assertThat(filterLookup.listPopularCommunityTagLabels(50)).doesNotContain(userSlug.value());

        assertThat(communityTagRepo.unlinkTagFromTitle(movie.id(), badSlug)).isTrue();
        communityTagRepo.deleteTagGlobally(userSlug);
        assertThat(communityTagRepo.findBySlug(userSlug)).isEmpty();

        assertThatThrownBy(() -> communityTagRepo.deleteTagGlobally(TagSlug.of("sci-fi")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Curated");
    }
}
