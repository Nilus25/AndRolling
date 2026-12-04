package com.imdbselector.application.usecase.watchlist;

import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PinWatchlistUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    private InMemoryWatchlistRepository watchlistRepo;
    private InMemoryWatchlistSubscriptionRepository subscriptionRepo;
    private InMemoryWatchlistPinRepository pinRepo;
    private PinWatchlistUseCase useCase;
    private UserId actorId;
    private UserId otherUserId;

    @BeforeEach
    void setUp() {
        watchlistRepo = new InMemoryWatchlistRepository();
        subscriptionRepo = new InMemoryWatchlistSubscriptionRepository();
        pinRepo = new InMemoryWatchlistPinRepository();
        useCase = new PinWatchlistUseCase(
                watchlistRepo,
                subscriptionRepo,
                pinRepo,
                new NoopTransactionPort(),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
        actorId = new UserId(UUID.randomUUID());
        otherUserId = new UserId(UUID.randomUUID());
    }

    @Test
    void officialPublicWatchlistCanBePinnedWithoutSubscribing() {
        Watchlist official = Watchlist.createOfficial(otherUserId, "IMDb Top 250", List.of(), NOW);
        watchlistRepo.save(official);

        useCase.pin(actorId, official.id());

        assertThat(pinRepo.isPinned(actorId, official.id())).isTrue();
    }

    @Test
    void unsubscribedCommunityWatchlistCannotBePinned() {
        Watchlist community = Watchlist.create(otherUserId, "Friends Picks", List.of(), NOW);
        watchlistRepo.save(community);

        assertThatThrownBy(() -> useCase.pin(actorId, community.id()))
                .isInstanceOf(ForbiddenException.class);
    }
}
