package com.wykko.wykko_app_api.model.enums;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public enum AccountRole {
    ADMIN(Set.of(
        "users:read",
        "users:create",
        "users:manage",
        "tournaments:manage",
        "tournaments:read",
        "competitors:read",
        "competitors:manage",
        "rings:read",
        "rings:manage",
        "scores:write",
        "scores:calculate",
        "scores:post",
        "scores:unpost"
    )),
    SCOREKEEPER(Set.of(
        "tournaments:read",
        "competitors:read",
        "rings:read",
        "scores:write",
        "scores:calculate",
        "scores:post",
        "scores:unpost"
    ));
    
    private final Set<String> permissions;

    AccountRole(Set<String> permissions) {
        this.permissions = permissions;
    }

    public List<String> getPermissions() {
        return this.permissions.stream().sorted().toList();
    }

    public String getName(){
        return this.name().toLowerCase(Locale.ROOT);
    }
}
