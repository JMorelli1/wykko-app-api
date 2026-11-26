package com.wykko.wykko_app_api.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

public record AssignScorekeeperRequest(
        @NotNull Long eventId,
        @JsonProperty(required = true) Long scorekeeperId) {}
