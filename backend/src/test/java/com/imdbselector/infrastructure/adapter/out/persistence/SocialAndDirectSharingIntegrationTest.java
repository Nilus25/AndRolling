package com.imdbselector.infrastructure.adapter.out.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.infrastructure.config.AppAssembler;
import com.imdbselector.infrastructure.config.SecuritySettings;
import com.imdbselector.testdoubles.TestFixtures;
import org.junit.jupiter.api.Test;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SocialAndDirectSharingIntegrationTest extends PostgresTestBase {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void fullFriendsDirectSharingCreatorReviewAndDeleteUserFlowAgainstPostgres() throws Exception {
        SecuritySettings settings = new SecuritySettings(
                false,
                "integration-test-jwt-secret-key-at-least-32-chars",
                "*",
                false,
                false,
                1_048_576L,
                false
        );

        MediaItem matrix = TestFixtures.movie("tt0133093", "The Matrix", "Wachowski", Genre.SCI_FI);
        MediaItem dune = TestFixtures.movie("tt1160419", "Dune", "Villeneuve", Genre.SCI_FI);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, Clock.systemUTC());
        mediaRepo.upsertAuthoritative(List.of(matrix, dune));

        try (AppAssembler assembler = new AppAssembler(
                jdbcUrl(),
                dbUser(),
                dbPassword(),
                settings
        )) {
            assembler.javalin().start(0);
            String base = "http://localhost:" + assembler.javalin().port();

            HttpClient alice = newClient();
            HttpClient bob = newClient();
            HttpClient guest = newClient();

            JsonNode aliceReg = register(alice, base, "AliceOne", "password123");
            JsonNode bobReg = register(bob, base, "BobTwo", "password123");
            String aliceId = aliceReg.get("user").get("id").asText();
            String bobId = bobReg.get("user").get("id").asText();

            HttpResponse<String> bobOverviewRes = get(bob, base + "/api/friends");
            assertThat(bobOverviewRes.statusCode()).isEqualTo(200);
            assertThat(bobOverviewRes.headers().firstValue("Cache-Control")).contains("no-store");
            String bobCode = MAPPER.readTree(bobOverviewRes.body()).get("friendCode").asText();
            assertThat(bobCode).matches("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}");

            HttpResponse<String> missingLookup = postJson(alice, base + "/api/friends/requests",
                    "{\"identifier\":\"nope-user\"}");
            assertThat(missingLookup.statusCode()).isEqualTo(404);

            HttpResponse<String> sendByCode = postJson(alice, base + "/api/friends/requests",
                    "{\"identifier\":\"" + bobCode + "\"}");
            assertThat(sendByCode.statusCode()).isEqualTo(201);
            assertThat(MAPPER.readTree(sendByCode.body()).get("status").asText()).isEqualTo("PENDING");

            HttpResponse<String> acceptRes = postJson(bob, base + "/api/friends/requests/" + aliceId + "/accept", "{}");
            assertThat(acceptRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(acceptRes.body()).get("username").asText()).isEqualTo("AliceOne");

            String privateListId = createList(alice, base, "Alice Secret");
            String friendsListId = createList(alice, base, "Alice Friends");
            String publicListId = createList(alice, base, "Alice Public");

            assertThat(postJson(alice, base + "/api/watchlists/" + privateListId + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(postJson(alice, base + "/api/watchlists/" + friendsListId + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(postJson(alice, base + "/api/watchlists/" + publicListId + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);

            assertThat(patchJson(alice, base + "/api/watchlists/" + friendsListId,
                    "{\"visibility\":\"FRIENDS\"}").statusCode()).isEqualTo(200);
            assertThat(patchJson(alice, base + "/api/watchlists/" + publicListId,
                    "{\"visibility\":\"PUBLIC\"}").statusCode()).isEqualTo(200);

            assertThat(postJson(alice, base + "/api/users/me/media/" + matrix.id().value() + "/reviews",
                    "{\"rating\":9.4,\"reviewText\":\"Masterpiece!\"}").statusCode()).isEqualTo(201);

            assertThat(postJson(alice, base + "/api/watchlists/" + privateListId + "/direct-shares",
                    "{\"friendUserId\":\"" + bobId + "\"}").statusCode()).isEqualTo(204);

            HttpResponse<String> directShareList = get(alice, base + "/api/watchlists/" + privateListId + "/direct-shares");
            assertThat(directShareList.statusCode()).isEqualTo(200);
            assertThat(directShareList.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(MAPPER.readTree(directShareList.body())).hasSize(1);

            HttpResponse<String> bobLibraryRes = get(bob, base + "/api/watchlists/library");
            assertThat(bobLibraryRes.statusCode()).isEqualTo(200);
            JsonNode sharedWithMe = MAPPER.readTree(bobLibraryRes.body()).get("sharedWithMe");
            assertThat(sharedWithMe).hasSize(2);

            assertThat(get(bob, base + "/api/watchlists/" + privateListId + "/items").statusCode()).isEqualTo(200);
            assertThat(get(bob, base + "/api/watchlists/" + friendsListId + "/items").statusCode()).isEqualTo(200);
            assertThat(putJson(bob, base + "/api/watchlists/" + privateListId + "/pin", "{}").statusCode()).isEqualTo(204);
            assertThat(putJson(bob, base + "/api/watchlists/" + friendsListId + "/pin", "{}").statusCode()).isEqualTo(204);
            assertThat(postJson(bob, base + "/api/watchlists/" + privateListId + "/select", "{}").statusCode()).isEqualTo(200);

            HttpResponse<String> bobCreatorReview = get(bob,
                    base + "/api/watchlists/" + privateListId + "/media/" + matrix.id().value() + "/creator-review");
            assertThat(bobCreatorReview.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(bobCreatorReview.body()).get("reviewText").asText()).isEqualTo("Masterpiece!");

            HttpResponse<String> guestPublicReview = get(guest,
                    base + "/api/watchlists/" + publicListId + "/media/" + matrix.id().value() + "/creator-review");
            assertThat(guestPublicReview.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(guestPublicReview.body()).get("creatorName").asText()).isEqualTo("AliceOne");

            HttpResponse<String> guestMissingTitleReview = get(guest,
                    base + "/api/watchlists/" + publicListId + "/media/" + dune.id().value() + "/creator-review");
            assertThat(guestMissingTitleReview.statusCode()).isEqualTo(404);

            HttpResponse<String> guestFriendsReview = get(guest,
                    base + "/api/watchlists/" + friendsListId + "/media/" + matrix.id().value() + "/creator-review");
            assertThat(guestFriendsReview.statusCode()).isEqualTo(403);

            assertThat(delete(alice, base + "/api/friends/" + bobId).statusCode()).isEqualTo(204);
            assertThat(get(bob, base + "/api/watchlists/" + privateListId + "/items").statusCode()).isEqualTo(403);
            assertThat(get(bob, base + "/api/watchlists/" + friendsListId + "/items").statusCode()).isEqualTo(403);
            assertThat(get(bob,
                    base + "/api/watchlists/" + privateListId + "/media/" + matrix.id().value() + "/creator-review")
                    .statusCode()).isEqualTo(403);

            assertThat(delete(alice, base + "/api/users/me").statusCode()).isEqualTo(204);
            assertThat(delete(bob, base + "/api/users/me").statusCode()).isEqualTo(204);
        }
    }

    @Test
    void collaborativeEditorRoleLifecycleAndFailClosedAgainstPostgres() throws Exception {
        SecuritySettings settings = new SecuritySettings(
                false,
                "integration-test-jwt-secret-key-at-least-32-chars",
                "*",
                false,
                false,
                1_048_576L,
                false
        );

        MediaItem matrix = TestFixtures.movie("tt0133093", "The Matrix", "Wachowski", Genre.SCI_FI);
        MediaItem dune = TestFixtures.movie("tt1160419", "Dune", "Villeneuve", Genre.SCI_FI);
        MediaItem darkKnight = TestFixtures.movie("tt0468569", "The Dark Knight", "Nolan", Genre.ACTION);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, Clock.systemUTC());
        mediaRepo.upsertAuthoritative(List.of(matrix, dune, darkKnight));

        try (AppAssembler assembler = new AppAssembler(
                jdbcUrl(),
                dbUser(),
                dbPassword(),
                settings
        )) {
            assembler.javalin().start(0);
            String base = "http://localhost:" + assembler.javalin().port();

            HttpClient alice = newClient();
            HttpClient bob = newClient();
            HttpClient carol = newClient();

            JsonNode aliceReg = register(alice, base, "EditorAlice", "password123");
            JsonNode bobReg = register(bob, base, "EditorBob", "password123");
            JsonNode carolReg = register(carol, base, "ViewerCarol", "password123");
            String aliceId = aliceReg.get("user").get("id").asText();
            String bobId = bobReg.get("user").get("id").asText();
            String carolId = carolReg.get("user").get("id").asText();

            assertThat(postJson(alice, base + "/api/friends/requests", "{\"identifier\":\"EditorBob\"}").statusCode())
                    .isEqualTo(201);
            assertThat(postJson(bob, base + "/api/friends/requests/" + aliceId + "/accept", "{}").statusCode())
                    .isEqualTo(200);
            assertThat(postJson(alice, base + "/api/friends/requests", "{\"identifier\":\"ViewerCarol\"}").statusCode())
                    .isEqualTo(201);
            assertThat(postJson(carol, base + "/api/friends/requests/" + aliceId + "/accept", "{}").statusCode())
                    .isEqualTo(200);

            String collabListId = createList(alice, base, "Friday Collab");
            String bobOwnListId = createList(bob, base, "Bob Queue");
            assertThat(postJson(bob, base + "/api/watchlists/" + bobOwnListId + "/items",
                    "{\"mediaId\":\"" + darkKnight.id().value() + "\"}").statusCode()).isEqualTo(200);

            assertThat(postJson(alice, base + "/api/watchlists/" + collabListId + "/direct-shares",
                    "{\"friendUserId\":\"" + bobId + "\",\"role\":\"EDITOR\"}").statusCode()).isEqualTo(204);
            assertThat(postJson(alice, base + "/api/watchlists/" + collabListId + "/direct-shares",
                    "{\"friendUserId\":\"" + carolId + "\",\"role\":\"VIEWER\"}").statusCode()).isEqualTo(204);

            HttpResponse<String> sharesRes = get(alice, base + "/api/watchlists/" + collabListId + "/direct-shares");
            assertThat(sharesRes.statusCode()).isEqualTo(200);
            JsonNode sharesJson = MAPPER.readTree(sharesRes.body());
            assertThat(sharesJson).hasSize(2);

            HttpResponse<String> bobAddRes = postJson(bob, base + "/api/watchlists/" + collabListId + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}");
            assertThat(bobAddRes.statusCode()).isEqualTo(200);
            assertThat(bobAddRes.headers().firstValue("Cache-Control")).contains("no-store");

            assertThat(postJson(carol, base + "/api/watchlists/" + collabListId + "/items",
                    "{\"mediaId\":\"" + dune.id().value() + "\"}").statusCode()).isEqualTo(403);

            HttpResponse<String> bobSyncRes = putJson(bob, base + "/api/media/" + dune.id().value() + "/watchlists",
                    "{\"watchlistIds\":[\"" + collabListId + "\"]}");
            assertThat(bobSyncRes.statusCode()).isEqualTo(200);
            assertThat(bobSyncRes.headers().firstValue("Cache-Control")).contains("no-store");

            HttpResponse<String> detailsAsBob = get(bob, base + "/api/media/" + dune.id().value() + "/details");
            assertThat(detailsAsBob.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(detailsAsBob.body()).get("userState").get("containingWatchlistIds").toString())
                    .contains(collabListId);

            HttpResponse<String> detailsAsCarol = get(carol, base + "/api/media/" + dune.id().value() + "/details");
            assertThat(detailsAsCarol.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(detailsAsCarol.body()).get("userState").get("containingWatchlistIds").toString())
                    .doesNotContain(collabListId);

            HttpResponse<String> mixerRes = postJson(bob, base + "/api/watchlists/operations/apply",
                    "{\"mode\":\"COPY\",\"sourceA\":\"" + bobOwnListId + "\",\"targetWatchlistId\":\"" + collabListId + "\"}");
            assertThat(mixerRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(mixerRes.body()).get("addedMediaIds")).hasSize(1);

            assertThat(delete(bob, base + "/api/watchlists/" + collabListId + "/items/" + darkKnight.id().value())
                    .statusCode()).isEqualTo(204);

            HttpResponse<String> suggestRes = postJson(carol,
                    base + "/api/watchlists/" + collabListId + "/room/suggestions",
                    "{\"mediaId\":\"" + darkKnight.id().value() + "\",\"note\":\"Fits great\"}");
            assertThat(suggestRes.statusCode()).isEqualTo(201);
            String suggestionId = MAPPER.readTree(suggestRes.body()).get("id").asText();

            HttpResponse<String> bobLibRes = get(bob, base + "/api/watchlists/library");
            assertThat(bobLibRes.statusCode()).isEqualTo(200);
            JsonNode bobShared = MAPPER.readTree(bobLibRes.body()).get("sharedWithMe").get(0);
            assertThat(bobShared.get("canEdit").asBoolean()).isTrue();
            assertThat(bobShared.get("directShareRole").asText()).isEqualTo("EDITOR");
            assertThat(bobShared.get("pendingSuggestionCount").asInt()).isEqualTo(1);

            HttpResponse<String> acceptRes = patchJson(bob,
                    base + "/api/watchlists/" + collabListId + "/room/suggestions/" + suggestionId,
                    "{\"action\":\"ACCEPT\"}");
            assertThat(acceptRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(acceptRes.body()).get("addedToWatchlist").asBoolean()).isTrue();

            assertThat(patchJson(bob, base + "/api/watchlists/" + collabListId, "{\"name\":\"Renamed\"}").statusCode())
                    .isEqualTo(403);
            assertThat(patchJson(bob, base + "/api/watchlists/" + collabListId + "/room/settings",
                    "{\"roomsEnabled\":false}").statusCode()).isEqualTo(403);
            assertThat(delete(bob, base + "/api/watchlists/" + collabListId).statusCode()).isEqualTo(403);

            assertThat(patchJson(alice, base + "/api/watchlists/" + collabListId + "/direct-shares/" + bobId,
                    "{\"role\":\"VIEWER\"}").statusCode()).isEqualTo(204);
            assertThat(delete(bob, base + "/api/watchlists/" + collabListId + "/items/" + matrix.id().value())
                    .statusCode()).isEqualTo(403);
            HttpResponse<String> detailsAfterDowngrade = get(bob, base + "/api/media/" + dune.id().value() + "/details");
            assertThat(MAPPER.readTree(detailsAfterDowngrade.body()).get("userState").get("containingWatchlistIds").toString())
                    .doesNotContain(collabListId);

            assertThat(patchJson(alice, base + "/api/watchlists/" + collabListId + "/direct-shares/" + bobId,
                    "{\"role\":\"EDITOR\"}").statusCode()).isEqualTo(204);
            assertThat(delete(alice, base + "/api/friends/" + bobId).statusCode()).isEqualTo(204);
            assertThat(postJson(bob, base + "/api/watchlists/" + collabListId + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(403);
        }
    }

    private static HttpClient newClient() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private static JsonNode register(HttpClient client, String base, String username, String password) throws Exception {
        HttpResponse<String> response = postJson(
                client,
                base + "/api/auth/register",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"
        );
        assertThat(response.statusCode()).isEqualTo(201);
        return MAPPER.readTree(response.body());
    }

    private static String createList(HttpClient client, String base, String name) throws Exception {
        HttpResponse<String> response = postJson(client, base + "/api/watchlists", "{\"name\":\"" + name + "\"}");
        assertThat(response.statusCode()).isEqualTo(201);
        return MAPPER.readTree(response.body()).get("id").asText();
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postJson(HttpClient client, String url, String body) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static HttpResponse<String> putJson(HttpClient client, String url, String body) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static HttpResponse<String> patchJson(HttpClient client, String url, String body) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .method("PATCH", HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static HttpResponse<String> delete(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).DELETE().build(), HttpResponse.BodyHandlers.ofString());
    }
}
