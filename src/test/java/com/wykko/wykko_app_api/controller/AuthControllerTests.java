package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.security.SessionLifetime;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.session.SessionRepository;
import org.springframework.session.Session;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import static org.assertj.core.api.Assertions.assertThat;

class AuthControllerTests extends SessionHttpTestSupport {
    @Autowired SessionRepository<?> sessions;

    @Test
    void loginRotatesCookiePersistsAcrossClientsAndSerializesOnlyCredentialFreeIdentity() throws Exception {
        var account = account(AccountRole.ADMIN);
        var browser = browser();
        String token = browser.csrf();
        String anonymousCookie = browser.cookieHeader();
        var login = browser.login(account.getEmail(), PASSWORD, token);
        assertThat(login.statusCode()).isEqualTo(200);
        String cookie = browser.cookieHeader();
        assertThat(cookie).isNotEqualTo(anonymousCookie);
        assertThat(login.headers().allValues("Set-Cookie")).anySatisfy(value -> {
            assertThat(value).contains("HttpOnly", "SameSite=Lax", "Path=/", "Max-Age=28800");
            assertThat(value).doesNotContain("Secure", "Domain=");
        });
        assertThat(node(login).path("accountRole").asString()).isEqualTo("admin");
        assertThat(node(login).path("permissions")).hasSize(AccountRole.SCOREKEEPER.getPermissions().size() + 1);
        assertThat(node(login).path("permissions").toString()).contains("competitors:manage");
        assertThat(node(login).path("expiresAt").asString()).isEqualTo(clock.instant().plus(Duration.ofHours(8)).toString());
        assertThat(login.body()).doesNotContain(PASSWORD, account.getPasswordHash(), "password");
        assertThat(replay(anonymousCookie, "/auth/me").statusCode()).isEqualTo(401);
        // A new HTTP client sends only the saved cookie, just as a reopened browser would.
        var restored = replay(cookie, "/auth/me");
        assertThat(restored.statusCode()).isEqualTo(200);
        assertThat(node(restored).path("id").asLong()).isEqualTo(account.getId());
        assertThat(restored.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(restored.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");

        String id = sessionId(cookie);
        Session stored = sessions.findById(id);
        SecurityContext context = stored.getAttribute("SPRING_SECURITY_CONTEXT");
        assertThat(context.getAuthentication().getPrincipal()).isInstanceOf(AccountPrincipal.class);
        assertThat(context.getAuthentication().getCredentials()).isNull();
        assertThat(stored.getAttributeNames()).doesNotContain("SPRING_SECURITY_LAST_EXCEPTION");
        var serialized = jdbc.queryForList("SELECT attribute_bytes FROM spring_session_attributes", byte[].class);
        for (byte[] bytes : serialized) {
            String raw = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
            assertThat(raw).doesNotContain(PASSWORD, account.getPasswordHash(), "LoginAccount", "passwordHash");
        }
        assertThat(replay(cookie, "/users").body()).doesNotContain("password", account.getPasswordHash());
    }

    @Test
    void activityNeverExtendsEightHoursAndExpiredCookieCannotBeReplayed() throws Exception {
        for (boolean active : new boolean[]{false, true}) {
            var browser = browser();
            var account = account(AccountRole.ADMIN);
            assertThat(browser.login(account.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
            String cookie = browser.cookieHeader();
            Instant deadline = clock.instant().plus(Duration.ofHours(8));
            if (active) {
                for (int hour = 1; hour < 8; hour++) {
                    clock.now = deadline.minus(Duration.ofHours(8 - hour));
                    assertThat(replay(cookie, "/auth/me").statusCode()).isEqualTo(200);
                    assertThat(node(replay(cookie, "/auth/me")).path("expiresAt").asString()).isEqualTo(deadline.toString());
                }
            }
            clock.now = deadline.minusSeconds(1);
            assertThat(replay(cookie, "/auth/me").statusCode()).isEqualTo(200);
            // JDBC idle expiry uses wall time; the record still exists when absolute expiry is enforced.
            assertThat(sessions.findById(sessionId(cookie))).isNotNull();
            clock.now = deadline;
            assertThat(replay(cookie, "/auth/me").statusCode()).isEqualTo(401);
            assertThat(sessions.findById(sessionId(cookie))).isNull();
            clock.now = deadline.plusSeconds(1);
            assertThat(replay(cookie, "/auth/me").statusCode()).isEqualTo(401);
        }
    }

    @Test
    void csrfProtectsLoginCreationAndLogoutAndTokensRotateAfterLogin() throws Exception {
        var account = account(AccountRole.ADMIN);
        var browser = browser();
        String anonymous = browser.csrf();
        for (String badToken : new String[]{null, "incorrect"}) {
            var rejected = browser.login(account.getEmail(), PASSWORD, badToken);
            assertThat(rejected.statusCode()).isEqualTo(403);
            assertThat(node(rejected).path("code").asString()).isEqualTo("INVALID_CSRF");
        }
        var formTokenOnly = browser.send("POST", "/auth/login", "email=" + encode(account.getEmail())
                + "&password=" + encode(PASSWORD) + "&_csrf=" + encode(anonymous), "application/x-www-form-urlencoded", null);
        assertThat(formTokenOnly.statusCode()).isEqualTo(403);
        assertThat(browser.login(account.getEmail(), PASSWORD, anonymous).statusCode()).isEqualTo(200);
        String cookie = browser.cookieHeader();
        for (String badToken : new String[]{null, "incorrect", anonymous}) {
            assertThat(browser.send("POST", "/users", "{}", "application/json", badToken).statusCode()).isEqualTo(403);
            assertThat(browser.send("POST", "/auth/logout", null, null, badToken).statusCode()).isEqualTo(403);
            assertThat(replay(cookie, "/auth/me").statusCode()).isEqualTo(200);
        }
        assertThat(browser.get("/auth/logout").statusCode()).isEqualTo(403);
        assertThat(replay(cookie, "/auth/me").statusCode()).isEqualTo(200);
        var logout = browser.send("POST", "/auth/logout", null, null, browser.csrf());
        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(logout.headers().allValues("Set-Cookie")).anySatisfy(value -> assertThat(value).contains("SESSION=", "Max-Age=0", "Path=/"));
        assertThat(sessions.findById(sessionId(cookie))).isNull();
        assertThat(replay(cookie, "/auth/me").statusCode()).isEqualTo(401);
        assertThat(browser.login(account.getEmail(), PASSWORD, anonymous).statusCode()).isEqualTo(403);
        assertThat(browser.login(account.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
    }

    @Test
    void rolesRefreshDeletedAccountsLoseAccessAndUnlistedRoutesStayDenied() throws Exception {
        var account = account(AccountRole.ADMIN);
        var browser = browser();
        assertThat(browser.login(account.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        assertThat(browser.get("/users").statusCode()).isEqualTo(200);
        assertThat(browser.get("/future-endpoint").statusCode()).isEqualTo(403);
        assertThat(browser.get("/login").statusCode()).isEqualTo(403);
        account.setAccountRole(AccountRole.SCOREKEEPER);
        users.save(account);
        assertThat(browser.get("/users").statusCode()).isEqualTo(403);
        assertThat(node(browser.get("/auth/me")).path("accountRole").asString()).isEqualTo("scorekeeper");
        users.deleteById(account.getId());
        assertThat(browser.get("/auth/me").statusCode()).isEqualTo(401);
    }

    @Test
    void missingOrMalformedExpiryFailsClosed() throws Exception {
        for (Object metadata : new Object[]{"invalid", Instant.EPOCH}) {
            var account = account(AccountRole.ADMIN);
            var browser = browser();
            assertThat(browser.login(account.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
            editSession(sessions, browser.cookieHeader(), stored -> stored.setAttribute(SessionLifetime.EXPIRES_AT, metadata));
            assertThat(browser.get("/auth/me").statusCode()).isEqualTo(401);
        }
        var account = account(AccountRole.ADMIN);
        var browser = browser();
        browser.login(account.getEmail(), PASSWORD, browser.csrf());
        editSession(sessions, browser.cookieHeader(), stored -> stored.removeAttribute(SessionLifetime.AUTHENTICATED_AT));
        assertThat(browser.get("/auth/me").statusCode()).isEqualTo(401);
    }

    private <S extends Session> void editSession(SessionRepository<S> repository, String cookie,
                                                java.util.function.Consumer<S> edit) {
        S session = repository.findById(sessionId(cookie));
        edit.accept(session);
        repository.save(session);
    }

    private String sessionId(String cookie) {
        return new String(Base64.getDecoder().decode(cookie.substring(cookie.indexOf('=') + 1)), java.nio.charset.StandardCharsets.UTF_8);
    }
}
