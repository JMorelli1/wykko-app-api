package com.wykko.wykko_app_api;

import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.repository.CompetitorRegistrationRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class CompetitorAuthorizationIntegrationTests extends SessionHttpTestSupport {
    @Autowired private CompetitorRegistrationRepository registrations;
    @Autowired private TournamentRepository tournaments;

    private static final String TOURNAMENT = """
        {"name":"Fall Classic","venue":"Kennesaw","startTimestamp":"2026-12-01T10:00:00Z"}
        """;
    private static final String VALID = """
        {"firstName":"Casey","lastName":"Brooks","email":"casey@example.com"}
        """;

    @AfterEach void clean() { registrations.deleteAll(); tournaments.deleteAll(); }
    private Browser signedIn(AccountRole role) throws Exception {
        User account = account(role);
        Browser b = browser();
        assertThat(b.login(account.getEmail(), PASSWORD, b.csrf()).statusCode()).isEqualTo(200);
        return b;
    }
    private long tournament(Browser admin) throws Exception {
        return node(admin.send("POST", "/tournaments", TOURNAMENT, "application/json", admin.csrf()))
                .path("id").asLong();
    }
    private HttpResponse<String> send(Browser b, String method, String path, String body) throws Exception {
        return b.send(method, path, body, "application/json", b.csrf());
    }

    @Test void fullRegistrationLifecycleScopedToOneTournament() throws Exception {
        Browser admin = signedIn(AccountRole.ADMIN);
        long tid = tournament(admin), other = tournament(admin);
        String path = "/tournaments/" + tid + "/competitors";
        assertThat(node(admin.get(path)).size()).isZero();
        HttpResponse<String> created = send(admin, "POST", path, VALID);
        assertThat(created.statusCode()).isEqualTo(201);
        long id = node(created).path("registrationId").asLong();
        assertThat(node(created).path("email").asString()).isEqualTo("casey@example.com");
        assertThat(node(admin.get(path)).size()).isEqualTo(1);
        assertThat(node(admin.get(path + "/" + id)).path("firstName").asString()).isEqualTo("Casey");
        assertThat(admin.get("/tournaments/" + other + "/competitors/" + id).statusCode()).isEqualTo(404);
        assertThat(admin.get("/tournaments/" + other + "/competitors").body()).isEqualTo("[]");
        HttpResponse<String> changed = send(admin, "PATCH", path + "/" + id,
                """
                {"firstName":"Casey","lastName":"Smith","email":"new@example.com"}
                """);
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(node(changed).path("lastName").asString()).isEqualTo("Smith");
        assertThat(send(admin, "DELETE", "/tournaments/" + other + "/competitors/" + id, null).statusCode()).isEqualTo(404);
        assertThat(send(admin, "DELETE", path + "/" + id, null).statusCode()).isEqualTo(204);
        assertThat(node(admin.get(path)).size()).isZero();
    }

    @Test void registrationAndEditingWorkWithoutAnEmail() throws Exception {
        Browser admin = signedIn(AccountRole.ADMIN);
        long tid = tournament(admin);
        String path = "/tournaments/" + tid + "/competitors";
        HttpResponse<String> created = send(admin, "POST", path,
                """
                {"firstName":"Taylor","lastName":"Chen"}
                """);
        assertThat(created.statusCode()).isEqualTo(201);
        long id = node(created).path("registrationId").asLong();
        assertThat(node(created).path("email").isNull()).isTrue();
        assertThat(node(admin.get(path)).get(0).path("email").isNull()).isTrue();

        HttpResponse<String> edited = send(admin, "PATCH", path + "/" + id,
                """
                {"firstName":"Taylor","lastName":"Reed"}
                """);
        assertThat(edited.statusCode()).isEqualTo(200);
        assertThat(node(edited).path("lastName").asString()).isEqualTo("Reed");
        assertThat(node(edited).path("email").isNull()).isTrue();
    }

    @Test void editingNamesPreservesPreviouslySavedEmail() throws Exception {
        Browser admin = signedIn(AccountRole.ADMIN);
        long tid = tournament(admin);
        String path = "/tournaments/" + tid + "/competitors";
        long id = node(send(admin, "POST", path, VALID)).path("registrationId").asLong();
        HttpResponse<String> edited = send(admin, "PATCH", path + "/" + id,
                """
                {"firstName":"Casey","lastName":"Reed"}
                """);
        assertThat(edited.statusCode()).isEqualTo(200);
        assertThat(node(edited).path("email").asString()).isEqualTo("casey@example.com");
    }

    @Test void invalidFormsAndUnknownIdsHaveHelpfulErrors() throws Exception {
        Browser admin = signedIn(AccountRole.ADMIN);
        long id = tournament(admin);
        String path = "/tournaments/" + id + "/competitors";
        HttpResponse<String> rejected = send(admin, "POST", path,
                """
                {"firstName":" ","lastName":"","email":"not-an-email"}
                """);
        assertThat(rejected.statusCode()).isEqualTo(400);
        assertThat(node(rejected).path("code").asString()).isEqualTo("INVALID_INPUT");
        assertThat(node(rejected).path("fields").size()).isEqualTo(3);
        assertThat(admin.get(path + "/999999").statusCode()).isEqualTo(404);
        assertThat(admin.get("/tournaments/999999/competitors").statusCode()).isEqualTo(404);
        assertThat(registrations.count()).isZero();
    }

    @Test void otherAdministratorCanManageButScorekeeperCannot() throws Exception {
        Browser first = signedIn(AccountRole.ADMIN);
        long id = tournament(first);
        Browser second = signedIn(AccountRole.ADMIN);
        Browser scorekeeper = signedIn(AccountRole.SCOREKEEPER);
        String path = "/tournaments/" + id + "/competitors";
        assertThat(send(second, "POST", path, VALID).statusCode()).isEqualTo(201);
        assertThat(node(second.get(path)).size()).isEqualTo(1);
        assertThat(scorekeeper.get(path).statusCode()).isEqualTo(403);
        assertThat(send(scorekeeper, "POST", path, VALID).statusCode()).isEqualTo(403);
        assertThat(send(scorekeeper, "DELETE", path + "/1", null).statusCode()).isEqualTo(403);
        assertThat(browser().get(path).statusCode()).isEqualTo(401);
    }

    @Test void modifyingWithoutCsrfCannotChangeRegistrations() throws Exception {
        Browser admin = signedIn(AccountRole.ADMIN);
        String path = "/tournaments/" + tournament(admin) + "/competitors";
        assertThat(admin.send("POST", path, VALID, "application/json", null).statusCode()).isEqualTo(403);
        assertThat(registrations.count()).isZero();
    }
}
