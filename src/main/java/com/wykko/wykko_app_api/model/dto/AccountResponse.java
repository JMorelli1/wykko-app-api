package com.wykko.wykko_app_api.model.dto;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.security.AccountPrincipal;

public record AccountResponse(Long id, String firstName, String lastName, String email,
                              String accountRole, List<String> permissions, Date createdAt) {
    public static AccountResponse from(User user) {
        return new AccountResponse(
            user.getId(),
            user.getFirstName(),
            user.getLastName(),
            user.getEmail(),
            user.getAccountRole().getName(),
            user.getAccountRole().getPermissions(),
            user.getCreatedAt());
    }

    public record CurrentAccount(Long id, String firstName, String lastName, String email,
                                 String accountRole, List<String> permissions, Instant expiresAt) {
        public static CurrentAccount from(AccountPrincipal account, Instant expiresAt) {
            return new CurrentAccount(
                account.id(),
                account.firstName(),
                account.lastName(),
                account.email(),
                account.accountRole().getName(),
                account.accountRole().getPermissions(),
                expiresAt);
        }
    }
}
