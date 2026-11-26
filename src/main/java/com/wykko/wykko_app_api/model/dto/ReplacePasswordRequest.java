package com.wykko.wykko_app_api.model.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.wykko.wykko_app_api.exception.UserApiException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

public record ReplacePasswordRequest(
        @JsonDeserialize(using = RequiredStringDeserializer.class)
        @NotBlank @Size(max = 72) String password) {

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw UserApiException.invalid(field, "This field is unsupported.");
    }

    @Override
    public String toString() {
        return "ReplacePasswordRequest[credentials redacted]";
    }
}
