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
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LiveLinkedWatchlistIntegrationTest extends PostgresTestBase {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void fullF42LiveWatchlistCrossListPredicatesFailClosedAndCleanupFlowAgainstPostgres() throws Exception {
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
        MediaItem blade = TestFixtures.movie("tt0083658", "Blade Runner", "Ridley Scott", Genre.SCI_FI);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, Clock.systemUTC());
        mediaRepo.upsertAuthoritative(List.of(matrix, dune, blade));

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

            JsonNode aliceReg = register(alice, base, "AliceF42", "password123");
            JsonNode bobReg = register(bob, base, "BobF42", "password123");
            String aliceId = aliceReg.get("user").get("id").asText();
            String bobId = bobReg.get("user").get("id").asText();

            String bobCode = MAPPER.readTree(get(bob, base + "/api/friends").body()).get("friendCode").asText();
            assertThat(postJson(alice, base + "/api/friends/requests",
                    "{\"identifier\":\"" + bobCode + "\"}").statusCode()).isEqualTo(201);
            assertThat(postJson(bob, base + "/api/friends/requests/" + aliceId + "/accept", "{}")
                    .statusCode()).isEqualTo(200);

            String aliceA = createList(alice, base, "Alice Core");
            String bobFriends = createList(bob, base, "Bob Friends");
            String bobPrivate = createList(bob, base, "Bob Top Secret");

            assertThat(postJson(alice, base + "/api/watchlists/" + aliceA + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(postJson(alice, base + "/api/watchlists/" + aliceA + "/items",
                    "{\"mediaId\":\"" + dune.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(postJson(bob, base + "/api/watchlists/" + bobFriends + "/items",
                    "{\"mediaId\":\"" + dune.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(postJson(bob, base + "/api/watchlists/" + bobFriends + "/items",
                    "{\"mediaId\":\"" + blade.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(postJson(bob, base + "/api/watchlists/" + bobPrivate + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(patchJson(bob, base + "/api/watchlists/" + bobFriends,
                    "{\"visibility\":\"FRIENDS\"}").statusCode()).isEqualTo(200);

            HttpResponse<String> createUnionRes = postJson(alice, base + "/api/watchlists/live",
                    "{\"name\":\"Shared Union\",\"operator\":\"UNION\",\"sources\":[\"" + aliceA + "\",\"" + bobFriends + "\"]}");
            assertThat(createUnionRes.statusCode()).isEqualTo(201);
            assertThat(createUnionRes.headers().firstValue("Cache-Control")).contains("no-store");
            JsonNode unionNode = MAPPER.readTree(createUnionRes.body());
            String liveUnionId = unionNode.get("id").asText();
            assertThat(unionNode.get("liveLinked").asBoolean()).isTrue();
            assertThat(unionNode.get("liveOperator").asText()).isEqualTo("UNION");
            assertThat(unionNode.get("itemCount").asInt()).isEqualTo(3);

            HttpResponse<String> createIntersectRes = postJson(alice, base + "/api/watchlists/live",
                    "{\"name\":\"Shared Common\",\"operator\":\"INTERSECTION\",\"sources\":[\"" + aliceA + "\",\"" + bobFriends + "\"]}");
            assertThat(createIntersectRes.statusCode()).isEqualTo(201);
            String liveIntersectId = MAPPER.readTree(createIntersectRes.body()).get("id").asText();

            HttpResponse<String> intersectItems = get(alice, base + "/api/watchlists/" + liveIntersectId + "/items");
            assertThat(intersectItems.statusCode()).isEqualTo(200);
            JsonNode intersectBody = MAPPER.readTree(intersectItems.body());
            assertThat(intersectBody.get("totalItems").asInt()).isEqualTo(1);
            assertThat(intersectBody.get("unavailableSourceCount").asInt()).isEqualTo(0);

            assertThat(postJson(alice, base + "/api/watchlists/" + liveIntersectId + "/select", "{}").statusCode())
                    .isEqualTo(200);

            assertThat(postJson(bob, base + "/api/watchlists/" + bobFriends + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);
            JsonNode afterDynamicAdd = MAPPER.readTree(
                    get(alice, base + "/api/watchlists/" + liveIntersectId + "/items").body());
            assertThat(afterDynamicAdd.get("totalItems").asInt()).isEqualTo(2);

            assertThat(postJson(alice, base + "/api/watchlists/" + liveUnionId + "/items",
                    "{\"mediaId\":\"" + blade.id().value() + "\"}").statusCode()).isEqualTo(403);
            assertThat(postJson(alice, base + "/api/watchlists/" + liveUnionId + "/direct-shares",
                    "{\"friendUserId\":\"" + bobId + "\",\"role\":\"EDITOR\"}").statusCode()).isEqualTo(403);
            assertThat(postJson(alice, base + "/api/watchlists/" + liveUnionId + "/direct-shares",
                    "{\"friendUserId\":\"" + bobId + "\",\"role\":\"VIEWER\"}").statusCode()).isEqualTo(204);
            assertThat(postJson(alice, base + "/api/watchlists/live",
                    "{\"name\":\"Nested\",\"operator\":\"UNION\",\"sources\":[\"" + liveUnionId + "\",\"" + aliceA + "\"]}")
                    .statusCode()).isEqualTo(400);
            assertThat(postJson(alice, base + "/api/watchlists/" + liveUnionId + "/room/suggestions",
                    "{\"mediaId\":\"" + blade.id().value() + "\"}").statusCode()).isEqualTo(403);

            assertThat(postJson(alice, base + "/api/watchlists/live",
                    "{\"name\":\"Public Virtual Forbidden\",\"operator\":\"DIFFERENCE\",\"sources\":[\"" + aliceA + "\",\"virtual:SEEN\"],\"visibility\":\"PUBLIC\"}")
                    .statusCode()).isEqualTo(403);

            HttpResponse<String> virtualLiveRes = postJson(alice, base + "/api/watchlists/live",
                    "{\"name\":\"Unseen Core\",\"operator\":\"DIFFERENCE\",\"sources\":[\"" + aliceA + "\",\"virtual:SEEN\"]}");
            assertThat(virtualLiveRes.statusCode()).isEqualTo(201);
            JsonNode virtualLiveNode = MAPPER.readTree(virtualLiveRes.body());
            String virtualLiveId = virtualLiveNode.get("id").asText();
            assertThat(virtualLiveNode.get("visibility").asText()).isEqualTo("PRIVATE");
            assertThat(patchJson(alice, base + "/api/watchlists/" + virtualLiveId,
                    "{\"visibility\":\"PUBLIC\"}").statusCode()).isEqualTo(403);

            String encodedPrivateQuery = URLEncoder.encode("list:\"Bob Top Secret\"", StandardCharsets.UTF_8);
            HttpResponse<String> probePrivateRes = get(alice,
                    base + "/api/watchlists/" + aliceA + "/items?query=" + encodedPrivateQuery);
            assertThat(probePrivateRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(probePrivateRes.body()).get("totalItems").asInt()).isEqualTo(0);

            String encodedFriendsQuery = URLEncoder.encode("list:\"Bob Friends\" AND -list:\"Bob Top Secret\"",
                    StandardCharsets.UTF_8);
            HttpResponse<String> crossListRes = get(alice,
                    base + "/api/watchlists/" + aliceA + "/items?query=" + encodedFriendsQuery);
            assertThat(crossListRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(crossListRes.body()).get("totalItems").asInt()).isEqualTo(2);

            HttpResponse<String> facetRes = get(alice,
                    base + "/api/watchlists/" + liveUnionId + "/items?includeLists=" + bobFriends + "&excludeLists=" + aliceA);
            assertThat(facetRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(facetRes.body()).get("totalItems").asInt()).isEqualTo(1);

            assertThat(patchJson(bob, base + "/api/watchlists/" + bobFriends,
                    "{\"visibility\":\"PRIVATE\"}").statusCode()).isEqualTo(200);

            JsonNode degradedIntersect = MAPPER.readTree(
                    get(alice, base + "/api/watchlists/" + liveIntersectId + "/items").body());
            assertThat(degradedIntersect.get("totalItems").asInt()).isEqualTo(0);
            assertThat(degradedIntersect.get("unavailableSourceCount").asInt()).isEqualTo(1);

            JsonNode degradedUnion = MAPPER.readTree(
                    get(alice, base + "/api/watchlists/" + liveUnionId + "/items").body());
            assertThat(degradedUnion.get("totalItems").asInt()).isEqualTo(2);
            assertThat(degradedUnion.get("unavailableSourceCount").asInt()).isEqualTo(1);

            HttpResponse<String> aliceLibrary = get(alice, base + "/api/watchlists/library");
            assertThat(aliceLibrary.body()).doesNotContain("Bob Friends");

            HttpResponse<String> updateLiveRes = patchJson(alice, base + "/api/watchlists/" + liveIntersectId + "/live",
                    "{\"operator\":\"DIFFERENCE\",\"sources\":[\"" + aliceA + "\",\"virtual:SEEN\"]}");
            assertThat(updateLiveRes.statusCode()).isEqualTo(200);
            assertThat(updateLiveRes.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(MAPPER.readTree(updateLiveRes.body()).get("liveOperator").asText()).isEqualTo("DIFFERENCE");

            assertThat(delete(bob, base + "/api/users/me").statusCode()).isEqualTo(204);
            JsonNode afterHardDelete = MAPPER.readTree(
                    get(alice, base + "/api/watchlists/" + liveUnionId + "/items").body());
            assertThat(afterHardDelete.get("totalItems").asInt()).isEqualTo(2);
            assertThat(afterHardDelete.get("unavailableSourceCount").asInt()).isEqualTo(1);
        }
    }

    private static HttpClient newClient() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private static JsonNode register(HttpClient client, String base, String username, String password) throws Exception {
        HttpResponse<String> res = postJson(client, base + "/api/auth/register",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
        assertThat(res.statusCode()).isEqualTo(201);
        return MAPPER.readTree(res.body());
    }

    private static String createList(HttpClient client, String base, String name) throws Exception {
        HttpResponse<String> res = postJson(client, base + "/api/watchlists", "{\"name\":\"" + name + "\"}");
        assertThat(res.statusCode()).isEqualTo(201);
        return MAPPER.readTree(res.body()).get("id").asText();
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postJson(HttpClient client, String url, String json) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> patchJson(HttpClient client, String url, String json) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .method("PATCH", HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> delete(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).DELETE().build(), HttpResponse.BodyHandlers.ofString());
    }
}
