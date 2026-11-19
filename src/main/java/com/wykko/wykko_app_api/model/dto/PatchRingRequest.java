package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.annotation.NoNullChar;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Null and omitted fields preserve the existing value.
public record PatchRingRequest(
    @NoNullChar
    @Pattern(regexp = "(?s).*\\S.*", message = "name must not be blank")
    @Size(max = 255, message = "name must be at most 255 characters")
    String name,
    @NoNullChar
    @Size(max = 255, message = "location must be at most 255 characters")
    String location
) {}
