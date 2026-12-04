package com.wykko.wykko_app_api;

import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.concurrent.TimeoutException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;

class EventManagementIntegrationTests extends SessionHttpTestSupport {
    @Autowired TournamentRepository tournaments;
    @Autowired PlatformTransactionManager transactions;
    @AfterEach void cleanEvents() {
        jdbc.update("DELETE FROM event_entries");
        jdbc.update("DELETE FROM events");
    }
    private String path() {
        var t = tournaments.saveAndFlush(Tournament.builder().name("Tournament").venue("Venue")
                .startTimestamp(Instant.now()).build());
        return "/tournaments/" + t.getId() + "/events";
    }
    private Browser login(AccountRole role) throws Exception {
        var user = account(role);
        var browser = browser();
        assertThat(browser.login(user.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        return browser;
    }
    @Test void createReadRenameAndValidateAcrossAdministrators() throws Exception {
        var admin = login(AccountRole.ADMIN);
        String path = path();
        assertThat(node(admin.get(path)).size()).isZero();
        var created = admin.send("POST", path, "{\"name\":\"  Open forms  \", \"judgeCount\": 3}", "application/json", admin.csrf());
        assertThat(created.statusCode()).isEqualTo(201);
        var original = node(created);
        assertThat(original.path("name").asString()).isEqualTo("Open forms");
        assertThat(original.path("status").asString()).isEqualTo("SETUP");
        assertThat(original.path("scorekeeperId").isNull()).isTrue();
        assertThat(original.path("ring").isNull()).isTrue();
        assertThat(original.path("createdAt").asString()).isNotBlank();
        String eventPath = path + "/" + original.path("eventId").asLong();
        assertThat(created.headers().firstValue("Location")).contains(eventPath);
        assertThat(node(admin.get(path)).size()).isEqualTo(1);
        var other = login(AccountRole.ADMIN);
        var renamed = other.send("PATCH", eventPath,
                "{\"name\":\"New name\",\"status\":\"POSTED\",\"scorekeeperId\":123}", "application/json", other.csrf());
        assertThat(renamed.statusCode()).isEqualTo(200);
        var updated = node(renamed);
        for (String field : new String[]{"eventId", "tournamentId", "createdAt", "status", "scorekeeperId"}) {
            assertThat(updated.path(field)).isEqualTo(original.path(field));
        }
        assertThat(updated.path("name").asString()).isEqualTo("New name");
        assertThat(other.send("PATCH", eventPath, "{\"name\":\"  \"}", "application/json", other.csrf()).statusCode()).isEqualTo(400);
        assertThat(node(other.get(eventPath)).path("name").asString()).isEqualTo("New name");
        assertThat(other.get(path() + "/" + original.path("eventId").asLong()).statusCode()).isEqualTo(404);
        assertThat(other.get("/tournaments/9223372036854775807/events").statusCode()).isEqualTo(404);
        assertThat(other.send("DELETE", path() + "/" + original.path("eventId").asLong(), null, null, other.csrf()).statusCode()).isEqualTo(404);
        admin.send("POST", path, "{\"name\":\"Other event\",\"judgeCount\":3}", "application/json", admin.csrf());
        assertThat(other.send("DELETE", eventPath, null, null, other.csrf()).statusCode()).isEqualTo(204);
        assertThat(other.get(eventPath).statusCode()).isEqualTo(404);
        assertThat(node(other.get(path)).size()).isEqualTo(1);
        assertThat(node(other.get(path)).path(0).path("name").asString()).isEqualTo("Other event");
    }
    @Test void ringAssignmentIsScopedAndOnlyOneEventCanClaimARing() throws Exception {
        var admin = login(AccountRole.ADMIN);
        var other = login(AccountRole.ADMIN);
        String eventsPath = path();
        String ringsPath = eventsPath.replace("/events", "/rings");
        var createdRing = admin.send("POST", ringsPath, "{\"name\":\"Ring A\",\"location\":\"North\"}",
                "application/json", admin.csrf());
        assertThat(createdRing.statusCode()).isEqualTo(201);
        var ring = node(createdRing);
        long ringId = ring.path("ringId").asLong();
        assertThat(ringId).isPositive();
        long first = createEvent(admin, eventsPath);
        long second = createEvent(other, eventsPath);
        String foreignEvents = path();
        long foreignEvent = createEvent(admin, foreignEvents);
        var foreign = assign(admin, foreignEvents, foreignEvent, ringId, admin.csrf());
        assertThat(foreign.statusCode()).isEqualTo(404);
        assertThat(node(foreign).path("code").asString()).isEqualTo("RING_NOT_FOUND");

        var start = new CyclicBarrier(2);
        String adminCsrf = admin.csrf();
        String otherCsrf = other.csrf();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstClaim = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return assign(admin, eventsPath, first, ringId, adminCsrf);
            });
            var secondClaim = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return assign(other, eventsPath, second, ringId, otherCsrf);
            });
            var firstResult = firstClaim.get(15, TimeUnit.SECONDS);
            var secondResult = secondClaim.get(15, TimeUnit.SECONDS);
            assertThat(List.of(firstResult.statusCode(), secondResult.statusCode()))
                    .containsExactlyInAnyOrder(200, 409);
            var assigned = node(firstResult.statusCode() == 200 ? firstResult : secondResult);
            var conflict = node(firstResult.statusCode() == 409 ? firstResult : secondResult);
            assertThat(conflict.path("code").asString()).isEqualTo("RING_ALREADY_ASSIGNED");
            assertThat(assigned.path("ring")).isEqualTo(ring);
            assertThat(assigned.path("entries").isArray()).isTrue();
            String eventPath = eventsPath + "/" + assigned.path("eventId").asLong();
            assertThat(node(admin.get(eventPath)).path("ring")).isEqualTo(ring);
            assertThat(admin.send("DELETE", ringsPath + "/" + ringId, null, null, admin.csrf()).statusCode())
                    .isBetween(200, 299);
            assertThat(node(admin.get(eventPath)).path("ring").isNull()).isTrue();
        }
    }

    @Test void scorekeeperCanAssignOnlyAnAvailableRingToTheirOwnUnstartedEvent() throws Exception {
        var admin = login(AccountRole.ADMIN);
        var assignedUser = account(AccountRole.SCOREKEEPER);
        var keeper = browser();
        assertThat(keeper.login(assignedUser.getEmail(), PASSWORD, keeper.csrf()).statusCode()).isEqualTo(200);
        String eventsPath = path();
        String ringsPath = eventsPath.replace("/events", "/rings");
        long own = createEvent(admin, eventsPath);
        long other = createEvent(admin, eventsPath);
        long occupied = createRing(admin, ringsPath, "Occupied");
        long available = createRing(admin, ringsPath, "Available");
        assertThat(assign(admin, eventsPath, other, occupied, admin.csrf()).statusCode()).isEqualTo(200);
        var assignment = admin.send("PATCH", eventsPath + "/assignScorekeeper",
                "{\"eventId\":%d,\"scorekeeperId\":%d}".formatted(own, assignedUser.getId()), "application/json", admin.csrf());
        assertThat(assignment.statusCode()).isEqualTo(200);

        assertThat(node(keeper.get("/me/assigned-tournaments")).size()).isEqualTo(1);
        assertThat(keeper.get(eventsPath + "/" + own + "/eligible-competitors").statusCode()).isEqualTo(200);
        assertThat(keeper.get(eventsPath + "/" + other + "/eligible-competitors").statusCode()).isEqualTo(403);
        var choices = keeper.get(eventsPath + "/" + own + "/available-rings");
        assertThat(choices.statusCode()).isEqualTo(200);
        assertThat(node(choices).size()).isEqualTo(1);
        assertThat(node(choices).path(0).path("ringId").asLong()).isEqualTo(available);
        assertThat(keeper.get(eventsPath + "/" + other + "/available-rings").statusCode()).isEqualTo(403);
        assertThat(assign(keeper, eventsPath, other, available, keeper.csrf()).statusCode()).isEqualTo(403);
        assertThat(assign(keeper, eventsPath, own, occupied, keeper.csrf()).statusCode()).isEqualTo(409);

        var saved = assign(keeper, eventsPath, own, available, keeper.csrf());
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(node(saved).path("ring").path("ringId").asLong()).isEqualTo(available);
        long another = createRing(admin, ringsPath, "Another");
        assertThat(assign(keeper, eventsPath, own, another, keeper.csrf()).statusCode()).isEqualTo(200);
        assertThat(node(admin.get(eventsPath + "/" + own)).path("ring").path("ringId").asLong()).isEqualTo(another);
    }

    private long createRing(Browser admin, String path, String name) throws Exception {
        var created = admin.send("POST", path, "{\"name\":\"%s\"}".formatted(name), "application/json", admin.csrf());
        assertThat(created.statusCode()).isEqualTo(201);
        return node(created).path("ringId").asLong();
    }

    private long createEvent(Browser admin, String path) throws Exception {
        var response = admin.send("POST", path, "{\"name\":\"Forms\",\"judgeCount\":3}", "application/json", admin.csrf());
        assertThat(response.statusCode()).isEqualTo(201);
        return node(response).path("eventId").asLong();
    }

    private HttpResponse<String> assign(Browser admin, String path, long eventId, long ringId, String csrf)
            throws Exception {
        return admin.send("PATCH", path + "/assignToRing",
                "{\"eventId\":%d,\"ringId\":%d}".formatted(eventId, ringId), "application/json", csrf);
    }

    @Test void permissionsAndCsrfPreventWrites() throws Exception {
        String path = path();
        var admin = login(AccountRole.ADMIN);
        var created = admin.send("POST", path, "{\"name\":\"Original\", \"judgeCount\": 3}", "application/json", admin.csrf());
        String eventPath = path + "/" + node(created).path("eventId").asLong();
        for (var actor : new Browser[]{login(AccountRole.SCOREKEEPER), browser()}) {
            for (String method : new String[]{"POST", "PATCH", "DELETE"}) {
                assertThat(actor.send(method, method.equals("POST") ? path : eventPath,
                        "{\"name\":\"Changed\"}", "application/json", actor.csrf()).statusCode()).isIn(401, 403);
            }
        }
        assertThat(admin.send("PATCH", eventPath, "{\"name\":\"Changed\"}", "application/json", null).statusCode()).isEqualTo(403);
        assertThat(admin.send("DELETE", eventPath, null, null, null).statusCode()).isEqualTo(403);
        assertThat(node(admin.get(eventPath)).path("name").asString()).isEqualTo("Original");
    }
    @Test void scorekeeperAssignmentPersistsAndControlsEventAndEntryAccess() throws Exception {
        var admin = login(AccountRole.ADMIN);
        var owner = account(AccountRole.SCOREKEEPER);
        var ownerSession = browser();
        assertThat(ownerSession.login(owner.getEmail(), PASSWORD, ownerSession.csrf()).statusCode()).isEqualTo(200);
        var other = account(AccountRole.SCOREKEEPER);
        var otherSession = browser();
        assertThat(otherSession.login(other.getEmail(), PASSWORD, otherSession.csrf()).statusCode()).isEqualTo(200);
        String path = path();
        long eventId = createEvent(admin, path);
        createEvent(admin, path);
        String detail = path + "/" + eventId;
        String assignment = path + "/assignScorekeeper";
        String body = "{\"eventId\":%d,\"scorekeeperId\":%d}".formatted(eventId, owner.getId());

        assertThat(ownerSession.send("PATCH", assignment, body, "application/json", ownerSession.csrf())
                .statusCode()).isEqualTo(403);
        assertThat(admin.send("PATCH", assignment, body, "application/json", null).statusCode()).isEqualTo(403);
        assertThat(admin.send("PATCH", assignment, "{\"eventId\":%d}".formatted(eventId),
                "application/json", admin.csrf()).statusCode()).isEqualTo(400);
        assertThat(admin.send("PATCH", assignment, body, "application/json", admin.csrf()).statusCode()).isEqualTo(200);
        assertThat(node(admin.get(detail)).path("scorekeeperId").asLong()).isEqualTo(owner.getId());
        assertThat(node(ownerSession.get(path)).size()).isEqualTo(1);
        assertThat(node(ownerSession.get(path)).get(0).path("eventId").asLong()).isEqualTo(eventId);
        assertThat(ownerSession.get(detail).statusCode()).isEqualTo(200);
        assertThat(node(otherSession.get(path)).size()).isZero();
        assertThat(otherSession.get(detail).statusCode()).isEqualTo(403);
        assertThat(otherSession.get(detail + "/entries").statusCode()).isEqualTo(403);
        assertThat(otherSession.send("PATCH", detail, "{\"name\":\"Denied\"}", "application/json", otherSession.csrf())
                .statusCode()).isEqualTo(403);
        assertThat(otherSession.send("POST", detail + "/entries", "{\"registrationId\":1}",
                "application/json", otherSession.csrf()).statusCode()).isEqualTo(403);
        assertThat(ownerSession.send("PATCH", detail, "{\"name\":\"Edited\"}", "application/json", ownerSession.csrf())
                .statusCode()).isEqualTo(200);
        var registration = admin.send("POST", path.replace("/events", "/competitors"),
                "{\"firstName\":\"Ava\",\"lastName\":\"Jones\"}", "application/json", admin.csrf());
        assertThat(registration.statusCode()).isEqualTo(201);
        assertThat(ownerSession.send("POST", detail + "/entries",
                "{\"registrationId\":%d}".formatted(node(registration).path("registrationId").asLong()),
                "application/json", ownerSession.csrf()).statusCode()).isEqualTo(201);
        assertThat(node(ownerSession.get(detail + "/entries")).size()).isEqualTo(1);

        String replacement = "{\"eventId\":%d,\"scorekeeperId\":%d}".formatted(eventId, other.getId());
        assertThat(admin.send("PATCH", assignment, replacement, "application/json", admin.csrf()).statusCode()).isEqualTo(200);
        assertThat(ownerSession.get(detail).statusCode()).isEqualTo(403);
        assertThat(otherSession.get(detail).statusCode()).isEqualTo(200);

        assertThat(admin.send("PATCH", assignment, "{\"eventId\":%d,\"scorekeeperId\":null}".formatted(eventId),
                "application/json", admin.csrf()).statusCode()).isEqualTo(200);
        assertThat(node(admin.get(detail)).path("scorekeeperId").isNull()).isTrue();
        assertThat(otherSession.get(detail).statusCode()).isEqualTo(403);
        assertThat(node(otherSession.get(path)).size()).isZero();
    }

    @Test void pendingReassignmentRevokesConcurrentEdit() throws Exception {
        var admin = login(AccountRole.ADMIN);
        var owner = account(AccountRole.SCOREKEEPER);
        var replacement = account(AccountRole.SCOREKEEPER);
        var ownerSession = browser();
        assertThat(ownerSession.login(owner.getEmail(), PASSWORD, ownerSession.csrf()).statusCode()).isEqualTo(200);
        String path = path();
        long eventId = createEvent(admin, path);
        String detail = path + "/" + eventId;
        String assignment = "{\"eventId\":%d,\"scorekeeperId\":%d}".formatted(eventId, owner.getId());
        assertThat(admin.send("PATCH", path + "/assignScorekeeper", assignment,
                "application/json", admin.csrf()).statusCode()).isEqualTo(200);
        String csrf = ownerSession.csrf();

        try (var executor = Executors.newSingleThreadExecutor()) {
            var edit = new TransactionTemplate(transactions).execute(status -> {
                jdbc.update("UPDATE events SET scorekeeper_id = ? WHERE id = ?", replacement.getId(), eventId);
                var pending = executor.submit(() -> ownerSession.send("PATCH", detail,
                        "{\"name\":\"Denied\"}", "application/json", csrf));
                assertThatThrownBy(() -> pending.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return pending;
            });
            assertThat(edit.get(10, TimeUnit.SECONDS).statusCode()).isEqualTo(403);
        }
        assertThat(node(admin.get(detail)).path("name").asString()).isNotEqualTo("Denied");
    }

    @Test void restrictiveEventReferencesBlockDeletion() throws Exception {
        String path = path();
        var admin = login(AccountRole.ADMIN);
        var created = admin.send("POST", path, "{\"name\":\"Original\",\"judgeCount\":3}", "application/json", admin.csrf());
        long eventId = node(created).path("eventId").asLong();
        String eventPath = path + "/" + eventId;

        // Stand in for entry and score tables, which are developed separately.
        for (String table : new String[]{"test_event_entries", "test_event_scores"}) {
            jdbc.execute("CREATE TABLE " + table + " (event_id BIGINT NOT NULL REFERENCES events(id))");
            try {
                jdbc.update("INSERT INTO " + table + " (event_id) VALUES (?)", eventId);
                var blocked = admin.send("DELETE", eventPath, null, null, admin.csrf());
                assertThat(blocked.statusCode()).isEqualTo(409);
                assertThat(node(blocked).path("code").asString()).isEqualTo("EVENT_DELETE_BLOCKED");
                assertThat(admin.get(eventPath).statusCode()).isEqualTo(200);
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class)).isEqualTo(1L);
            } finally {
                jdbc.execute("DROP TABLE " + table);
            }
        }
    }

    @Test void patchUpdatesOnlySuppliedFieldsAndPersistsThem() throws Exception {
        var admin = login(AccountRole.ADMIN);
        String path = path();
        var created = admin.send("POST", path, "{\"name\":\"Original\",\"judgeCount\":3}", "application/json", admin.csrf());
        assertThat(created.statusCode()).isEqualTo(201);
        String eventPath = path + "/" + node(created).path("eventId").asLong();

        var countOnly = admin.send("PATCH", eventPath, "{\"judgeCount\":7}", "application/json", admin.csrf());
        assertThat(countOnly.statusCode()).isEqualTo(200);
        assertThat(node(countOnly).path("name").asString()).isEqualTo("Original");
        assertThat(node(countOnly).path("judgeCount").asInt()).isEqualTo(7);

        var nameOnly = admin.send("PATCH", eventPath, "{\"name\":\"  Renamed  \"}", "application/json", admin.csrf());
        assertThat(nameOnly.statusCode()).isEqualTo(200);
        assertThat(node(nameOnly).path("name").asString()).isEqualTo("Renamed");
        assertThat(node(nameOnly).path("judgeCount").asInt()).isEqualTo(7);

        var both = admin.send("PATCH", eventPath, "{\"name\":\"Final\",\"judgeCount\":1}", "application/json", admin.csrf());
        assertThat(both.statusCode()).isEqualTo(200);
        assertThat(node(both).path("name").asString()).isEqualTo("Final");
        assertThat(node(both).path("judgeCount").asInt()).isEqualTo(1);
        for (String body : new String[]{"{}", "{\"name\":null,\"judgeCount\":null}"}) {
            var unchanged = admin.send("PATCH", eventPath, body, "application/json", admin.csrf());
            assertThat(unchanged.statusCode()).isEqualTo(200);
            assertThat(node(unchanged)).isEqualTo(node(both));
        }
        assertThat(node(admin.get(eventPath))).isEqualTo(node(both));
        assertThat(node(admin.get(path)).path(0)).isEqualTo(node(both));
    }

    @Test void invalidPatchDoesNotChangeAnyFields() throws Exception {
        var admin = login(AccountRole.ADMIN);
        String path = path();
        var created = admin.send("POST", path, "{\"name\":\"Original\",\"judgeCount\":3}", "application/json", admin.csrf());
        assertThat(created.statusCode()).isEqualTo(201);
        String eventPath = path + "/" + node(created).path("eventId").asLong();
        for (String body : new String[]{
                "{\"name\":\" \"}",
                "{\"name\":\"" + "a".repeat(256) + "\"}",
                "{\"name\":\"bad\\u0000name\"}",
                "{\"name\":\"Changed\",\"judgeCount\":0}",
                "{\"name\":\"Changed\",\"judgeCount\":2}",
                "{\"name\":\"Changed\",\"judgeCount\":-3}",
                "{\"judgeCount\":\"invalid\"}", "null", "{broken"}) {
            var rejected = admin.send("PATCH", eventPath, body, "application/json", admin.csrf());
            assertThat(rejected.statusCode()).as("PATCH %s", body).isEqualTo(400);
            assertThat(node(rejected).path("code").asString()).isEqualTo("INVALID_INPUT");
            assertThat(node(admin.get(eventPath))).isEqualTo(node(created));
        }
    }

    @Test void invalidCreateAndMalformedInputDoNotSave() throws Exception {
        var admin = login(AccountRole.ADMIN);
        String path = path();
        for (String body : new String[]{"{}", "{\"name\":null}", "{\"name\":\" \"}", "{broken", "null",
                "{\"name\":\"" + "a".repeat(256) + "\"}", "{\"name\":\"bad\\u0000name\"}"}) {
            if (body.startsWith("{\"name\":")) {
                body = body.substring(0, body.length() - 1) + ",\"judgeCount\":3}";
            }
            assertThat(admin.send("POST", path, body, "application/json", admin.csrf()).statusCode()).isEqualTo(400);
        }
        assertThat(node(admin.get(path)).size()).isZero();
    }
}
