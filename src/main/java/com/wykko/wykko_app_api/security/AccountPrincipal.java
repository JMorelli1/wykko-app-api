package com.wykko.wykko_app_api.security;

import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.io.Serializable;
import java.security.Principal;
import java.util.Collection;
import java.util.stream.Stream;

/** The only account object persisted in the security context. Never holds credentials. */
public record AccountPrincipal(Long id, String firstName, String lastName, String email,
                               AccountRole accountRole, long credentialVersion) implements Principal, Serializable {
    private static final long serialVersionUID = 1L;

    public AccountPrincipal(Long id, String firstName, String lastName, String email, AccountRole accountRole) {
        this(id, firstName, lastName, email, accountRole, 0);
    }

    public static AccountPrincipal from(User user) {
        return new AccountPrincipal(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getAccountRole(), user.getCredentialVersion());
    }

    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Stream.concat(Stream.of("ROLE_" + accountRole.name()), accountRole.getPermissions().stream())
                .map(SimpleGrantedAuthority::new).toList();
    }

    @Override
    // Use the stable ID for the JDBC principal index (VARCHAR(100)), including for long emails.
    public String getName() { return id.toString(); }
}
