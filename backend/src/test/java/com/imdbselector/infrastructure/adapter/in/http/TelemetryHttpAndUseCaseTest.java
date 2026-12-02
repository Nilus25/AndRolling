package com.imdbselector.infrastructure.adapter.in.http;

import com.imdbselector.application.port.out.TelemetryRepository;
import com.imdbselector.application.usecase.telemetry.GetTelemetrySummaryUseCase;
import com.imdbselector.application.usecase.telemetry.PruneTelemetryUseCase;
import com.imdbselector.application.usecase.telemetry.RecordTelemetryEventUseCase;
import com.imdbselector.application.usecase.telemetry.RecordWebVitalUseCase;
import com.imdbselector.domain.exception.ForbiddenException;
import com.imdbselector.domain.exception.UnauthorizedException;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.telemetry.DeviceClass;
import com.imdbselector.domain.telemetry.TelemetryEvent;
import com.imdbselector.domain.telemetry.TelemetryRange;
import com.imdbselector.domain.telemetry.TelemetryRoute;
import com.imdbselector.domain.telemetry.TelemetrySummary;
import com.imdbselector.domain.telemetry.VitalMetricName;
import com.imdbselector.domain.telemetry.WebVitalSample;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelemetryHttpAndUseCaseTest {

    @Test
    void ingestsValidPayloadsAndRejectsInvalidOnes() throws Exception {
        RecordingTelemetryRepository repo = new RecordingTelemetryRepository();
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-02T15:30:00Z"), ZoneOffset.UTC);
        RecordTelemetryEventUseCase recordEvent = new RecordTelemetryEventUseCase(repo, fixedClock);
        RecordWebVitalUseCase recordVital = new RecordWebVitalUseCase(repo, fixedClock);

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        new TelemetryController(recordEvent, recordVital).registerRoutes(app);
        app.start(0);

        try {
            HttpClient client = HttpClient.newHttpClient();
            String baseUrl = "http://localhost:" + app.port();

            HttpResponse<String> eventRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/telemetry/events"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(
                                    "{\"eventName\":\"guide_cta_click\",\"properties\":{\"cta\":\"guide-hero-guest\",\"email\":\"pii@test.com\"}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(eventRes.statusCode()).isEqualTo(204);
            assertThat(repo.events).hasSize(1);
            assertThat(repo.events.get(0).dimensionKey()).isEqualTo("cta=guide-hero-guest");

            HttpResponse<String> vitalRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/telemetry/vitals"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(
                                    "{\"route\":\"/\",\"metricName\":\"LCP\",\"deviceClass\":\"mobile\",\"value\":1850.0}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(vitalRes.statusCode()).isEqualTo(204);
            assertThat(repo.vitals).hasSize(1);

            HttpResponse<String> badEventRes = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/telemetry/events"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"eventName\":\"hacked_event\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(badEventRes.statusCode()).isEqualTo(400);
        } finally {
            app.stop();
        }
    }

    @Test
    void summaryRequiresAdminAndPruneUsesExpectedCutoffs() {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-02T15:30:00Z"), ZoneOffset.UTC);
        User regularUser = User.register("regular", "hash", fixedClock.instant());
        User adminUser = User.register("admin", "hash", fixedClock.instant());
        adminUser.changeRole(UserRole.ADMIN);
        userRepo.save(regularUser);
        userRepo.save(adminUser);

        RecordingTelemetryRepository repo = new RecordingTelemetryRepository();
        GetTelemetrySummaryUseCase getSummary = new GetTelemetrySummaryUseCase(userRepo, repo, fixedClock);
        PruneTelemetryUseCase prune = new PruneTelemetryUseCase(repo, fixedClock);

        assertThatThrownBy(() -> getSummary.execute(null, "7d", null, null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> getSummary.execute(regularUser.id(), "7d", null, null))
                .isInstanceOf(ForbiddenException.class);

        TelemetrySummary summary = getSummary.execute(adminUser.id(), "5y", "/ca/", "mobile");
        assertThat(summary.range()).isEqualTo(TelemetryRange.Y5);
        assertThat(summary.bucketResolution()).isEqualTo("1m");

        prune.execute();
        assertThat(repo.lastHourlyCutoff).isEqualTo(Instant.parse("2026-09-03T15:30:00Z"));
        assertThat(repo.lastDailyCutoff).isEqualTo(LocalDate.of(2021, 12, 2));
    }

    private static final class RecordingTelemetryRepository implements TelemetryRepository {
        private final List<TelemetryEvent> events = new ArrayList<>();
        private final List<WebVitalSample> vitals = new ArrayList<>();
        private Instant lastHourlyCutoff;
        private LocalDate lastDailyCutoff;

        @Override
        public void incrementEvent(Instant hourBucketUtc, LocalDate dayUtc, TelemetryEvent event) {
            events.add(event);
        }

        @Override
        public void incrementVital(Instant hourBucketUtc, LocalDate dayUtc, WebVitalSample sample) {
            vitals.add(sample);
        }

        @Override
        public TelemetrySummary summarize(
                TelemetryRange range,
                Instant nowUtc,
                TelemetryRoute routeFilter,
                DeviceClass deviceFilter
        ) {
            return new TelemetrySummary(
                    range,
                    range.bucketLabel(),
                    new LinkedHashMap<>(),
                    List.of(),
                    List.of(),
                    List.of()
            );
        }

        @Override
        public long pruneOlderThan(Instant hourlyCutoffUtc, LocalDate dailyCutoffUtc) {
            this.lastHourlyCutoff = hourlyCutoffUtc;
            this.lastDailyCutoff = dailyCutoffUtc;
            return 0L;
        }
    }
}
