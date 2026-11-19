package com.wykko.wykko_app_api.model.dto;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("app.session")
public record SessionSettings(@DefaultValue("8h") Duration duration,
                              @DefaultValue("SESSION") String cookieName,
                              @DefaultValue("false") boolean secure) {
    public SessionSettings {
        if (duration == null || duration.toSeconds() < 1 || duration.toSeconds() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Session duration must be between one second and Integer.MAX_VALUE seconds");
        }
    }
}
