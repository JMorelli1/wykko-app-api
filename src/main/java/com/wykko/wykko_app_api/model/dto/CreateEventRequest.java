package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.annotation.NoNullChar;
import com.wykko.wykko_app_api.annotation.Odd;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateEventRequest(
    @NoNullChar
    @NotBlank
    @Size(max = 255, message = "name must be at most 255 characters")
    String name,
    @NotNull
    @Positive
    @Odd
    Integer judgeCount
) {}
