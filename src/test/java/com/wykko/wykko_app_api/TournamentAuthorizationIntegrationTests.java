package com.wykko.wykko_app_api;
 
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
 
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
 
import static org.assertj.core.api.Assertions.assertThat;
 
/**
 * Real HTTP through SecurityConfig, sessions and CSRF (same support class as the other integration
 * tests). Accounts are created with account(...), so no demo profile is needed.
 */
class TournamentAuthorizationIntegrationTests extends SessionHttpTestSupport {
    private static final String VALID = """
            {"name": "Sunshine Classic", "venue": "Jinks Middle School", "startTimestamp": "2026-09-12T10:00:00-05:00"}
            """;
    private static final String BLANK_NAME = """
            {"name": "  ", "venue": "Jinks Middle School", "startTimestamp": "2026-09-12T10:00:00-05:00"}
            """;
 
    @Autowired
    private TournamentRepository tournaments;
 
    @BeforeEach
    void cleanTournaments() {
        tournaments.deleteAll();
    }
 
    private Browser signedInAs(AccountRole role) throws Exception {
        User user = account(role);
        Browser browser = browser();
        assertThat(browser.login(user.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        return browser;
    }
 
    /** Fetches a fresh CSRF token first: the token is tied to the current session, which login replaces. */
    private HttpResponse<String> post(Browser browser, String body) throws Exception {
        return browser.send("POST", "/tournaments", body, "application/json", browser.csrf());
    }
 
    private String code(HttpResponse<String> response) {
        return node(response).path("code").asString();
    }
 
    // ---- administrators ----
 
    @Test
    void anAdministratorCanCreateListAndRetrieveATournament() throws Exception {
        Browser admin = signedInAs(AccountRole.ADMIN);
 
        HttpResponse<String> created = post(admin, VALID);
        assertThat(created.statusCode()).isEqualTo(201);
        long id = node(created).path("tournamentId").asLong();
        assertThat(created.headers().firstValue("Location")).contains("/tournaments/" + id);
        assertThat(node(created).path("name").asString()).isEqualTo("Sunshine Classic");
        assertThat(node(created).path("venue").asString()).isEqualTo("Jinks Middle School");
        // -05:00 on the way in, the same instant in UTC on the way out
        assertThat(node(created).path("startTimestamp").asString()).isEqualTo("2026-09-12T15:00:00Z");
 
        HttpResponse<String> list = admin.get("/tournaments");
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(node(list).size()).isEqualTo(1);
        assertThat(node(list).path(0).path("tournamentId").asLong()).isEqualTo(id);
 
        HttpResponse<String> one = admin.get("/tournaments/" + id);
        assertThat(one.statusCode()).isEqualTo(200);
        assertThat(node(one).path("name").asString()).isEqualTo("Sunshine Classic");
        assertThat(node(one).path("startTimestamp").asString()).isEqualTo("2026-09-12T15:00:00Z");
 
        assertThat(tournaments.findById(id).orElseThrow().getStartTimestamp())
                .isEqualTo(Instant.parse("2026-09-12T15:00:00Z"));
    }
 
    @Test
    void anyAdministratorCanListAndRetrieveTournamentsCreatedByAnotherAdministrator() throws Exception {
        Browser creator = signedInAs(AccountRole.ADMIN);
        long id = node(post(creator, VALID)).path("tournamentId").asLong();
 
        Browser otherAdmin = signedInAs(AccountRole.ADMIN);
 
        HttpResponse<String> list = otherAdmin.get("/tournaments");
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(node(list).size()).isEqualTo(1);
        assertThat(node(list).path(0).path("name").asString()).isEqualTo("Sunshine Classic");
 
        HttpResponse<String> one = otherAdmin.get("/tournaments/" + id);
        assertThat(one.statusCode()).isEqualTo(200);
        assertThat(node(one).path("venue").asString()).isEqualTo("Jinks Middle School");
    }
 
    @Test
    void listingIsEmptyAndAnUnknownTournamentIsNotFound() throws Exception {
        Browser admin = signedInAs(AccountRole.ADMIN);
 
        HttpResponse<String> list = admin.get("/tournaments");
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(node(list).isArray()).isTrue();
        assertThat(node(list).size()).isZero();
 
        HttpResponse<String> missing = admin.get("/tournaments/999999");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(code(missing)).isEqualTo("TOURNAMENT_NOT_FOUND");
    }
 
    @Test
    void invalidInputIsRejectedWithoutSavingATournament() throws Exception {
        Browser admin = signedInAs(AccountRole.ADMIN);
 
        HttpResponse<String> response = post(admin, BLANK_NAME);
 
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(code(response)).isEqualTo("INVALID_INPUT");
        assertThat(node(response).path("fields").path(0).path("field").asString()).isEqualTo("name");
        assertThat(tournaments.count()).isZero();
    }
 
    @Test
    void theSameLocalTimeAtDifferentOffsetsIsStoredAsDifferentInstants() throws Exception {
        Browser admin = signedInAs(AccountRole.ADMIN);
 
        HttpResponse<String> first = post(admin, """
                {"name": "A", "venue": "V", "startTimestamp": "2026-11-01T01:30:00-04:00"}""");
        HttpResponse<String> second = post(admin, """
                {"name": "B", "venue": "V", "startTimestamp": "2026-11-01T01:30:00-05:00"}""");
 
        assertThat(node(first).path("startTimestamp").asString()).isEqualTo("2026-11-01T05:30:00Z");
        assertThat(node(second).path("startTimestamp").asString()).isEqualTo("2026-11-01T06:30:00Z");
    }
 
    @Test
    void aCreateRequestWithoutACsrfTokenIsRejected() throws Exception {
        Browser admin = signedInAs(AccountRole.ADMIN);
 
        HttpResponse<String> response = admin.send("POST", "/tournaments", VALID, "application/json", null);
 
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(code(response)).isEqualTo("INVALID_CSRF");
        assertThat(tournaments.count()).isZero();
    }
 
    @Test
    void administratorsCanActivateAnEmptyTournamentAndBothRolesCanFindIt() throws Exception {
        Browser admin = signedInAs(AccountRole.ADMIN);
        Browser scorekeeper = signedInAs(AccountRole.SCOREKEEPER);
        Browser signedOut = browser();
        var created = post(admin, VALID);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(node(created).path("status").asString()).isEqualTo("SETUP");
        String path = "/tournaments/" + node(created).path("tournamentId").asLong();
        String activate = path + "/activate";

        var forbidden = tournamentAction(scorekeeper, activate);
        assertThat(forbidden.statusCode()).isEqualTo(403);
        assertThat(code(forbidden)).isEqualTo("FORBIDDEN");
        assertThat(tournamentAction(signedOut, activate).statusCode()).isEqualTo(401);
        var missingCsrf = admin.send("POST", activate, null, null, null);
        assertThat(missingCsrf.statusCode()).isEqualTo(403);
        assertThat(code(missingCsrf)).isEqualTo("INVALID_CSRF");
        var missing = tournamentAction(admin, "/tournaments/" + Long.MAX_VALUE + "/activate");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(code(missing)).isEqualTo("TOURNAMENT_NOT_FOUND");
        assertThat(node(admin.get(path)).path("status").asString()).isEqualTo("SETUP");

        var activated = tournamentAction(admin, activate);
        assertThat(activated.statusCode()).isEqualTo(200);
        assertThat(node(activated).path("status").asString()).isEqualTo("ACTIVE");
        var retry = tournamentAction(admin, activate);
        assertThat(retry.statusCode()).isEqualTo(200);
        assertThat(node(retry)).isEqualTo(node(activated));
        for (Browser reader : new Browser[]{admin, scorekeeper}) {
            assertThat(node(reader.get(path))).isEqualTo(node(activated));
            assertThat(node(reader.get("/tournaments"))).containsExactly(node(activated));
        }

        assertThat(tournamentAction(admin, path + "/close").statusCode()).isEqualTo(200);
        var closed = tournamentAction(admin, activate);
        assertThat(closed.statusCode()).isEqualTo(409);
        assertThat(code(closed)).isEqualTo("TOURNAMENT_CLOSED");
        assertThat(node(scorekeeper.get(path)).path("status").asString()).isEqualTo("CLOSED");
    }

    @Test
    void concurrentActivationLeavesOneActiveUntilItCloses() throws Exception {
        Browser firstAdmin = signedInAs(AccountRole.ADMIN);
        Browser secondAdmin = signedInAs(AccountRole.ADMIN);
        String first = "/tournaments/" + node(post(firstAdmin, VALID)).path("tournamentId").asLong();
        String second = "/tournaments/" + node(post(secondAdmin, VALID)).path("tournamentId").asLong();
        String firstToken = firstAdmin.csrf();
        String secondToken = secondAdmin.csrf();
        var start = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstAttempt = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return firstAdmin.send("POST", first + "/activate", null, null, firstToken);
            });
            var secondAttempt = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return secondAdmin.send("POST", second + "/activate", null, null, secondToken);
            });
            var firstResponse = firstAttempt.get(10, TimeUnit.SECONDS);
            var secondResponse = secondAttempt.get(10, TimeUnit.SECONDS);
            assertThat(new int[]{firstResponse.statusCode(), secondResponse.statusCode()})
                    .containsExactlyInAnyOrder(200, 409);

            boolean firstWon = firstResponse.statusCode() == 200;
            assertThat(code(firstWon ? secondResponse : firstResponse)).isEqualTo("ACTIVE_TOURNAMENT_EXISTS");
            String winner = firstWon ? first : second;
            String other = firstWon ? second : first;
            assertThat(node(firstAdmin.get(winner)).path("status").asString()).isEqualTo("ACTIVE");
            assertThat(node(firstAdmin.get(other)).path("status").asString()).isEqualTo("SETUP");

            var closed = tournamentAction(firstAdmin, winner + "/close");
            assertThat(closed.statusCode()).isEqualTo(200);
            assertThat(node(closed).path("status").asString()).isEqualTo("CLOSED");
            var activated = tournamentAction(firstAdmin, other + "/activate");
            assertThat(activated.statusCode()).isEqualTo(200);
            assertThat(node(activated).path("status").asString()).isEqualTo("ACTIVE");
            assertThat(tournamentAction(firstAdmin, other + "/close").statusCode()).isEqualTo(200);
        }
    }

    private HttpResponse<String> tournamentAction(Browser browser, String path) throws Exception {
        return browser.send("POST", path, null, null, browser.csrf());
    }

    // ---- scorekeepers ----
 
    @Test
    void aScorekeeperCannotCreateATournament() throws Exception {
        Browser scorekeeper = signedInAs(AccountRole.SCOREKEEPER);
 
        HttpResponse<String> response = post(scorekeeper, VALID);
 
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(code(response)).isEqualTo("FORBIDDEN");
        assertThat(tournaments.count()).isZero();
 
        // Permissions are checked before the body: an invalid body is still a 403, not a 400.
        assertThat(post(scorekeeper, BLANK_NAME).statusCode()).isEqualTo(403);
    }
 
    @Test
    void aScorekeeperCanListOrRetrieveTournaments() throws Exception {
        Browser admin = signedInAs(AccountRole.ADMIN);
        long id = node(post(admin, VALID)).path("tournamentId").asLong();
        Browser scorekeeper = signedInAs(AccountRole.SCOREKEEPER);
 
        assertThat(scorekeeper.get("/tournaments").statusCode()).isEqualTo(200);
        assertThat(scorekeeper.get("/tournaments/" + id).statusCode()).isEqualTo(200);
    }
 
    // ---- signed out ----
 
    @Test
    void signedOutRequestsAreRejected() throws Exception {
        Browser anonymous = browser();
 
        HttpResponse<String> list = anonymous.get("/tournaments");
        assertThat(list.statusCode()).isEqualTo(401);
        assertThat(code(list)).isEqualTo("UNAUTHENTICATED");
 
        assertThat(anonymous.get("/tournaments/1").statusCode()).isEqualTo(401);
 
        // A valid CSRF token but no login: still rejected, and nothing is saved.
        HttpResponse<String> create = post(anonymous, VALID);
        assertThat(create.statusCode()).isEqualTo(401);
        assertThat(tournaments.count()).isZero();
    }
}