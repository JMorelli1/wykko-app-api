package com.wykko.wykko_app_api;

import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.CompetitorRepository;
import com.wykko.wykko_app_api.repository.RingRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

/** Real HTTP and PostgreSQL, with each request running in its own transaction. */
class RingIntegrationTests extends SessionHttpTestSupport {
    @Autowired private RingRepository rings;
    @Autowired private CompetitorRepository competitors;
    @Autowired private TournamentRepository tournaments;

    @BeforeEach
    @AfterEach
    void cleanTournamentData() {
        rings.deleteAllInBatch();
        competitors.deleteAllInBatch();
        tournaments.deleteAllInBatch();
    }

    private Browser administrator() throws Exception {
        var account = account(AccountRole.ADMIN);
        Browser admin = browser();
        assertThat(admin.login(account.getEmail(), PASSWORD, admin.csrf()).statusCode()).isEqualTo(200);
        return admin;
    }

    private HttpResponse<String> post(Browser admin, String path, String body) throws Exception {
        return admin.send("POST", path, body, "application/json", admin.csrf());
    }

    private long tournament(Browser admin, String name) throws Exception {
        var response = post(admin, "/tournaments", json.writeValueAsString(Map.of(
                "name", name, "venue", "Main hall", "startTimestamp", "2026-12-01T10:00:00Z")));
        assertThat(response.statusCode()).isEqualTo(201);
        return node(response).path("tournamentId").asLong();
    }

    private JsonNode createRing(Browser admin, long tournamentId, String name, String location) throws Exception {
        var response = post(admin, "/tournaments/" + tournamentId + "/rings",
                json.writeValueAsString(Map.of("name", name, "location", location)));
        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(node(response).path("ringId").asLong()).isPositive();
        assertThat(node(response).path("name").asString()).isEqualTo(name);
        assertThat(node(response).path("location").asString()).isEqualTo(location);
        assertThat(node(response).path("tournamentId").asLong()).isEqualTo(tournamentId);
        return node(response);
    }

    private JsonNode createCompetitor(Browser admin, long tournamentId, String firstName) throws Exception {
        var response = post(admin, "/tournaments/" + tournamentId + "/competitors",
                json.writeValueAsString(Map.of("firstName", firstName, "lastName", "Chen")));
        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(node(response).path("registrationId").asLong()).isPositive();
        assertThat(node(response).path("firstName").asString()).isEqualTo(firstName);
        assertThat(node(response).path("lastName").asString()).isEqualTo("Chen");
        assertThat(node(response).path("tournamentId").asLong()).isEqualTo(tournamentId);
        return node(response);
    }

    static Stream<Arguments> invalidRingFields() {
        return Stream.of(
                Arguments.of("missing name", "name", "{\"location\":\"Hall\"}"),
                Arguments.of("null name", "name", "{\"name\":null,\"location\":\"Hall\"}"),
                Arguments.of("empty name", "name", "{\"name\":\"\",\"location\":\"Hall\"}"),
                Arguments.of("blank name", "name", "{\"name\":\" \\t \",\"location\":\"Hall\"}"),
                Arguments.of("long name", "name", "{\"name\":\"" + "x".repeat(256) + "\",\"location\":\"Hall\"}"),
                Arguments.of("null character in name", "name", "{\"name\":\"a\\u0000b\",\"location\":\"Hall\"}"),
                Arguments.of("long location", "location", "{\"name\":\"Ring A\",\"location\":\"" + "x".repeat(256) + "\"}"),
                Arguments.of("null character in location", "location", "{\"name\":\"Ring A\",\"location\":\"a\\u0000b\"}"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidRingFields")
    void invalidFieldsReturnHelpfulErrorsWithoutSaving(String description, String field, String body) throws Exception {
        Browser admin = administrator();
        long tid = tournament(admin, "Validation");
        var response = post(admin, "/tournaments/" + tid + "/rings", body);
        JsonNode error = node(response);

        assertAll(
                () -> assertThat(response.statusCode()).isEqualTo(400),
                () -> assertThat(error.path("code").asString()).isEqualTo("INVALID_INPUT"),
                () -> assertThat(children(error.path("fields"))).anySatisfy(issue -> {
                    assertThat(issue.path("field").asString()).isEqualTo(field);
                    assertThat(issue.path("message").asString()).isNotBlank();
                }),
                () -> assertThat(rings.count()).isZero());
    }

    static Stream<Arguments> optionalLocations() {
        return Stream.of(
                Arguments.of("{\"name\":\"Ring A\"}", null),
                Arguments.of("{\"name\":\"Ring A\",\"location\":null}", null),
                Arguments.of("{\"name\":\"Ring A\",\"location\":\"\"}", ""),
                Arguments.of("{\"name\":\"Ring A\",\"location\":\" \\t \"}", " \t "));
    }

    @ParameterizedTest
    @MethodSource("optionalLocations")
    void optionalLocationIsSavedAndReturned(String body, String expectedLocation) throws Exception {
        Browser admin = administrator();
        long tid = tournament(admin, "Optional location");
        var created = post(admin, "/tournaments/" + tid + "/rings", body);
        assertThat(created.statusCode()).isEqualTo(201);
        long id = node(created).path("ringId").asLong();
        var retrieved = admin.get("/tournaments/" + tid + "/rings/" + id);
        assertThat(retrieved.statusCode()).isEqualTo(200);
        assertThat(node(retrieved)).isEqualTo(node(created));
        if (expectedLocation == null) {
            assertThat(node(created).path("location").isNull()).isTrue();
        } else {
            assertThat(node(created).path("location").asString()).isEqualTo(expectedLocation);
        }
        assertThat(rings.findById(id).orElseThrow().getLocation()).isEqualTo(expectedLocation);
        assertThat(rings.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "", "{\"name\":"})
    void unreadableBodiesReturnBadRequestWithoutSaving(String body) throws Exception {
        Browser admin = administrator();
        long tid = tournament(admin, "Malformed input");
        var response = post(admin, "/tournaments/" + tid + "/rings", body);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(node(response).path("code").asString()).isEqualTo("INVALID_INPUT");
        assertThat(rings.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/tournaments/not-a-number/rings", "/tournaments/1/rings/not-a-number"})
    void malformedIdentifiersReturnBadRequest(String path) throws Exception {
        var response = administrator().get(path);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(node(response).path("code").asString()).isEqualTo("INVALID_ID");
    }

    @Test
    void maximumLengthNameAndLocationAreSavedAndCanBeRetrieved() throws Exception {
        Browser admin = administrator();
        long tid = tournament(admin, "Boundary values");
        JsonNode ring = createRing(admin, tid, "n".repeat(255), "l".repeat(255));
        var retrieved = admin.get("/tournaments/" + tid + "/rings/" + ring.path("ringId").asLong());

        assertThat(retrieved.statusCode()).isEqualTo(200);
        assertThat(node(retrieved)).isEqualTo(ring);
        assertThat(rings.count()).isEqualTo(1);
        var saved = rings.findById(ring.path("ringId").asLong()).orElseThrow();
        assertThat(saved.getName()).isEqualTo("n".repeat(255));
        assertThat(saved.getLocation()).isEqualTo("l".repeat(255));
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    void ringListsAndLookupsStayWithinTheirTournament() throws Exception {
        Browser admin = administrator();
        long first = tournament(admin, "First"), second = tournament(admin, "Second");
        long empty = tournament(admin, "Empty");
        JsonNode firstRing = createRing(admin, first, "Ring A", "North");
        JsonNode secondRing = createRing(admin, second, "Ring B", "South");

        for (var entry : Map.of(first, firstRing, second, secondRing).entrySet()) {
            var response = admin.get("/tournaments/" + entry.getKey() + "/rings");
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(children(node(response))).containsExactly(entry.getValue());
        }
        var emptyList = admin.get("/tournaments/" + empty + "/rings");
        assertThat(emptyList.statusCode()).isEqualTo(200);
        assertThat(node(emptyList).isArray()).isTrue();
        assertThat(children(node(emptyList))).isEmpty();

        for (String path : List.of(
                "/tournaments/" + first + "/rings/" + secondRing.path("ringId").asLong(),
                "/tournaments/" + second + "/rings/" + firstRing.path("ringId").asLong(),
                "/tournaments/" + first + "/rings/" + Long.MAX_VALUE)) {
            var response = admin.get(path);
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(node(response).path("code").asString()).isEqualTo("RING_NOT_FOUND");
        }
        assertThat(rings.count()).isEqualTo(2);
    }

    @Test
    void unknownTournamentReturnsNotFoundForListDetailAndCreate() throws Exception {
        Browser admin = administrator();
        String path = "/tournaments/" + Long.MAX_VALUE + "/rings";
        var responses = List.of(admin.get(path), admin.get(path + "/1"),
                post(admin, path, "{\"name\":\"Ring A\",\"location\":\"Hall\"}"));

        for (var response : responses) {
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(node(response).path("code").asString()).isEqualTo("TOURNAMENT_NOT_FOUND");
        }
        assertThat(rings.count()).isZero();
    }

    @Test
    void tournamentListAndDetailContainOnlyTheirPersistedRingsAndCompetitors() throws Exception {
        Browser admin = administrator();
        long first = tournament(admin, "First"), second = tournament(admin, "Second");
        long empty = tournament(admin, "Empty");
        Map<Long, List<JsonNode>> expectedRings = Map.of(
                first, List.of(createRing(admin, first, "A", "North"), createRing(admin, first, "B", "South")),
                second, List.of(createRing(admin, second, "C", "East"), createRing(admin, second, "D", "West")),
                empty, List.of());
        Map<Long, List<JsonNode>> expectedCompetitors = Map.of(
                first, List.of(createCompetitor(admin, first, "Taylor"), createCompetitor(admin, first, "Casey")),
                second, List.of(createCompetitor(admin, second, "Robin"), createCompetitor(admin, second, "Jordan")),
                empty, List.of());

        // No test transaction: every response must load and map the saved relationships itself.
        var list = admin.get("/tournaments");
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(node(list).isArray()).isTrue();
        assertThat(children(node(list))).hasSize(3);
        for (JsonNode listed : node(list)) {
            long tid = listed.path("tournamentId").asLong();
            assertThat(expectedRings).containsKey(tid);
            var detail = admin.get("/tournaments/" + tid);
            assertThat(detail.statusCode()).isEqualTo(200);
            for (String field : List.of("tournamentId", "name", "venue", "startTimestamp")) {
                assertThat(node(detail).path(field)).isEqualTo(listed.path(field));
            }
            for (JsonNode response : List.of(listed, node(detail))) {
                assertThat(response.path("rings").isArray()).isTrue();
                assertThat(response.path("competitors").isArray()).isTrue();
                assertThat(children(response.path("rings"))).containsExactlyInAnyOrderElementsOf(expectedRings.get(tid));
                assertThat(children(response.path("competitors"))).containsExactlyInAnyOrderElementsOf(expectedCompetitors.get(tid));
            }
        }
    }

    private static List<JsonNode> children(JsonNode array) {
        List<JsonNode> nodes = new ArrayList<>();
        array.forEach(nodes::add);
        return nodes;
    }
}
