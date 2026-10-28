package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.CreateAccountRequest;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import org.junit.jupiter.api.Test;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import static org.assertj.core.api.Assertions.assertThat;

class NonDemoAuthTests extends SessionHttpTestSupport {
    @Test
    void realAccountsAuthenticateWithoutDemoAndBasicAloneNeverAuthenticates() throws Exception {
        var account = account(AccountRole.SCOREKEEPER);
        var browser = browser();
        assertThat(browser.login(account.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        assertThat(browser.get("/auth/me").statusCode()).isEqualTo(200);
        String basic = Base64.getEncoder().encodeToString((account.getEmail() + ":" + PASSWORD).getBytes());
        var result = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/auth/me"))
                .header("Authorization", "Basic " + basic).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(result.statusCode()).isEqualTo(401);
        assertThat(result.headers().firstValue("WWW-Authenticate")).isEmpty();
    }

    @Test
    void missingCredentialsAndWrongPasswordsHaveTheSameFailureAndSampleUsersCannotLogin() throws Exception {
        var account = account(AccountRole.ADMIN);
        var browser = browser();
        String token = browser.csrf();
        var wrong = browser.login(account.getEmail(), "wrong", token);
        for (String email : new String[]{"unknown@example.com", "alex.morgan@example.com", "admin@wykko.example", "scorekeeper@wykko.example"}) {
            var result = browser.login(email, PASSWORD, token);
            assertThat(result.statusCode()).isEqualTo(401);
            assertThat(result.body()).isEqualTo(wrong.body());
        }
        assertThat(browser.login(account.getEmail(), "x".repeat(73), token).statusCode()).isEqualTo(401);
        assertThat(browser.login("unknown@example.com", "x".repeat(73), token).statusCode()).isEqualTo(401);
        account.setPasswordHash("unsupported-hash");
        users.save(account);
        assertThat(browser.login(account.getEmail(), PASSWORD, token).statusCode()).isEqualTo(401);
        assertThat(browser.get("/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void demoMarkersAndReservedIdentitiesRejectLoginAndPreviouslyCreatedSessions() throws Exception {
        var account = account(AccountRole.ADMIN);
        var browser = browser();
        assertThat(browser.login(account.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        account.setDemoAccount(true);
        users.save(account);
        assertThat(browser.get("/auth/me").statusCode()).isEqualTo(401);
        assertThat(browser.login(account.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(401);
        for (String email : new String[]{"admin@wykko.example", "scorekeeper@wykko.example"}) {
            User demo = User.builder().firstName("Demo").lastName("Persisted").accountRole(AccountRole.ADMIN).email(email).build();
            demo.setPasswordHash(account.getPasswordHash());
            demo.setDemoAccount(true);
            users.save(demo);
            assertThat(browser.login(email, PASSWORD, browser.csrf()).statusCode()).isEqualTo(401);
        }
    }

    @Test
    void administratorCreatesAccountsAndScorekeepersCannot() throws Exception {
        var admin = account(AccountRole.ADMIN);
        var browser = browser();
        assertThat(browser.login(admin.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        String token = browser.csrf();
        String email = java.util.UUID.randomUUID() + "@example.com";
        String body = json.writeValueAsString(new CreateAccountRequest("New", "Person", email, AccountRole.SCOREKEEPER, PASSWORD));
        var created = browser.send("POST", "/users", body, "application/json", token);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(node(created).path("email").asString()).isEqualTo(email);
        assertThat(created.body()).doesNotContain("password", PASSWORD, "initialPassword");
        assertThat(users.findByEmail(email)).hasValueSatisfying(user -> {
            assertThat(user.isDemoAccount()).isFalse();
            assertThat(user.getPasswordHash()).startsWith("{bcrypt}").isNotEqualTo(PASSWORD);
        });
        assertThat(browser.send("POST", "/users", body, "application/json", token).statusCode()).isEqualTo(409);
        var scorekeeper = browser();
        assertThat(scorekeeper.login(email, PASSWORD, scorekeeper.csrf()).statusCode()).isEqualTo(200);
        assertThat(scorekeeper.send("POST", "/users", body, "application/json", scorekeeper.csrf()).statusCode()).isEqualTo(403);
        assertThat(scorekeeper.get("/users").statusCode()).isEqualTo(403);
    }

    @Test
    void accountCreationRejectsInvalidInputsAndPreservesExactEmailMatching() throws Exception {
        var admin = account(AccountRole.ADMIN);
        var browser = browser();
        browser.login(admin.getEmail(), PASSWORD, browser.csrf());
        String token = browser.csrf();
        for (String body : new String[]{"{}", "null", "{", "{\"accountRole\":\"SUPERUSER\"}",
                json.writeValueAsString(new CreateAccountRequest(" ", "Person", "valid@example.com", AccountRole.ADMIN, PASSWORD)),
                json.writeValueAsString(new CreateAccountRequest("New", "Person", "invalid", AccountRole.ADMIN, PASSWORD)),
                json.writeValueAsString(new CreateAccountRequest("New", "Person", "valid@example.com", null, PASSWORD)),
                json.writeValueAsString(new CreateAccountRequest("New", "Person", "valid@example.com", AccountRole.ADMIN, "é".repeat(37))),
                json.writeValueAsString(new CreateAccountRequest("New", "Person", "valid@example.com", AccountRole.ADMIN, "x".repeat(73))),
                json.writeValueAsString(new CreateAccountRequest("New", "Person", "admin@wykko.example", AccountRole.ADMIN, PASSWORD)),
                json.writeValueAsString(new CreateAccountRequest("New", "Person", "scorekeeper@wykko.example", AccountRole.ADMIN, PASSWORD))}) {
            assertThat(browser.send("POST", "/users", body, "application/json", token).statusCode()).as(body).isEqualTo(400);
        }
        String email = "Case-" + java.util.UUID.randomUUID() + "@example.com";
        for (String address : new String[]{email, email.toLowerCase()}) {
            String body = json.writeValueAsString(new CreateAccountRequest("New", "Person", address, AccountRole.ADMIN, PASSWORD));
            assertThat(browser.send("POST", "/users", body, "application/json", token).statusCode()).isEqualTo(201);
        }
        var other = browser();
        assertThat(other.login(" " + email, PASSWORD, other.csrf()).statusCode()).isEqualTo(401);
    }

    @Test
    void competingRequestsForTheSameEmailReturnOneCreatedAndOneConflict() throws Exception {
        var admin = account(AccountRole.ADMIN);
        var browser = browser();
        assertThat(browser.login(admin.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        String token = browser.csrf();
        String body = json.writeValueAsString(new CreateAccountRequest("New", "Account",
                java.util.UUID.randomUUID() + "@race.test", AccountRole.SCOREKEEPER, PASSWORD));
        var ready = new java.util.concurrent.CountDownLatch(2);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> create = () -> {
                ready.countDown();
                if (!ready.await(5, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Concurrent requests did not start");
                return browser.send("POST", "/users", body, "application/json", token).statusCode();
            };
            var first = executor.submit(create);
            var second = executor.submit(create);
            assertThat(java.util.List.of(first.get(), second.get())).containsExactlyInAnyOrder(201, 409);
        }
    }

}
