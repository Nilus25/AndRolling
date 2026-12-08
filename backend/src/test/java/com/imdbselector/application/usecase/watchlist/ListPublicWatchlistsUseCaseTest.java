package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.model.Tag;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.TagLink;
import com.imdbselector.domain.valueobject.TagSlug;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ListPublicWatchlistsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");

    @Test
    void returnsTagsAndTagLinksForPublicWatchlists() {
        InMemoryWatchlistRepository watchlistRepo = new InMemoryWatchlistRepository();
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();

        UserId ownerId = new UserId(UUID.randomUUID());
        Watchlist official = Watchlist.createOfficial(ownerId, "IMDb Top 250", List.of(), NOW);
        watchlistRepo.save(official);

        Tag cinema = tagRepo.upsertTag(new TagSlug("cinema"), "Cinema", true);
        Tag classics = tagRepo.upsertTag(new TagSlug("classics"), "Classics", true);
        TagLink link = new TagLink(cinema.slug(), classics.slug());
        tagRepo.replaceTags(official.id(), List.of(cinema.slug(), classics.slug()), List.of(link));

        ListPublicWatchlistsUseCase useCase = new ListPublicWatchlistsUseCase(watchlistRepo, userRepo, tagRepo);
        List<WatchlistSummary> summaries = useCase.execute(null, true);

        assertThat(summaries).hasSize(1);
        WatchlistSummary summary = summaries.getFirst();
        assertThat(summary.tags()).extracting(Tag::slug).containsExactly(cinema.slug(), classics.slug());
        assertThat(summary.tagLinks()).containsExactly(link);
    }
}
