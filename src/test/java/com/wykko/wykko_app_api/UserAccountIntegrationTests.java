package com.wykko.wykko_app_api;

import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

class UserAccountIntegrationTests extends SessionHttpTestSupport {
    private static final String COLLECTION = "/users";
    private static final String REPLACEMENT = "a different test password";

    @Test
    void managesCredentialsAndDeletesAccessWhilePreservingTournamentData() throws Exception {
        var admin = signedInAdmin();
        var token = admin.csrf();
        var email = email();
        var created = send(admin, "POST", COLLECTION, profile(email), token);
        assertThat(created.statusCode()).isEqualTo(201);
        var saved = node(created);
        var id = saved.path("id").asLong();
        var endpoint = COLLECTION + "/" + id;
        assertThat(saved.path("accountRole").asString()).isEqualTo("scorekeeper");
        assertThat(saved.path("lastName").asString()).isEqualTo("Smith");
        assertThat(saved.path("permissions").isArray()).isTrue();
        assertThat(created.body()).doesNotContain(PASSWORD, "password", "credentialVersion");
        assertThat(send(admin, "PATCH", endpoint, Map.of("lastName", "Morgan"), token).statusCode()).isEqualTo(200);
        assertThat(admin.get(COLLECTION + "?role=scorekeeper").body()).contains(email);
        assertThat(node(admin.get(endpoint)).path("email").asString()).isEqualTo(email);

        var firstSession = browser();
        assertThat(firstSession.login(email, PASSWORD, firstSession.csrf()).statusCode()).isEqualTo(200);
        var editedEmail = email();
        var edited = send(admin, "PATCH", endpoint, Map.of("email", editedEmail, "firstName", "Jordan"), token);
        assertThat(edited.statusCode()).isEqualTo(200);
        assertThat(node(edited).path("firstName").asString()).isEqualTo("Jordan");
        assertThat(node(edited).path("email").asString()).isEqualTo(editedEmail);
        assertThat(node(edited).path("lastName").asString()).isEqualTo("Morgan");
        for (String body : new String[]{"{\"lastName\":null}", "{\"lastName\":\" \"}", "{\"lastName\":123}"}) {
            var invalid = admin.send("PATCH", endpoint, body, "application/json", token);
            assertThat(invalid.statusCode()).isEqualTo(400);
        }
        assertThat(node(admin.get(endpoint)).path("lastName").asString()).isEqualTo("Morgan");
        assertThat(node(firstSession.get("/auth/me")).path("email").asString()).isEqualTo(editedEmail);
        var secondSession = browser();
        assertThat(secondSession.login(email, PASSWORD, secondSession.csrf()).statusCode()).isEqualTo(401);
        assertThat(secondSession.login(editedEmail, PASSWORD, secondSession.csrf()).statusCode()).isEqualTo(200);

        assertThat(send(admin, "POST", endpoint + "/password", Map.of("password", " "), token).statusCode()).isEqualTo(400);
        for (String body : new String[]{"{\"password\":123}", "{\"password\":null}",
                "{\"password\":\"valid password\",\"accountRole\":\"ADMIN\"}"}) {
            var invalid = admin.send("POST", endpoint + "/password", body, "application/json", token);
            assertThat(invalid.statusCode()).isEqualTo(400);
        }
        assertThat(firstSession.get("/auth/me").statusCode()).isEqualTo(200);
        var reset = send(admin, "POST", endpoint + "/password", Map.of("password", REPLACEMENT), token);
        assertThat(reset.statusCode()).isEqualTo(204);
        assertThat(reset.body()).isEmpty();
        assertThat(firstSession.get("/auth/me").statusCode()).isEqualTo(401);
        assertThat(secondSession.get("/auth/me").statusCode()).isEqualTo(401);
        var newSession = browser();
        assertThat(newSession.login(editedEmail, PASSWORD, newSession.csrf()).statusCode()).isEqualTo(401);
        assertThat(newSession.login(editedEmail, REPLACEMENT, newSession.csrf()).statusCode()).isEqualTo(200);

        long tournament = jdbc.queryForObject("""
                INSERT INTO tournaments(name, venue, start_timestamp)
                VALUES ('Preserved tournament', 'Arena', now()) RETURNING id
                """, Long.class);
        try {
            long event = jdbc.queryForObject("""
                    INSERT INTO events(tournament_id, name, scorekeeper_id)
                    VALUES (?, 'Preserved event', ?) RETURNING id
                    """, Long.class, tournament, id);
            long competitor = jdbc.queryForObject("""
                    INSERT INTO competitors(tournament_id, first_name, last_name)
                    VALUES (?, 'Casey', 'Brooks') RETURNING id
                    """, Long.class, tournament);
            long entry = jdbc.queryForObject("""
                    INSERT INTO event_entries(event_id, registration_id)
                    VALUES (?, ?) RETURNING id
                    """, Long.class, event, competitor);

            assertThat(send(admin, "DELETE", endpoint, null, token).statusCode()).isEqualTo(204);
            assertThat(admin.get(endpoint).statusCode()).isEqualTo(404);
            assertThat(admin.get(COLLECTION).body()).doesNotContain(editedEmail);
            assertThat(newSession.get("/auth/me").statusCode()).isEqualTo(401);
            assertThat(newSession.login(editedEmail, REPLACEMENT, newSession.csrf()).statusCode()).isEqualTo(401);
            assertThat(jdbc.queryForObject("SELECT name FROM tournaments WHERE id = ?", String.class, tournament))
                    .isEqualTo("Preserved tournament");
            assertThat(jdbc.queryForObject("SELECT scorekeeper_id FROM events WHERE id = ?", Long.class, event)).isNull();
            assertThat(jdbc.queryForObject("SELECT event_id FROM event_entries WHERE id = ?", Long.class, entry))
                    .isEqualTo(event);
            assertThat(send(admin, "POST", COLLECTION, profile(editedEmail), token).statusCode()).isEqualTo(201);
        } finally {
            jdbc.update("DELETE FROM event_entries WHERE event_id IN (SELECT id FROM events WHERE tournament_id = ?)",
                    tournament);
            jdbc.update("DELETE FROM events WHERE tournament_id = ?", tournament);
            jdbc.update("DELETE FROM competitors WHERE tournament_id = ?", tournament);
            jdbc.update("DELETE FROM tournaments WHERE id = ?", tournament);
        }
    }

    @Test
    void validatesEmailAndRejectsRoleChangesAndUnauthorizedRequests() throws Exception {
        var admin = signedInAdmin();
        var token = admin.csrf();
        var email = email();
        var otherAdmin = account(AccountRole.ADMIN);
        var create = send(admin, "POST", COLLECTION, profile(email), token);
        assertThat(create.statusCode()).isEqualTo(201);
        var endpoint = COLLECTION + "/" + node(create).path("id").asLong();

        var missingLastName = send(admin, "POST", COLLECTION, Map.of("firstName", "Alex", "email", email(),
                "initialPassword", PASSWORD, "accountRole", "SCOREKEEPER"), token);
        assertThat(missingLastName.statusCode()).isEqualTo(400);
        assertThat(node(missingLastName).path("fields").get(0).path("field").asString()).isEqualTo("lastName");
        assertThat(send(admin, "POST", COLLECTION, Map.of("firstName", "Alex", "initialPassword", PASSWORD), token)
                .statusCode()).isEqualTo(400);
        assertThat(send(admin, "POST", COLLECTION, profile("invalid"), token).statusCode()).isEqualTo(400);
        var duplicate = send(admin, "POST", COLLECTION, profile(email), token);
        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat(node(duplicate).path("code").asString()).isEqualTo("EMAIL_EXISTS");
        assertThat(node(duplicate).path("fields").get(0).path("field").asString()).isEqualTo("email");
        assertThat(send(admin, "POST", COLLECTION, Map.of("firstName", "Alex", "email", email(),
                "initialPassword", PASSWORD), token).statusCode()).isEqualTo(400);
        assertThat(send(admin, "PATCH", endpoint, Map.of("firstName", "Changed", "email", otherAdmin.getEmail()), token)
                .statusCode()).isEqualTo(409);
        assertThat(send(admin, "PATCH", endpoint, Map.of("firstName", "Changed", "email", "invalid"), token)
                .statusCode()).isEqualTo(400);
        assertThat(send(admin, "PATCH", endpoint, Map.of("accountRole", "ADMIN"), token).statusCode()).isEqualTo(400);
        assertThat(send(admin, "PATCH", endpoint, Map.of("password", REPLACEMENT), token).statusCode()).isEqualTo(400);
        assertThat(node(admin.get(endpoint)).path("firstName").asString()).isEqualTo("Alex");
        assertThat(node(admin.get(endpoint)).path("email").asString()).isEqualTo(email);
        assertThat(admin.get(COLLECTION + "/" + otherAdmin.getId()).statusCode()).isEqualTo(404);
        assertThat(send(admin, "POST", COLLECTION, profile(email()), null).statusCode()).isEqualTo(403);
        assertThat(send(admin, "PATCH", endpoint, Map.of("firstName", "Changed"), null).statusCode()).isEqualTo(403);
        assertThat(send(admin, "POST", endpoint + "/password", Map.of("password", REPLACEMENT), null).statusCode())
                .isEqualTo(403);
        assertThat(send(admin, "DELETE", endpoint, null, null).statusCode()).isEqualTo(403);

        var anonymous = browser();
        var scorekeeper = browser();
        assertThat(scorekeeper.login(email, PASSWORD, scorekeeper.csrf()).statusCode()).isEqualTo(200);
        for (var client : new Browser[]{anonymous, scorekeeper}) {
            int denied = client == anonymous ? 401 : 403;
            var clientToken = client.csrf();
            assertThat(client.get(COLLECTION).statusCode()).isEqualTo(denied);
            assertThat(client.get(endpoint).statusCode()).isEqualTo(denied);
            assertThat(send(client, "POST", COLLECTION, profile(email()), clientToken).statusCode()).isEqualTo(denied);
            assertThat(send(client, "PATCH", endpoint, Map.of("accountRole", "ADMIN"), clientToken).statusCode()).isEqualTo(denied);
            assertThat(send(client, "POST", endpoint + "/password", Map.of("password", REPLACEMENT), clientToken)
                    .statusCode()).isEqualTo(denied);
            assertThat(send(client, "DELETE", endpoint, null, clientToken).statusCode()).isEqualTo(denied);
        }
    }

    @Test
    void filtersRealScorekeepersAndProtectsAdminAndDemoAccounts() throws Exception {
        var admin = signedInAdmin();
        var token = admin.csrf();
        var adminEmail = email();
        var adminProfile = Map.of("firstName", "Alex", "email", adminEmail,
                "initialPassword", PASSWORD, "accountRole", "ADMIN");
        var missingLastName = send(admin, "POST", COLLECTION, adminProfile, token);
        assertThat(missingLastName.statusCode()).isEqualTo(400);
        assertThat(node(missingLastName).path("fields").get(0).path("field").asString()).isEqualTo("lastName");
        var completeAdminProfile = new java.util.HashMap<>(adminProfile);
        completeAdminProfile.put("lastName", "Morgan");
        var created = send(admin, "POST", COLLECTION, completeAdminProfile, token);
        assertThat(created.statusCode()).isEqualTo(201);
        var adminId = node(created).path("id").asLong();
        var scorekeeper = account(AccountRole.SCOREKEEPER);

        var demoEmail = email();
        var demoId = jdbc.queryForObject("""
                INSERT INTO users (email, account_role, demo_account)
                VALUES (?, 'SCOREKEEPER', TRUE) RETURNING id
                """, Long.class, demoEmail);
        try {
            assertThat(admin.get(COLLECTION).body()).contains(adminEmail, demoEmail);
            var filtered = admin.get(COLLECTION + "?role=scorekeeper");
            assertThat(filtered.statusCode()).isEqualTo(200);
            assertThat(filtered.body()).contains(scorekeeper.getEmail()).doesNotContain(adminEmail, demoEmail);
            assertThat(admin.get(COLLECTION + "?role=invalid").statusCode()).isEqualTo(400);
            assertThat(admin.get("/scorekeepers").statusCode()).isEqualTo(403);

            for (long id : new long[]{adminId, demoId, Long.MAX_VALUE}) {
                var path = COLLECTION + "/" + id;
                var detail = admin.get(path);
                assertThat(detail.statusCode()).isEqualTo(404);
                assertThat(node(detail).path("code").asString()).isEqualTo("USER_NOT_FOUND");
                assertThat(send(admin, "PATCH", path, Map.of("firstName", "Changed"), token).statusCode())
                        .isEqualTo(404);
                assertThat(send(admin, "POST", path + "/password", Map.of("password", REPLACEMENT), token).statusCode())
                        .isEqualTo(404);
                assertThat(send(admin, "DELETE", path, null, token).statusCode()).isEqualTo(404);
            }
        } finally {
            jdbc.update("DELETE FROM users WHERE id = ?", demoId);
        }
    }

    @Test
    void concurrentCreatesForTheSameIdentityYieldOneConflict() throws Exception {
        var first = signedInAdmin();
        var second = signedInAdmin();
        var firstToken = first.csrf();
        var secondToken = second.csrf();
        var input = profile(email());
        var ready = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstCreate = executor.submit(() -> {
                ready.countDown();
                ready.await();
                return send(first, "POST", COLLECTION, input, firstToken).statusCode();
            });
            var secondCreate = executor.submit(() -> {
                ready.countDown();
                ready.await();
                return send(second, "POST", COLLECTION, input, secondToken).statusCode();
            });
            assertThat(java.util.List.of(firstCreate.get(), secondCreate.get())).containsExactlyInAnyOrder(201, 409);
        }
    }

    private Browser signedInAdmin() throws Exception {
        var admin = browser();
        assertThat(admin.login(account(AccountRole.ADMIN).getEmail(), PASSWORD, admin.csrf()).statusCode())
                .isEqualTo(200);
        return admin;
    }

    private HttpResponse<String> send(Browser browser, String method, String path, Map<String, String> body, String token)
            throws Exception {
        return browser.send(method, path, body == null ? null : json.writeValueAsString(body), "application/json", token);
    }

    private static Map<String, String> profile(String email) {
        return Map.of("firstName", "Alex", "lastName", "Smith", "email", email,
                "initialPassword", PASSWORD, "accountRole", "SCOREKEEPER");
    }

    private static String email() {
        return UUID.randomUUID() + "@scorekeepers.test";
    }
}
