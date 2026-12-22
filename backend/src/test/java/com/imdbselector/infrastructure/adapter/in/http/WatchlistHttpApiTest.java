package com.imdbselector.infrastructure.adapter.in.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.usecase.auth.AuthenticateTokenUseCase;
import com.imdbselector.application.usecase.auth.ChangePasswordUseCase;
import com.imdbselector.application.usecase.auth.LoginUserUseCase;
import com.imdbselector.application.usecase.auth.LogoutUserUseCase;
import com.imdbselector.application.usecase.auth.RegisterUserUseCase;
import com.imdbselector.application.usecase.catalog.GetFilterMetadataUseCase;
import com.imdbselector.application.usecase.user.DeleteUserUseCase;
import com.imdbselector.application.usecase.user.ExportUserDataUseCase;
import com.imdbselector.application.usecase.user.GetUserDetailsUseCase;
import com.imdbselector.application.usecase.user.MarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UnmarkMediaSeenUseCase;
import com.imdbselector.application.usecase.user.UpdateQueryFlavorUseCase;
import com.imdbselector.application.usecase.watchlist.ChangeWatchlistVisibilityUseCase;
import com.imdbselector.application.usecase.watchlist.CloneWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.DeleteWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ExportWatchlistCsvUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistItemsUseCase;
import com.imdbselector.application.usecase.watchlist.GetWatchlistLibraryUseCase;
import com.imdbselector.application.usecase.watchlist.ImportWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.ListPublicWatchlistsUseCase;
import com.imdbselector.application.usecase.watchlist.PinWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.PreviewWatchlistUpdateUseCase;
import com.imdbselector.application.usecase.watchlist.RenameWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.RestoreWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.SetWatchlistTagsUseCase;
import com.imdbselector.application.usecase.watchlist.SubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UnsubscribeWatchlistUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistMetadataUseCase;
import com.imdbselector.application.usecase.watchlist.UpdateWatchlistUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.WatchlistVisibility;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistParser;
import com.imdbselector.infrastructure.adapter.out.csv.OpenCsvWatchlistWriter;
import com.imdbselector.infrastructure.adapter.out.security.BcryptPasswordHasher;
import com.imdbselector.infrastructure.adapter.out.security.JwtTokenAdapter;
import com.imdbselector.infrastructure.config.SecuritySettings;
import com.imdbselector.testdoubles.InMemoryMediaItemRepository;
import com.imdbselector.testdoubles.InMemoryUserRepository;
import com.imdbselector.testdoubles.InMemoryVirtualWatchlistReadPort;
import com.imdbselector.testdoubles.InMemoryWatchlistPinRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistSubscriptionRepository;
import com.imdbselector.testdoubles.InMemoryWatchlistTagRepository;
import com.imdbselector.testdoubles.NoopTransactionPort;
import com.imdbselector.testdoubles.TestFixtures;
import com.opencsv.CSVReader;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WatchlistHttpApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String CSV_WITH_BOM = "\uFEFF" + """
            Const,Title,URL,Title Type,IMDb Rating,Year,Genres,Directors
            tt0111161,The Shawshank Redemption,https://www.imdb.com/title/tt0111161/,Movie,9.3,1994,Drama,Frank Darabont
            tt0068646,The Godfather,https://www.imdb.com/title/tt0068646/,Movie,9.2,1972,"Crime, Drama",Francis Ford Coppola
            """;

    private static final String CSV_UPDATE = """
            Const,Title,URL,Title Type,IMDb Rating,Year,Genres,Directors
            tt0111161,The Shawshank Redemption,https://www.imdb.com/title/tt0111161/,Movie,9.3,1994,Drama,Frank Darabont
            tt0468569,The Dark Knight,https://www.imdb.com/title/tt0468569/,Movie,9.0,2008,"Action, Crime",Christopher Nolan
            """;

    private static final String CSV_XSS_URL = """
            Const,Title,URL,Title Type,IMDb Rating,Year,Genres,Directors
            tt0111161,Bad Movie,javascript:alert(1),Movie,9.0,2008,Action,Director
            """;

    @Test
    void handlesWatchlistLifecycleDormantSubscriptionsAndValidationEdgeCases() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.systemUTC();
        OpenCsvWatchlistParser csvParser = new OpenCsvWatchlistParser();
        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", clock, Duration.ofHours(1));
        GetUserDetailsUseCase getDetails = new GetUserDetailsUseCase(userRepo, mediaRepo);
        AuthRequestContext authContext = new AuthRequestContext(
                new AuthenticateTokenUseCase(tokenPort, userRepo), false);

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        SecurityHeaders.register(app);
        new AuthController(
                new RegisterUserUseCase(userRepo, hasher, tokenPort, noopTx, clock),
                new LoginUserUseCase(userRepo, hasher, tokenPort),
                new LogoutUserUseCase(userRepo),
                new ChangePasswordUseCase(userRepo, hasher, tokenPort, noopTx),
                getDetails,
                authContext
        ).registerRoutes(app);
        TestFixtures.userController(
                new ExportUserDataUseCase(userRepo, wlRepo, subRepo, mediaRepo, clock),
                null,
                null,
                new UpdateQueryFlavorUseCase(userRepo, noopTx),
                new DeleteUserUseCase(userRepo, wlRepo, subRepo, noopTx),
                new MarkMediaSeenUseCase(userRepo, mediaRepo, noopTx, clock),
                new UnmarkMediaSeenUseCase(userRepo, noopTx),
                null,
                null,
                null,
                null,
                authContext,
                clock
        ).registerRoutes(app);
        new WatchlistCrudController(
                TestFixtures.importWatchlist(wlRepo, mediaRepo, csvParser, noopTx, clock),
                new PreviewWatchlistUpdateUseCase(wlRepo, mediaRepo, csvParser),
                TestFixtures.updateWatchlist(wlRepo, mediaRepo, userRepo, csvParser, noopTx, clock),
                new DeleteWatchlistUseCase(wlRepo, subRepo, noopTx),
                authContext,
                SecuritySettings.DEFAULT_MAX_UPLOAD_BYTES
        ).registerRoutes(app);
        new WatchlistSharingController(
                new SubscribeWatchlistUseCase(wlRepo, subRepo),
                new UnsubscribeWatchlistUseCase(subRepo),
                authContext
        ).registerRoutes(app);
        new MetadataController(
                new GetFilterMetadataUseCase(mediaRepo),
                null
        ).registerRoutes(app);
        GetWatchlistItemsUseCase getWatchlistItems = TestFixtures.getWatchlistItems(
                wlRepo, subRepo, mediaRepo, userRepo);
        new WatchlistBrowseController(
                new ListPublicWatchlistsUseCase(wlRepo, userRepo),
                getWatchlistItems,
                new ExportWatchlistCsvUseCase(getWatchlistItems, new OpenCsvWatchlistWriter(clock)),
                authContext
        ).registerRoutes(app);
        RenameWatchlistUseCase renameWatchlist = new RenameWatchlistUseCase(
                wlRepo, pinRepo, tagRepo, userRepo, noopTx, clock);
        ChangeWatchlistVisibilityUseCase changeVisibility = new ChangeWatchlistVisibilityUseCase(
                wlRepo, noopTx, clock);
        SetWatchlistTagsUseCase setTags = new SetWatchlistTagsUseCase(wlRepo, tagRepo, noopTx);
        com.imdbselector.application.port.out.PublicWatchlistSearchPort emptySearchPort =
                (query, viewerId) -> new com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicWatchlistSearchPage(
                        List.of(), List.of(), false);
        new WatchlistLibraryController(
                new GetWatchlistLibraryUseCase(wlRepo, subRepo, pinRepo, tagRepo, virtualPort, userRepo),
                new com.imdbselector.application.usecase.watchlist.SearchPublicWatchlistsUseCase(emptySearchPort),
                new com.imdbselector.application.usecase.watchlist.GetPublicTagTreeUseCase(emptySearchPort),
                new com.imdbselector.application.usecase.watchlist.ToggleWatchlistLikeUseCase(
                        wlRepo, new com.imdbselector.testdoubles.InMemoryWatchlistLikeRepository(), noopTx, clock),
                new UpdateWatchlistMetadataUseCase(
                        wlRepo, pinRepo, tagRepo, userRepo, renameWatchlist, changeVisibility, setTags, noopTx),
                new RestoreWatchlistUseCase(wlRepo, pinRepo, tagRepo, userRepo, noopTx, clock),
                new CloneWatchlistUseCase(wlRepo, subRepo, virtualPort, userRepo, noopTx, clock),
                new PinWatchlistUseCase(wlRepo, subRepo, pinRepo, noopTx, clock),
                setTags,
                authContext
        ).registerRoutes(app);

        app.start(0);
        try {
            String base = "http://localhost:" + app.port();
            HttpClient ownerClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            HttpClient subscriberClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

            register(ownerClient, base, "OwnerOne", "password123");
            register(subscriberClient, base, "FriendTwo", "password123");

            HttpResponse<String> metadataRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/metadata/filters")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(metadataRes.statusCode()).isEqualTo(200);
            assertThat(metadataRes.body()).contains("genres");

            HttpResponse<String> xssImport = sendMultipart(
                    ownerClient, "POST", base + "/api/watchlists/import",
                    Map.of("name", "BadList"), "file", "bad.csv", CSV_XSS_URL);
            assertThat(xssImport.statusCode()).isEqualTo(400);

            HttpResponse<String> importRes = sendMultipart(
                    ownerClient, "POST", base + "/api/watchlists/import",
                    Map.of("name", "Classics"), "file", "classics.csv", CSV_WITH_BOM);
            assertThat(importRes.statusCode()).isEqualTo(201);
            JsonNode created = MAPPER.readTree(importRes.body());
            String watchlistId = created.get("id").asText();
            assertThat(created.get("itemCount").asInt()).isEqualTo(2);

            HttpResponse<String> populatedMetadataRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/metadata/filters")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(populatedMetadataRes.statusCode()).isEqualTo(200);
            JsonNode populatedMeta = MAPPER.readTree(populatedMetadataRes.body());
            assertThat(populatedMeta.get("genres").toString()).contains("Crime", "Drama");
            assertThat(populatedMeta.get("mediaTypes").toString()).contains("Movie");
            assertThat(populatedMeta.get("minYear").asInt()).isEqualTo(1972);

            HttpResponse<String> previewRes = sendMultipart(
                    ownerClient, "POST", base + "/api/watchlists/" + watchlistId + "/import/preview",
                    Map.of(), "file", "update.csv", CSV_UPDATE);
            assertThat(previewRes.statusCode()).isEqualTo(200);
            JsonNode preview = MAPPER.readTree(previewRes.body());
            assertThat(preview.get("added")).hasSize(1);
            assertThat(preview.get("removed")).hasSize(1);
            String darkKnightId = preview.get("added").get(0).get("id").asText();
            String godfatherId = preview.get("removed").get(0).get("id").asText();

            HttpResponse<String> applyRes = sendMultipart(
                    ownerClient, "PUT", base + "/api/watchlists/" + watchlistId + "/import",
                    Map.of("keepRemovedIds", godfatherId, "markSeenIds", darkKnightId),
                    "file", "update.csv", CSV_UPDATE);
            assertThat(applyRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(applyRes.body()).get("itemCount").asInt()).isEqualTo(3);

            HttpResponse<String> invalidSeen = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/not-a-uuid"))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"SEEN\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(invalidSeen.statusCode()).isEqualTo(400);

            HttpResponse<String> unknownSeen = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + UUID.randomUUID()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"SEEN\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(unknownSeen.statusCode()).isEqualTo(404);

            HttpResponse<String> overflowItems = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId + "/items?page=100000000&size=40"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(overflowItems.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(overflowItems.body()).get("items")).isEmpty();

            HttpResponse<String> nullVisibility = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(nullVisibility.statusCode()).isEqualTo(400);

            HttpResponse<String> sharedRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"visibility\":\"PUBLIC\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(sharedRes.statusCode()).isEqualTo(200);
            String shareCode = MAPPER.readTree(sharedRes.body()).get("shareCode").asText();
            assertThat(shareCode).hasSize(24);

            HttpResponse<String> subRes = subscriberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/subscribe"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"shareCode\":\"" + shareCode + "\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(subRes.statusCode()).isEqualTo(204);

            HttpResponse<String> subListWhileShared = subscriberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/library")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(MAPPER.readTree(subListWhileShared.body()).get("subscribed")).hasSize(1);

            HttpResponse<String> privateRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"visibility\":\"PRIVATE\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(privateRes.statusCode()).isEqualTo(200);

            HttpResponse<String> subListWhilePrivate = subscriberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/library")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(MAPPER.readTree(subListWhilePrivate.body()).get("subscribed")).isEmpty();

            HttpResponse<String> subExportWhilePrivate = subscriberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/export")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(MAPPER.readTree(subExportWhilePrivate.body()).get("subscribedWatchlists")).isEmpty();

            HttpResponse<String> subItemsWhilePrivate = subscriberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(subItemsWhilePrivate.statusCode()).isEqualTo(403);

            ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"visibility\":\"PUBLIC\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            HttpResponse<String> subListRestored = subscriberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/library")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(MAPPER.readTree(subListRestored.body()).get("subscribed")).hasSize(1);

            HttpResponse<String> deleteRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId)).DELETE().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(deleteRes.statusCode()).isEqualTo(204);
        } finally {
            app.stop();
        }
    }

    @Test
    void allowsGuestAccessToOfficialPublicWatchlistsAndEnforcesAuthOnPrivateRoutes() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.systemUTC();
        OpenCsvWatchlistParser csvParser = new OpenCsvWatchlistParser();
        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", clock, Duration.ofHours(1));
        GetUserDetailsUseCase getDetails = new GetUserDetailsUseCase(userRepo, mediaRepo);
        AuthRequestContext authContext = new AuthRequestContext(
                new AuthenticateTokenUseCase(tokenPort, userRepo), false);

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        SecurityHeaders.register(app);
        new AuthController(
                new RegisterUserUseCase(userRepo, hasher, tokenPort, noopTx, clock),
                new LoginUserUseCase(userRepo, hasher, tokenPort),
                new LogoutUserUseCase(userRepo),
                new ChangePasswordUseCase(userRepo, hasher, tokenPort, noopTx),
                getDetails,
                authContext
        ).registerRoutes(app);
        TestFixtures.userController(
                new ExportUserDataUseCase(userRepo, wlRepo, subRepo, mediaRepo, clock),
                null,
                null,
                new UpdateQueryFlavorUseCase(userRepo, noopTx),
                new DeleteUserUseCase(userRepo, wlRepo, subRepo, noopTx),
                new MarkMediaSeenUseCase(userRepo, mediaRepo, noopTx, clock),
                new UnmarkMediaSeenUseCase(userRepo, noopTx),
                null,
                null,
                null,
                null,
                authContext,
                clock
        ).registerRoutes(app);
        new WatchlistCrudController(
                TestFixtures.importWatchlist(wlRepo, mediaRepo, csvParser, noopTx, clock),
                new PreviewWatchlistUpdateUseCase(wlRepo, mediaRepo, csvParser),
                TestFixtures.updateWatchlist(wlRepo, mediaRepo, userRepo, csvParser, noopTx, clock),
                new DeleteWatchlistUseCase(wlRepo, subRepo, noopTx),
                authContext,
                SecuritySettings.DEFAULT_MAX_UPLOAD_BYTES
        ).registerRoutes(app);
        new WatchlistSharingController(
                new SubscribeWatchlistUseCase(wlRepo, subRepo),
                new UnsubscribeWatchlistUseCase(subRepo),
                authContext
        ).registerRoutes(app);
        new MetadataController(
                new GetFilterMetadataUseCase(mediaRepo),
                null
        ).registerRoutes(app);
        GetWatchlistItemsUseCase getWatchlistItems = TestFixtures.getWatchlistItems(
                wlRepo, subRepo, mediaRepo, userRepo);
        new WatchlistBrowseController(
                new ListPublicWatchlistsUseCase(wlRepo, userRepo),
                getWatchlistItems,
                new ExportWatchlistCsvUseCase(getWatchlistItems, new OpenCsvWatchlistWriter(clock)),
                authContext
        ).registerRoutes(app);
        RenameWatchlistUseCase renameWatchlist = new RenameWatchlistUseCase(
                wlRepo, pinRepo, tagRepo, userRepo, noopTx, clock);
        ChangeWatchlistVisibilityUseCase changeVisibility = new ChangeWatchlistVisibilityUseCase(
                wlRepo, noopTx, clock);
        SetWatchlistTagsUseCase setTags = new SetWatchlistTagsUseCase(wlRepo, tagRepo, noopTx);
        com.imdbselector.application.port.out.PublicWatchlistSearchPort emptySearchPort =
                (query, viewerId) -> new com.imdbselector.application.port.out.PublicWatchlistSearchPort.PublicWatchlistSearchPage(
                        List.of(), List.of(), false);
        new WatchlistLibraryController(
                new GetWatchlistLibraryUseCase(wlRepo, subRepo, pinRepo, tagRepo, virtualPort, userRepo),
                new com.imdbselector.application.usecase.watchlist.SearchPublicWatchlistsUseCase(emptySearchPort),
                new com.imdbselector.application.usecase.watchlist.GetPublicTagTreeUseCase(emptySearchPort),
                new com.imdbselector.application.usecase.watchlist.ToggleWatchlistLikeUseCase(
                        wlRepo, new com.imdbselector.testdoubles.InMemoryWatchlistLikeRepository(), noopTx, clock),
                new UpdateWatchlistMetadataUseCase(
                        wlRepo, pinRepo, tagRepo, userRepo, renameWatchlist, changeVisibility, setTags, noopTx),
                new RestoreWatchlistUseCase(wlRepo, pinRepo, tagRepo, userRepo, noopTx, clock),
                new CloneWatchlistUseCase(wlRepo, subRepo, virtualPort, userRepo, noopTx, clock),
                new PinWatchlistUseCase(wlRepo, subRepo, pinRepo, noopTx, clock),
                setTags,
                authContext
        ).registerRoutes(app);

        List<MediaItem> parsed = csvParser.parseEntries(
                new ByteArrayInputStream(CSV_WITH_BOM.getBytes(StandardCharsets.UTF_8)))
                .validEntries().stream()
                .map(com.imdbselector.application.port.out.CsvWatchlistParserPort.CsvWatchlistEntry::seedItem)
                .filter(java.util.Objects::nonNull)
                .toList();
        mediaRepo.upsertAuthoritative(parsed);

        User curator = userRepo.save(User.create("AndRolling"));
        Watchlist officialList = wlRepo.save(Watchlist.createOfficial(
                curator.id(),
                "Official Starter",
                parsed.stream().map(MediaItem::id).toList(),
                clock.instant()));

        app.start(0);
        try {
            String base = "http://localhost:" + app.port();
            HttpClient guestClient = HttpClient.newHttpClient();
            HttpClient memberClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            register(memberClient, base, "MemberOne", "password123");

            HttpResponse<String> importUserPublic = sendMultipart(
                    memberClient, "POST", base + "/api/watchlists/import",
                    Map.of("name", "Community Picks"), "file", "picks.csv", CSV_WITH_BOM);
            assertThat(importUserPublic.statusCode()).isEqualTo(201);
            String userPublicId = MAPPER.readTree(importUserPublic.body()).get("id").asText();
            HttpResponse<String> makePublic = memberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + userPublicId))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"visibility\":\"PUBLIC\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(makePublic.statusCode()).isEqualTo(200);

            HttpResponse<String> importUserPrivate = sendMultipart(
                    memberClient, "POST", base + "/api/watchlists/import",
                    Map.of("name", "Secret List"), "file", "secret.csv", CSV_WITH_BOM);
            String privateId = MAPPER.readTree(importUserPrivate.body()).get("id").asText();

            HttpResponse<String> importUserShared = sendMultipart(
                    memberClient, "POST", base + "/api/watchlists/import",
                    Map.of("name", "Shared List"), "file", "shared.csv", CSV_WITH_BOM);
            String sharedId = MAPPER.readTree(importUserShared.body()).get("id").asText();
            memberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + sharedId))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"visibility\":\"FRIENDS\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());

            HttpResponse<String> guestPublic = guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/public")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestPublic.statusCode()).isEqualTo(200);
            JsonNode guestList = MAPPER.readTree(guestPublic.body());
            assertThat(guestList).hasSize(1);
            assertThat(guestList.get(0).get("id").asText()).isEqualTo(officialList.id().value().toString());
            assertThat(guestList.get(0).get("official").asBoolean()).isTrue();
            assertThat(guestList.get(0).get("ownerName").asText()).isEqualTo("AndRolling");

            HttpResponse<String> guestOfficialFalseIgnored = guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/public?official=false")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestOfficialFalseIgnored.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(guestOfficialFalseIgnored.body())).hasSize(1);

            HttpResponse<String> memberPublic = memberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/public")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(memberPublic.statusCode()).isEqualTo(200);
            JsonNode memberAll = MAPPER.readTree(memberPublic.body());
            assertThat(memberAll).hasSize(2);
            assertThat(memberAll)
                    .anySatisfy(node -> {
                        assertThat(node.get("name").asText()).isEqualTo("Official Starter");
                        assertThat(node.get("official").asBoolean()).isTrue();
                    })
                    .anySatisfy(node -> {
                        assertThat(node.get("name").asText()).isEqualTo("Community Picks");
                        assertThat(node.get("official").asBoolean()).isFalse();
                    });

            HttpResponse<String> memberOfficialOnly = memberClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/public?official=true")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(memberOfficialOnly.statusCode()).isEqualTo(200);
            JsonNode memberFiltered = MAPPER.readTree(memberOfficialOnly.body());
            assertThat(memberFiltered).hasSize(1);
            assertThat(memberFiltered.get(0).get("official").asBoolean()).isTrue();

            HttpResponse<String> guestOfficialItems = guestClient.send(
                    HttpRequest.newBuilder(URI.create(
                            base + "/api/watchlists/" + officialList.id().value() + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestOfficialItems.statusCode()).isEqualTo(200);
            JsonNode itemsJson = MAPPER.readTree(guestOfficialItems.body());
            assertThat(itemsJson.get("totalItems").asInt()).isEqualTo(2);
            assertThat(itemsJson.get("items")).allSatisfy(item -> assertThat(item.get("seen").asBoolean()).isFalse());

            HttpResponse<String> guestCommunityPublicItems = guestClient.send(
                    HttpRequest.newBuilder(URI.create(
                            base + "/api/watchlists/" + userPublicId + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestCommunityPublicItems.statusCode()).isEqualTo(200);

            HttpResponse<String> guestPrivateItems = guestClient.send(
                    HttpRequest.newBuilder(URI.create(
                            base + "/api/watchlists/" + privateId + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestPrivateItems.statusCode()).isEqualTo(403);

            HttpResponse<String> guestSharedItems = guestClient.send(
                    HttpRequest.newBuilder(URI.create(
                            base + "/api/watchlists/" + sharedId + "/items")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestSharedItems.statusCode()).isEqualTo(403);

            assertThat(guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/library")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
            assertThat(guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/me")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
            assertThat(guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + UUID.randomUUID()))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"SEEN\"}")).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
            assertThat(guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + officialList.id().value()))
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
            assertThat(guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/subscribe"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"shareCode\":\"abc\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        } finally {
            app.stop();
        }
    }

    @Test
    void exportsFilteredAndSortedWatchlistCsvWithAuthAndVisibilityChecks() throws Exception {
        InMemoryUserRepository userRepo = new InMemoryUserRepository();
        InMemoryMediaItemRepository mediaRepo = new InMemoryMediaItemRepository();
        InMemoryWatchlistRepository wlRepo = new InMemoryWatchlistRepository();
        InMemoryWatchlistSubscriptionRepository subRepo = new InMemoryWatchlistSubscriptionRepository();
        InMemoryWatchlistPinRepository pinRepo = new InMemoryWatchlistPinRepository();
        InMemoryWatchlistTagRepository tagRepo = new InMemoryWatchlistTagRepository();
        InMemoryVirtualWatchlistReadPort virtualPort = new InMemoryVirtualWatchlistReadPort();
        NoopTransactionPort noopTx = new NoopTransactionPort();
        Clock clock = Clock.systemUTC();
        OpenCsvWatchlistParser csvParser = new OpenCsvWatchlistParser();
        BcryptPasswordHasher hasher = new BcryptPasswordHasher();
        JwtTokenAdapter tokenPort = new JwtTokenAdapter(
                "test-secret-at-least-32-chars-long!", clock, Duration.ofHours(1));
        GetUserDetailsUseCase getDetails = new GetUserDetailsUseCase(userRepo, mediaRepo);
        AuthRequestContext authContext = new AuthRequestContext(
                new AuthenticateTokenUseCase(tokenPort, userRepo), false);

        Javalin app = Javalin.create(cfg -> cfg.http.defaultContentType = "application/json");
        HttpObservability.register(app);
        SecurityHeaders.register(app);
        new AuthController(
                new RegisterUserUseCase(userRepo, hasher, tokenPort, noopTx, clock),
                new LoginUserUseCase(userRepo, hasher, tokenPort),
                new LogoutUserUseCase(userRepo),
                new ChangePasswordUseCase(userRepo, hasher, tokenPort, noopTx),
                getDetails,
                authContext
        ).registerRoutes(app);
        TestFixtures.userController(
                new ExportUserDataUseCase(userRepo, wlRepo, subRepo, mediaRepo, clock),
                null,
                null,
                new UpdateQueryFlavorUseCase(userRepo, noopTx),
                new DeleteUserUseCase(userRepo, wlRepo, subRepo, noopTx),
                new MarkMediaSeenUseCase(userRepo, mediaRepo, noopTx, clock),
                new UnmarkMediaSeenUseCase(userRepo, noopTx),
                null,
                null,
                null,
                null,
                authContext,
                clock
        ).registerRoutes(app);
        new WatchlistCrudController(
                TestFixtures.importWatchlist(wlRepo, mediaRepo, csvParser, noopTx, clock),
                new PreviewWatchlistUpdateUseCase(wlRepo, mediaRepo, csvParser),
                TestFixtures.updateWatchlist(wlRepo, mediaRepo, userRepo, csvParser, noopTx, clock),
                new DeleteWatchlistUseCase(wlRepo, subRepo, noopTx),
                authContext,
                SecuritySettings.DEFAULT_MAX_UPLOAD_BYTES
        ).registerRoutes(app);
        GetWatchlistItemsUseCase getWatchlistItems = TestFixtures.getWatchlistItems(
                wlRepo, subRepo, mediaRepo, userRepo);
        new WatchlistBrowseController(
                new ListPublicWatchlistsUseCase(wlRepo, userRepo),
                getWatchlistItems,
                new ExportWatchlistCsvUseCase(getWatchlistItems, new OpenCsvWatchlistWriter(clock)),
                authContext
        ).registerRoutes(app);

        String exportCsvInput = """
                Const,Title,URL,Title Type,IMDb Rating,Runtime (mins),Year,Genres,Num Votes,Directors
                tt0111161,The Shawshank Redemption,https://www.imdb.com/title/tt0111161/,Movie,9.3,142,1994,Drama,2800000,Frank Darabont
                tt0068646,The Godfather,https://www.imdb.com/title/tt0068646/,Movie,9.2,175,1972,"Crime, Drama",1900000,Francis Ford Coppola
                tt0468569,The Dark Knight,https://www.imdb.com/title/tt0468569/,Movie,9.0,152,2008,"Action, Crime",2700000,Christopher Nolan
                """;

        app.start(0);
        try {
            String base = "http://localhost:" + app.port();
            HttpClient guestClient = HttpClient.newHttpClient();
            HttpClient ownerClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            HttpClient otherClient = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

            register(ownerClient, base, "ExportOwner", "password123");
            register(otherClient, base, "OtherUser", "password123");

            HttpResponse<String> importRes = sendMultipart(
                    ownerClient, "POST", base + "/api/watchlists/import",
                    Map.of("name", "Export Test List"), "file", "export.csv", exportCsvInput);
            assertThat(importRes.statusCode()).isEqualTo(201);
            String watchlistId = MAPPER.readTree(importRes.body()).get("id").asText();

            HttpResponse<String> initialItemsRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId + "/items"))
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(initialItemsRes.statusCode()).isEqualTo(200);
            String shawshankId = null;
            for (JsonNode entry : MAPPER.readTree(initialItemsRes.body()).get("items")) {
                if ("tt0111161".equals(entry.get("item").get("imdbId").asText())) {
                    shawshankId = entry.get("item").get("id").asText();
                    break;
                }
            }
            assertThat(shawshankId).isNotNull();

            HttpResponse<String> markSeenRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/users/me/watch-status/" + shawshankId))
                            .header("Content-Type", "application/json")
                            .PUT(HttpRequest.BodyPublishers.ofString("{\"status\":\"SEEN\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(markSeenRes.statusCode()).isEqualTo(200);

            HttpResponse<String> guestExport = guestClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId + "/export"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(guestExport.statusCode()).isEqualTo(401);

            HttpResponse<String> nonOwnerExport = otherClient.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/watchlists/" + watchlistId + "/export"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(nonOwnerExport.statusCode()).isEqualTo(403);

            String query = "genres=Crime&excludeSeen=true&sortBy=YEAR&sortDir=DESC";
            HttpResponse<String> itemsRes = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(
                            base + "/api/watchlists/" + watchlistId + "/items?" + query))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(itemsRes.statusCode()).isEqualTo(200);
            JsonNode expectedItems = MAPPER.readTree(itemsRes.body()).get("items");
            assertThat(expectedItems).hasSize(2);

            HttpResponse<byte[]> ownerExport = ownerClient.send(
                    HttpRequest.newBuilder(URI.create(
                            base + "/api/watchlists/" + watchlistId + "/export?" + query))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertThat(ownerExport.statusCode()).isEqualTo(200);
            assertThat(ownerExport.headers().firstValue("Content-Type"))
                    .hasValueSatisfying(ct -> assertThat(ct).startsWith("text/csv"));
            assertThat(ownerExport.headers().firstValue("Cache-Control")).hasValue("no-store");
            assertThat(ownerExport.headers().firstValue("Content-Disposition"))
                    .hasValueSatisfying(cd -> assertThat(cd).matches(
                            "^attachment; filename=\"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.csv\"$"));

            try (CSVReader csvReader = new CSVReader(new InputStreamReader(
                    new ByteArrayInputStream(ownerExport.body()), StandardCharsets.UTF_8))) {
                List<String[]> rows = csvReader.readAll();
                assertThat(rows).hasSize(3);
                assertThat(rows.get(0)).containsExactly(
                        "IMDb ID", "TMDB ID", "Title Type", "Title", "Year",
                        "Watch Status", "Your Rating", "Last Watched");
                assertThat(rows.get(1)[0]).isEqualTo(expectedItems.get(0).get("item").get("imdbId").asText());
                assertThat(rows.get(1)[3]).isEqualTo("The Dark Knight");
                assertThat(rows.get(2)[0]).isEqualTo(expectedItems.get(1).get("item").get("imdbId").asText());
                assertThat(rows.get(2)[3]).isEqualTo("The Godfather");
            }
        } finally {
            app.stop();
        }
    }

    private static void register(HttpClient client, String base, String username, String password) throws Exception {
        HttpResponse<String> res = client.send(
                HttpRequest.newBuilder(URI.create(base + "/api/auth/register"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(201);
    }

    private static HttpResponse<String> sendMultipart(
            HttpClient client,
            String method,
            String url,
            Map<String, String> fields,
            String fileField,
            String fileName,
            String fileContent
    ) throws Exception {
        String boundary = "----ImdbSelectorBoundary7MA4YWxkTrZu0gW";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Map<String, String> ordered = new LinkedHashMap<>(fields);
        for (Map.Entry<String, String> entry : ordered.entrySet()) {
            String part = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"" + entry.getKey() + "\"\r\n\r\n"
                    + entry.getValue() + "\r\n";
            out.write(part.getBytes(StandardCharsets.UTF_8));
        }
        String fileHeader = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + fileField + "\"; filename=\"" + fileName + "\"\r\n"
                + "Content-Type: text/csv\r\n\r\n";
        out.write(fileHeader.getBytes(StandardCharsets.UTF_8));
        out.write(fileContent.getBytes(StandardCharsets.UTF_8));
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .method(method, HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }
}
