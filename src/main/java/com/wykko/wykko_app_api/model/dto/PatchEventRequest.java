package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.annotation.NoNullChar;
import com.wykko.wykko_app_api.annotation.Odd;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// Null and omitted fields preserve the existing value.
public record PatchEventRequest(
    @NoNullChar
    @Pattern(regexp = "(?s).*\\S.*", message = "name must not be blank")
    @Size(max = 255, message = "name must be at most 255 characters")
    String name,
    @Positive
    @Odd
    Integer judgeCount
) {}
