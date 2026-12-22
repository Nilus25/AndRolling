package com.imdbselector.infrastructure.adapter.out.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.TagSlug;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PublicDiscoveryAndLikesIntegrationTest extends PostgresTestBase {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void fullF43KeysetPaginationLikesSortingTagTreeLiveHitsAndCleanupAgainstPostgres() throws Exception {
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

        JooqWatchlistTagRepository tagRepo = new JooqWatchlistTagRepository(dsl);
        tagRepo.upsertTag(TagSlug.of("horror"), "Horror", true);
        tagRepo.upsertTag(TagSlug.of("folk-horror"), "Folk Horror", false);
        tagRepo.upsertTag(TagSlug.of("secret-private-tag"), "Secret Private Tag", false);

        try (AppAssembler assembler = new AppAssembler(
                jdbcUrl(),
                dbUser(),
                dbPassword(),
                settings
        )) {
            assembler.javalin().start(0);
            String base = "http://localhost:" + assembler.javalin().port();

            HttpClient guest = newClient();
            HttpClient alice = newClient();
            HttpClient bob = newClient();
            HttpClient carol = newClient();

            register(alice, base, "AliceF43", "password123");
            register(bob, base, "BobF43", "password123");
            register(carol, base, "CarolF43", "password123");

            String listA = createList(alice, base, "Alpha Folk");
            String listB = createList(alice, base, "Beta Classics");
            String listC = createList(alice, base, "Gamma Late Night");
            String privateList = createList(alice, base, "Alice Private Secret");

            assertThat(postJson(alice, base + "/api/watchlists/" + listA + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);
            assertThat(postJson(alice, base + "/api/watchlists/" + listB + "/items",
                    "{\"mediaId\":\"" + dune.id().value() + "\"}").statusCode()).isEqualTo(200);

            assertThat(patchJson(alice, base + "/api/watchlists/" + listA,
                    "{\"visibility\":\"PUBLIC\",\"tagSlugs\":[\"horror\",\"folk-horror\"],"
                            + "\"tagLinks\":[{\"parentSlug\":\"horror\",\"childSlug\":\"folk-horror\"}]}")
                    .statusCode()).isEqualTo(200);
            assertThat(patchJson(alice, base + "/api/watchlists/" + listB,
                    "{\"visibility\":\"PUBLIC\",\"tagSlugs\":[\"horror\"]}")
                    .statusCode()).isEqualTo(200);
            assertThat(patchJson(alice, base + "/api/watchlists/" + listC,
                    "{\"visibility\":\"PUBLIC\"}")
                    .statusCode()).isEqualTo(200);
            assertThat(patchJson(alice, base + "/api/watchlists/" + privateList,
                    "{\"tagSlugs\":[\"secret-private-tag\"]}")
                    .statusCode()).isEqualTo(200);

            HttpResponse<String> liveCreate = postJson(alice, base + "/api/watchlists/live",
                    "{\"name\":\"Delta Live Union\",\"operator\":\"UNION\",\"sources\":[\"" + listA + "\",\"" + listB + "\"],\"visibility\":\"PUBLIC\"}");
            assertThat(liveCreate.statusCode()).isEqualTo(201);
            String liveId = MAPPER.readTree(liveCreate.body()).get("id").asText();

            HttpResponse<String> guestLikeDenied = postJson(guest, base + "/api/watchlists/" + listA + "/like", "{}");
            assertThat(guestLikeDenied.statusCode()).isEqualTo(401);

            HttpResponse<String> privateLikeDenied = postJson(bob, base + "/api/watchlists/" + privateList + "/like", "{}");
            assertThat(privateLikeDenied.statusCode()).isEqualTo(403);

            HttpResponse<String> bobLikeA = postJson(bob, base + "/api/watchlists/" + listA + "/like", "{}");
            assertThat(bobLikeA.statusCode()).isEqualTo(200);
            assertThat(bobLikeA.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(MAPPER.readTree(bobLikeA.body()).get("liked").asBoolean()).isTrue();
            assertThat(MAPPER.readTree(bobLikeA.body()).get("likeCount").asInt()).isEqualTo(1);

            HttpResponse<String> carolLikeA = postJson(carol, base + "/api/watchlists/" + listA + "/like", "{}");
            assertThat(carolLikeA.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(carolLikeA.body()).get("likeCount").asInt()).isEqualTo(2);

            HttpResponse<String> bobLikeB = postJson(bob, base + "/api/watchlists/" + listB + "/like", "{}");
            assertThat(bobLikeB.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(bobLikeB.body()).get("likeCount").asInt()).isEqualTo(1);

            assertThat(postJson(bob, base + "/api/watchlists/" + listC + "/subscribe", "{}").statusCode()).isEqualTo(204);
            assertThat(postJson(carol, base + "/api/watchlists/" + listC + "/subscribe", "{}").statusCode()).isEqualTo(204);

            HttpResponse<String> page1Res = get(bob, base + "/api/watchlists/public/search?sort=MOST_LIKED&limit=2");
            assertThat(page1Res.statusCode()).isEqualTo(200);
            assertThat(page1Res.headers().firstValue("Cache-Control")).contains("no-store");
            JsonNode page1 = MAPPER.readTree(page1Res.body());
            assertThat(page1.get("hasMore").asBoolean()).isTrue();
            String nextCursor = page1.get("nextCursor").asText();
            assertThat(nextCursor).isNotBlank();
            assertThat(page1.get("community").get(0).get("id").asText()).isEqualTo(listA);
            assertThat(page1.get("community").get(0).get("likeCount").asInt()).isEqualTo(2);
            assertThat(page1.get("community").get(0).get("likedByMe").asBoolean()).isTrue();

            List<String> paginatedIds = new ArrayList<>();
            for (JsonNode hit : page1.get("community")) {
                paginatedIds.add(hit.get("id").asText());
            }

            HttpResponse<String> page2Res = get(
                    bob,
                    base + "/api/watchlists/public/search?sort=MOST_LIKED&limit=2&cursor=" + encode(nextCursor)
            );
            assertThat(page2Res.statusCode()).isEqualTo(200);
            JsonNode page2 = MAPPER.readTree(page2Res.body());
            for (JsonNode hit : page2.get("community")) {
                paginatedIds.add(hit.get("id").asText());
                if (hit.get("id").asText().equals(liveId)) {
                    assertThat(hit.get("liveLinked").asBoolean()).isTrue();
                    assertThat(hit.get("liveOperator").asText()).isEqualTo("UNION");
                    assertThat(hit.get("itemCount").asInt()).isEqualTo(2);
                }
            }
            assertThat(paginatedIds).hasSize(4);
            assertThat(new HashSet<>(paginatedIds)).containsExactlyInAnyOrder(listA, listB, listC, liveId);

            HttpResponse<String> badCursorRes = get(guest, base + "/api/watchlists/public/search?sort=MOST_LIKED&cursor=tampered!!!");
            assertThat(badCursorRes.statusCode()).isEqualTo(400);

            HttpResponse<String> mismatchedCursorRes = get(
                    guest,
                    base + "/api/watchlists/public/search?sort=NEWEST&cursor=" + encode(nextCursor)
            );
            assertThat(mismatchedCursorRes.statusCode()).isEqualTo(400);

            HttpResponse<String> followedRes = get(guest, base + "/api/watchlists/public/search?sort=MOST_FOLLOWED&limit=10");
            assertThat(followedRes.statusCode()).isEqualTo(200);
            assertThat(followedRes.headers().firstValue("Cache-Control")).contains("public, max-age=60");
            JsonNode followedJson = MAPPER.readTree(followedRes.body());
            assertThat(followedJson.get("community").get(0).get("id").asText()).isEqualTo(listC);

            HttpResponse<String> treeRes = get(guest, base + "/api/watchlists/public/tag-tree");
            assertThat(treeRes.statusCode()).isEqualTo(200);
            assertThat(treeRes.headers().firstValue("Cache-Control")).contains("public, max-age=60");
            JsonNode treeNodes = MAPPER.readTree(treeRes.body());
            assertThat(treeNodes).hasSize(1);
            assertThat(treeNodes.get(0).get("slug").asText()).isEqualTo("horror");
            assertThat(treeNodes.get(0).get("watchlistCount").asInt()).isEqualTo(2);
            assertThat(treeNodes.get(0).get("children").get(0).get("slug").asText()).isEqualTo("folk-horror");
            assertThat(treeRes.body()).doesNotContain("secret-private-tag");

            HttpResponse<String> deleteCarol = delete(carol, base + "/api/users/me");
            assertThat(deleteCarol.statusCode()).isEqualTo(204);

            HttpResponse<String> afterDeleteRes = get(guest, base + "/api/watchlists/public/search?sort=MOST_LIKED&limit=10");
            assertThat(afterDeleteRes.statusCode()).isEqualTo(200);
            JsonNode afterDeleteCommunity = MAPPER.readTree(afterDeleteRes.body()).get("community");
            int listALikesAfterCarolDelete = -1;
            for (JsonNode hit : afterDeleteCommunity) {
                if (hit.get("id").asText().equals(listA)) {
                    listALikesAfterCarolDelete = hit.get("likeCount").asInt();
                }
            }
            assertThat(listALikesAfterCarolDelete).isEqualTo(1);
        }
    }

    private static HttpClient newClient() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private static JsonNode register(HttpClient client, String base, String username, String password) throws Exception {
        HttpResponse<String> res = postJson(
                client,
                base + "/api/auth/register",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"
        );
        assertThat(res.statusCode()).isEqualTo(201);
        return MAPPER.readTree(res.body());
    }

    private static String createList(HttpClient client, String base, String name) throws Exception {
        HttpResponse<String> res = postJson(client, base + "/api/watchlists", "{\"name\":\"" + name + "\"}");
        assertThat(res.statusCode()).isEqualTo(201);
        return MAPPER.readTree(res.body()).get("id").asText();
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static HttpResponse<String> postJson(HttpClient client, String url, String json) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static HttpResponse<String> patchJson(HttpClient client, String url, String json) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .method("PATCH", HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static HttpResponse<String> delete(HttpClient client, String url) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url)).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
