package com.wykko.wykko_app_api.security;

import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Instant;

import com.wykko.wykko_app_api.model.dto.SessionSettings;

public final class SessionLifetime {
    public static final String AUTHENTICATED_AT = "wykko.authenticatedAt";
    public static final String EXPIRES_AT = "wykko.expiresAt";

    private SessionLifetime() {}

    public static void start(HttpSession session, Clock clock, SessionSettings settings) {
        Instant now = clock.instant();
        session.setAttribute(AUTHENTICATED_AT, now);
        session.setAttribute(EXPIRES_AT, now.plus(settings.duration()));
        session.setMaxInactiveInterval((int) settings.duration().toSeconds());
    }

    public static boolean valid(HttpSession session, Clock clock) {
        if (session == null) return false;
        Object authenticatedAt = session.getAttribute(AUTHENTICATED_AT);
        Object expiresAt = session.getAttribute(EXPIRES_AT);
        return authenticatedAt instanceof Instant start && expiresAt instanceof Instant end
                && end.isAfter(start) && !clock.instant().isBefore(start) && clock.instant().isBefore(end);
    }
}
