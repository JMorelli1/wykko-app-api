package com.wykko.wykko_app_api.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.session.web.http.CookieSerializer;

import com.wykko.wykko_app_api.config.SessionConfig;
import com.wykko.wykko_app_api.model.dto.SessionSettings;

class SessionLifetimeTests {
    private final Instant now = Instant.parse("2026-10-25T12:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    @Test
    void expiryIsAbsoluteAndInvalidMetadataFailsClosed() {
        var session = new MockHttpSession();
        assertThat(SessionLifetime.valid(session, clock)).isFalse();
        SessionLifetime.start(session, clock, new SessionSettings(Duration.ofHours(8), "SESSION", false));
        assertThat(session.getMaxInactiveInterval()).isEqualTo(28800);
        assertThat(SessionLifetime.valid(session, Clock.fixed(now.plusSeconds(28799), ZoneOffset.UTC))).isTrue();
        assertThat(SessionLifetime.valid(session, Clock.fixed(now.plusSeconds(28800), ZoneOffset.UTC))).isFalse();
        session.setAttribute(SessionLifetime.EXPIRES_AT, "malformed");
        assertThat(SessionLifetime.valid(session, clock)).isFalse();
        session.setAttribute(SessionLifetime.EXPIRES_AT, now.minusSeconds(1));
        assertThat(SessionLifetime.valid(session, clock)).isFalse();
        assertThat(SessionLifetime.valid(null, clock)).isFalse();
    }

    @Test
    void cookiesUseConfiguredSecurityAndOnlyTheRemainingLifetime() {
        for (boolean secure : new boolean[]{false, true}) {
            var request = new MockHttpServletRequest();
            request.getSession().setAttribute(SessionLifetime.EXPIRES_AT, now.plusSeconds(123));
            var response = new MockHttpServletResponse();
            var serializer = new SessionConfig().cookieSerializer(new SessionSettings(Duration.ofHours(8), "WYKKO", secure), clock);
            serializer.writeCookieValue(new CookieSerializer.CookieValue(request, response, "session-id"));
            String cookie = response.getHeader("Set-Cookie");
            assertThat(cookie).contains("WYKKO=", "Max-Age=123", "Path=/", "HttpOnly", "SameSite=Lax").doesNotContain("Domain=");
            assertThat(cookie.contains("Secure")).isEqualTo(secure);
        }
    }

    @Test
    void applicationProfilesBindLocalAndDeploymentCookieSettings() {
        for (String profile : new String[]{"default"}) {
            new WebApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withPropertyValues("spring.profiles.active=" + profile,
                            "DATABASE_URL=jdbc:postgresql://unused/unused", "DATABASE_USERNAME=unused", "DATABASE_PASSWORD=unused")
                    .withUserConfiguration(SessionConfig.class)
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        var settings = context.getBean(SessionSettings.class);
                        assertThat(settings.duration()).isEqualTo(Duration.ofHours(8));
                        var response = new MockHttpServletResponse();
                        context.getBean(CookieSerializer.class).writeCookieValue(new CookieSerializer.CookieValue(
                                new MockHttpServletRequest(), response, "session-id"));
                        assertThat(response.getHeader("Set-Cookie").contains("Secure")).isEqualTo(false);
                    });
        }
    }

}
