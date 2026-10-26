package com.wykko.wykko_app_api;

import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("demo")
class DemoAuthorizationIntegrationTests extends SessionHttpTestSupport {
    @Autowired UserDetailsService accounts;
    @Autowired PostgreSQLContainer postgres;

    @Test
    void startupProvisionsHashedDemoAccountsWithWorkingAuthoritiesAndHttpLogin() throws Exception {
        assertThat(users.count()).isEqualTo(2);
        assertThat(users.findByEmail("admin@wykko.example")).hasValueSatisfying(user -> {
            assertThat(user.getId()).isNotNull();
            assertThat(user.getAccountRole()).isEqualTo(AccountRole.ADMIN);
            assertThat(user.isDemoAccount()).isTrue();
            assertThat(user.getPasswordHash()).startsWith("{bcrypt}");
        });
        assertThat(accounts.loadUserByUsername("admin@wykko.example").getAuthorities())
                .extracting("authority").contains("ROLE_ADMIN", "users:read", "users:create");
        assertThat(accounts.loadUserByUsername("scorekeeper@wykko.example").getAuthorities())
                .extracting("authority").contains("ROLE_SCOREKEEPER", "scores:write").doesNotContain("users:read");
        for (String email : new String[]{"admin@wykko.example", "scorekeeper@wykko.example"}) {
            var browser = browser();
            assertThat(browser.login(email, "demo", browser.csrf()).statusCode()).isEqualTo(200);
            assertThat(browser.get("/auth/me").statusCode()).isEqualTo(200);
            assertThat(browser.get("/users").statusCode()).isEqualTo(email.startsWith("admin") ? 200 : 403);
        }
    }

    @Test
    void storedDemoSessionsAndPasswordsAreRejectedAfterStartingWithoutDemoProfile() throws Exception {
        var browser = browser();
        assertThat(browser.login("admin@wykko.example", "demo", browser.csrf()).statusCode()).isEqualTo(200);
        String cookie = browser.cookieHeader();
        // Same database, a new actual server with demo mode disabled.
        try (var context = new SpringApplicationBuilder(WykkoAppApiApplication.class).run(
                "--server.port=0", "--spring.profiles.active=default", "--spring.docker.compose.enabled=false",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword())) {
            int otherPort = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            var response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                    URI.create("http://localhost:" + otherPort + "/auth/me")).header("Cookie", cookie).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(401);
            // Use the new server's anonymous session and real endpoint token for its login request.
            int originalPort = port;
            try {
                port = otherPort;
                var otherBrowser = browser();
                assertThat(otherBrowser.login("admin@wykko.example", "demo", otherBrowser.csrf()).statusCode()).isEqualTo(401);
            } finally {
                port = originalPort;
            }
        }
    }
}
