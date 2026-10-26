package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.enums.AccountRole;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull AccountRole accountRole,
        @NotBlank @Size(max = 72) String initialPassword) {
    @Override
    public String toString() { return "CreateAccountRequest[credentials redacted]"; }
}
