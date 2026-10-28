package com.wykko.wykko_app_api.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;

import com.wykko.wykko_app_api.model.dto.SessionSettings;
import com.wykko.wykko_app_api.security.SessionLifetime;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SessionSettings.class)
public class SessionConfig {
    @Bean
    public Clock authenticationClock() { return Clock.systemUTC(); }

    @Bean
    @ConditionalOnWebApplication
    public CookieSerializer cookieSerializer(SessionSettings settings, Clock clock) {
        DefaultCookieSerializer serializer = new DefaultCookieSerializer() {
            @Override
            public void writeCookieValue(CookieValue value) {
                // Deletion remains Max-Age=0. Anonymous CSRF cookies are browser-session cookies.
                if (!value.getCookieValue().isEmpty()) {
                    var session = value.getRequest().getSession(false);
                    if (session != null && session.getAttribute(SessionLifetime.EXPIRES_AT) instanceof Instant expiry) {
                        Duration remaining = Duration.between(clock.instant(), expiry);
                        long seconds = remaining.toSeconds() + (remaining.getNano() == 0 ? 0 : 1);
                        value.setCookieMaxAge((int) Math.max(0, seconds));
                    }
                }
                super.writeCookieValue(value);
            }
        };
        serializer.setCookieName(settings.cookieName());
        serializer.setCookiePath("/");
        serializer.setUseHttpOnlyCookie(true);
        serializer.setUseSecureCookie(settings.secure());
        serializer.setSameSite("Lax");
        return serializer;
    }
}
