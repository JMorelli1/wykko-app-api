package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.annotation.NoNullChar;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCompetitorRequest(
    @NoNullChar
    @NotBlank
    @Size(max = 100, message = "first name must be at most 100 characters")
    String firstName,
    @NoNullChar
    @NotBlank
    @Size(max = 100, message = "last name must be at most 100 characters")
    String lastName
) {}
