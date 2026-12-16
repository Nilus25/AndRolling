package com.imdbselector.infrastructure.adapter.out.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imdbselector.application.usecase.watchlist.PurgeDeletedWatchlistsUseCase;
import com.imdbselector.domain.model.MediaItem;
import com.imdbselector.domain.model.User;
import com.imdbselector.domain.model.Watchlist;
import com.imdbselector.domain.valueobject.Genre;
import com.imdbselector.domain.valueobject.UserId;
import com.imdbselector.domain.valueobject.UserRole;
import com.imdbselector.domain.valueobject.WatchlistId;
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
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WatchlistRoomIntegrationTest extends PostgresTestBase {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void fullWatchlistRoomAccessSuggestionsVotingCommentsAdminModerationAndCleanupAgainstPostgres() throws Exception {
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
        MediaItem arrival = TestFixtures.movie("tt2543164", "Arrival", "Villeneuve", Genre.SCI_FI);
        JooqMediaItemRepository mediaRepo = new JooqMediaItemRepository(dsl, Clock.systemUTC());
        mediaRepo.upsertAuthoritative(List.of(matrix, dune, arrival));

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
            HttpClient stranger = newClient();
            HttpClient admin = newClient();
            HttpClient guest = newClient();

            JsonNode aliceReg = register(alice, base, "RoomAlice", "password123");
            JsonNode bobReg = register(bob, base, "RoomBob", "password123");
            register(stranger, base, "RoomStranger", "password123");
            JsonNode adminReg = register(admin, base, "RoomAdmin", "password123");
            String aliceId = aliceReg.get("user").get("id").asText();
            String bobId = bobReg.get("user").get("id").asText();
            String adminId = adminReg.get("user").get("id").asText();

            JooqUserRepository userRepo = new JooqUserRepository(dsl, Clock.systemUTC());
            User adminUser = userRepo.findById(UserId.fromString(adminId)).orElseThrow();
            adminUser.changeRole(UserRole.ADMIN);
            userRepo.save(adminUser);

            assertThat(postJson(alice, base + "/api/friends/requests", "{\"identifier\":\"RoomBob\"}").statusCode())
                    .isEqualTo(201);
            assertThat(postJson(bob, base + "/api/friends/requests/" + aliceId + "/accept", "{}").statusCode())
                    .isEqualTo(200);

            String publicListId = createList(alice, base, "Alice Public Room");
            String friendsListId = createList(alice, base, "Alice Friends Room");
            String directPrivateListId = createList(alice, base, "Alice Shared Private");
            String unsharedPrivateListId = createList(alice, base, "Alice Secret Only");

            assertThat(patchJson(alice, base + "/api/watchlists/" + publicListId, "{\"visibility\":\"PUBLIC\"}").statusCode())
                    .isEqualTo(200);
            assertThat(patchJson(alice, base + "/api/watchlists/" + friendsListId, "{\"visibility\":\"FRIENDS\"}").statusCode())
                    .isEqualTo(200);
            assertThat(postJson(alice, base + "/api/watchlists/" + directPrivateListId + "/direct-shares",
                    "{\"friendUserId\":\"" + bobId + "\"}").statusCode()).isEqualTo(204);
            assertThat(postJson(alice, base + "/api/watchlists/" + publicListId + "/items",
                    "{\"mediaId\":\"" + matrix.id().value() + "\"}").statusCode()).isEqualTo(200);

            HttpResponse<String> guestPublicRoom = get(guest, base + "/api/watchlists/" + publicListId + "/room");
            assertThat(guestPublicRoom.statusCode()).isEqualTo(200);
            assertThat(guestPublicRoom.headers().firstValue("Cache-Control")).contains("no-store");
            assertThat(MAPPER.readTree(guestPublicRoom.body()).get("canContribute").asBoolean()).isFalse();

            assertThat(get(guest, base + "/api/watchlists/" + friendsListId + "/room").statusCode()).isEqualTo(403);
            assertThat(get(stranger, base + "/api/watchlists/" + friendsListId + "/room").statusCode()).isEqualTo(403);
            assertThat(get(stranger, base + "/api/watchlists/" + directPrivateListId + "/room").statusCode()).isEqualTo(403);
            assertThat(get(bob, base + "/api/watchlists/" + unsharedPrivateListId + "/room").statusCode()).isEqualTo(403);
            assertThat(get(bob, base + "/api/watchlists/" + friendsListId + "/room").statusCode()).isEqualTo(200);
            assertThat(get(bob, base + "/api/watchlists/" + directPrivateListId + "/room").statusCode()).isEqualTo(200);

            assertThat(postJson(bob, base + "/api/watchlists/" + publicListId + "/room/suggestions",
                    "{\"mediaId\":\"" + matrix.id().value() + "\",\"note\":\"Already here\"}").statusCode())
                    .isEqualTo(409);

            HttpResponse<String> bobSuggestRes = postJson(bob, base + "/api/watchlists/" + publicListId + "/room/suggestions",
                    "{\"mediaId\":\"" + dune.id().value() + "\",\"note\":\"Fits the sci-fi mood\"}");
            assertThat(bobSuggestRes.statusCode()).isEqualTo(201);
            String duneSuggestionId = MAPPER.readTree(bobSuggestRes.body()).get("id").asText();
            assertThat(MAPPER.readTree(bobSuggestRes.body()).get("voteCount").asInt()).isEqualTo(1);
            assertThat(MAPPER.readTree(bobSuggestRes.body()).get("viewerVoted").asBoolean()).isTrue();

            assertThat(postJson(stranger, base + "/api/watchlists/" + publicListId + "/room/suggestions",
                    "{\"mediaId\":\"" + dune.id().value() + "\"}").statusCode()).isEqualTo(409);

            HttpResponse<String> strangerSuggestRes = postJson(stranger, base + "/api/watchlists/" + publicListId + "/room/suggestions",
                    "{\"mediaId\":\"" + arrival.id().value() + "\",\"note\":\"Incredible linguistics\"}");
            assertThat(strangerSuggestRes.statusCode()).isEqualTo(201);
            String arrivalSuggestionId = MAPPER.readTree(strangerSuggestRes.body()).get("id").asText();

            HttpResponse<String> upvoteRes = postJson(alice,
                    base + "/api/watchlists/" + publicListId + "/room/suggestions/" + arrivalSuggestionId + "/vote", "{}");
            assertThat(upvoteRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(upvoteRes.body()).get("voted").asBoolean()).isTrue();
            assertThat(MAPPER.readTree(upvoteRes.body()).get("voteCount").asInt()).isEqualTo(2);

            HttpResponse<String> roomAfterVotes = get(alice, base + "/api/watchlists/" + publicListId + "/room");
            JsonNode suggestionsNode = MAPPER.readTree(roomAfterVotes.body()).get("suggestions");
            assertThat(suggestionsNode.get(0).get("id").asText()).isEqualTo(arrivalSuggestionId);
            assertThat(suggestionsNode.get(0).get("voteCount").asInt()).isEqualTo(2);

            HttpResponse<String> aliceLib = get(alice, base + "/api/watchlists/library");
            JsonNode mineLists = MAPPER.readTree(aliceLib.body()).get("mine");
            int pendingBadge = -1;
            for (JsonNode wl : mineLists) {
                if (publicListId.equals(wl.get("id").asText())) {
                    pendingBadge = wl.get("pendingSuggestionCount").asInt();
                }
            }
            assertThat(pendingBadge).isEqualTo(2);

            assertThat(patchJson(bob,
                    base + "/api/watchlists/" + publicListId + "/room/suggestions/" + arrivalSuggestionId,
                    "{\"action\":\"ACCEPT\"}").statusCode()).isEqualTo(403);

            HttpResponse<String> acceptRes = patchJson(alice,
                    base + "/api/watchlists/" + publicListId + "/room/suggestions/" + arrivalSuggestionId,
                    "{\"action\":\"ACCEPT\"}");
            assertThat(acceptRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(acceptRes.body()).get("addedToWatchlist").asBoolean()).isTrue();
            assertThat(MAPPER.readTree(acceptRes.body()).get("status").asText()).isEqualTo("ACCEPTED");

            HttpResponse<String> reopenRes = patchJson(alice,
                    base + "/api/watchlists/" + publicListId + "/room/suggestions/" + arrivalSuggestionId,
                    "{\"action\":\"REOPEN\",\"removeItemOnReopen\":true}");
            assertThat(reopenRes.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(reopenRes.body()).get("removedFromWatchlist").asBoolean()).isTrue();
            assertThat(MAPPER.readTree(reopenRes.body()).get("status").asText()).isEqualTo("PENDING");

            assertThat(delete(stranger,
                    base + "/api/watchlists/" + publicListId + "/room/suggestions/" + duneSuggestionId).statusCode())
                    .isEqualTo(403);
            assertThat(delete(stranger,
                    base + "/api/watchlists/" + publicListId + "/room/suggestions/" + arrivalSuggestionId).statusCode())
                    .isEqualTo(204);

            HttpResponse<String> bobCommentFriends = postJson(bob,
                    base + "/api/watchlists/" + friendsListId + "/room/comments",
                    "{\"body\":\"Love this friends list\"}");
            assertThat(bobCommentFriends.statusCode()).isEqualTo(201);
            String friendsCommentId = MAPPER.readTree(bobCommentFriends.body()).get("id").asText();

            HttpResponse<String> editedComment = patchJson(bob,
                    base + "/api/watchlists/" + friendsListId + "/room/comments/" + friendsCommentId,
                    "{\"body\":\"Love this friends list (edited)\"}");
            assertThat(editedComment.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(editedComment.body()).get("edited").asBoolean()).isTrue();

            assertThat(patchJson(alice,
                    base + "/api/watchlists/" + friendsListId + "/room/comments/" + friendsCommentId,
                    "{\"body\":\"Owner cannot edit author text\"}").statusCode()).isEqualTo(403);

            assertThat(patchJson(alice, base + "/api/watchlists/" + friendsListId + "/room/settings",
                    "{\"roomsEnabled\":false}").statusCode()).isEqualTo(200);
            assertThat(postJson(bob, base + "/api/watchlists/" + friendsListId + "/room/comments",
                    "{\"body\":\"Blocked when closed\"}").statusCode()).isEqualTo(403);
            assertThat(get(bob, base + "/api/watchlists/" + friendsListId + "/room").statusCode()).isEqualTo(200);

            assertThat(delete(alice, base + "/api/friends/" + bobId).statusCode()).isEqualTo(204);
            assertThat(get(bob, base + "/api/watchlists/" + friendsListId + "/room").statusCode()).isEqualTo(403);
            HttpResponse<String> aliceFriendsRoomAfterUnfriend = get(alice, base + "/api/watchlists/" + friendsListId + "/room");
            assertThat(aliceFriendsRoomAfterUnfriend.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(aliceFriendsRoomAfterUnfriend.body()).get("comments")).hasSize(1);
            assertThat(delete(alice,
                    base + "/api/watchlists/" + friendsListId + "/room/comments/" + friendsCommentId).statusCode())
                    .isEqualTo(204);

            JooqWatchlistRepository watchlistRepo = new JooqWatchlistRepository(dsl);
            Watchlist official = Watchlist.createOfficial(UserId.fromString(adminId), "Official Picks", List.of(matrix.id()), Instant.now());
            watchlistRepo.save(official);
            String officialId = official.id().value().toString();

            HttpResponse<String> officialSuggest = postJson(bob,
                    base + "/api/watchlists/" + officialId + "/room/suggestions",
                    "{\"mediaId\":\"" + dune.id().value() + "\",\"note\":\"Official worthy\"}");
            assertThat(officialSuggest.statusCode()).isEqualTo(201);
            String officialSuggestionId = MAPPER.readTree(officialSuggest.body()).get("id").asText();

            HttpResponse<String> officialComment = postJson(bob,
                    base + "/api/watchlists/" + officialId + "/room/comments",
                    "{\"body\":\"Great official curation\"}");
            assertThat(officialComment.statusCode()).isEqualTo(201);
            String officialCommentId = MAPPER.readTree(officialComment.body()).get("id").asText();

            assertThat(get(bob, base + "/api/admin/rooms/moderation").statusCode()).isEqualTo(403);
            HttpResponse<String> modQueue = get(admin, base + "/api/admin/rooms/moderation?status=ALL");
            assertThat(modQueue.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(modQueue.body()).get("suggestions").size()).isGreaterThanOrEqualTo(2);

            HttpResponse<String> adminAcceptOfficial = patchJson(admin,
                    base + "/api/admin/rooms/suggestions/" + officialSuggestionId,
                    "{\"action\":\"ACCEPT\"}");
            assertThat(adminAcceptOfficial.statusCode()).isEqualTo(200);
            assertThat(MAPPER.readTree(adminAcceptOfficial.body()).get("addedToWatchlist").asBoolean()).isTrue();
            assertThat(watchlistRepo.findById(official.id()).orElseThrow().mediaItemIds()).contains(dune.id());

            assertThat(delete(admin, base + "/api/admin/rooms/comments/" + officialCommentId).statusCode()).isEqualTo(204);

            HttpResponse<String> bobPublicComment = postJson(bob,
                    base + "/api/watchlists/" + publicListId + "/room/comments",
                    "{\"body\":\"Before deleting my account\"}");
            assertThat(bobPublicComment.statusCode()).isEqualTo(201);
            assertThat(delete(bob, base + "/api/users/me").statusCode()).isEqualTo(204);

            assertThat(delete(alice, base + "/api/watchlists/" + publicListId).statusCode()).isEqualTo(204);
            assertThat(get(guest, base + "/api/watchlists/" + publicListId + "/room").statusCode()).isEqualTo(404);

            PurgeDeletedWatchlistsUseCase purge = new PurgeDeletedWatchlistsUseCase(
                    watchlistRepo,
                    new JooqWatchlistSubscriptionRepository(dsl, Clock.systemUTC()),
                    new JooqWatchlistPinRepository(dsl),
                    new JooqWatchlistTagRepository(dsl),
                    new JooqWatchlistDirectShareRepository(dsl),
                    new JooqWatchlistRoomRepository(dsl),
                    txManager,
                    Clock.fixed(Instant.now().plus(Duration.ofDays(31)), ZoneOffset.UTC),
                    Duration.ofDays(30)
            );
            assertThat(purge.execute()).isEqualTo(1);
            assertThat(watchlistRepo.findByIdIncludingDeleted(WatchlistId.fromString(publicListId))).isEmpty();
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

    private static HttpResponse<String> postJson(HttpClient client, String url, String body) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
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
