package com.wykko.wykko_app_api.security;

import java.util.Set;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import com.wykko.wykko_app_api.model.entity.User;

@Component
public class DemoAccounts {
    public static final Set<String> EMAILS = Set.of("admin@wykko.example", "scorekeeper@wykko.example");
    private final boolean enabled;

    // Only enable demo accounts when using the demo profile
    public DemoAccounts(Environment environment) {
        enabled = environment.acceptsProfiles(Profiles.of("demo"));
    }

    public boolean eligible(User user) {
        return enabled || !(user.isDemoAccount() || EMAILS.contains(user.getEmail()));
    }
}
