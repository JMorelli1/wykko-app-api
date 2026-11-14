package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.annotation.NoNullChar;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateRingRequest(
    @NoNullChar
    @NotBlank(message = "name is required")
    @Size(max = 255, message = "name must be at most 255 characters")
    String name,
    @NoNullChar
    @Size(max = 255, message = "location must be at most 255 characters")
    String location
) {}
