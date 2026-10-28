package com.wykko.wykko_app_api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;

import com.wykko.wykko_app_api.model.dto.CreateAccountRequest;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.UserRepository;

import jakarta.validation.Validation;

class CredentialTests {
    @Test
    void hashesHaveIndependentSaltsAndOnlyCorrectPasswordsMatch() {
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        String first = encoder.encode("same password");
        String second = encoder.encode("same password");
        assertThat(first).startsWith("{bcrypt}$2a$10$").isNotEqualTo(second);
        assertThat(encoder.matches("same password", first)).isTrue();
        assertThat(encoder.matches("same password", second)).isTrue();
        assertThat(encoder.matches("wrong", first)).isFalse();
    }

    @Test
    void passwordLimitsCountUtf8BytesAndNeverTruncate() {
        assertThat(UserService.validPassword("x".repeat(72))).isTrue();
        assertThat(UserService.validPassword("é".repeat(36))).isTrue();
        for (String invalid : new String[]{"", " ", "x".repeat(73), "é".repeat(37), "a\0b"}) {
            assertThat(UserService.validPassword(invalid)).isFalse();
        }
        assertThat(UserService.validPassword(null)).isFalse();
    }

    @Test
    void duplicateConstraintRacesAreNotConvertedToSuccess() {
        var repository = mock(UserRepository.class);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new UserService(repository, PasswordEncoderFactories.createDelegatingPasswordEncoder(), factory.getValidator());
            when(repository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate email"));
            assertThatThrownBy(() -> service.createAccount(new CreateAccountRequest("A", "B", "race@example.com",
                    AccountRole.ADMIN, "password"))).isInstanceOf(DataIntegrityViolationException.class);
        }
    }
}
