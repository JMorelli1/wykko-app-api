package com.wykko.wykko_app_api.model.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.wykko.wykko_app_api.exception.UserApiException;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public record PatchUserRequest(
        @JsonDeserialize(using = RequiredStringDeserializer.class)
        @NotBlank @Size(max = 100) String firstName,
        @JsonDeserialize(using = RequiredStringDeserializer.class)
        @NotBlank @Size(max = 100) String lastName,
        @JsonDeserialize(using = RequiredStringDeserializer.class)
        @NotBlank @Email @Size(max = 255) String email) {

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw UserApiException.invalid(field, "This field cannot be updated.");
    }
}
