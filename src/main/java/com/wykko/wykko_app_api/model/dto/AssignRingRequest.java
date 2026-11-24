package com.wykko.wykko_app_api.model.dto;

import jakarta.validation.constraints.NotNull;

public record AssignRingRequest (
    @NotNull
    Long eventId,
    @NotNull
    Long ringId
){}
