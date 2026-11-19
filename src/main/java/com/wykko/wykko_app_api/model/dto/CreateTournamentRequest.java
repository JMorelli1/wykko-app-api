package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.annotation.NoNullChar;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * startTimestamp is a String on purpose: TournamentService parses it so every problem (blank, no offset,
 * impossible date) comes back as the same per-field error. It must be an ISO-8601 date-time WITH an offset,
 * e.g. "2026-09-12T10:00:00-05:00" or "2026-09-12T15:00:00Z".
 */
public record CreateTournamentRequest(
        @NoNullChar
        @NotBlank(message = "name is required")
        @Size(max = 255, message = "name must be at most 255 characters")
        String name,

        @NoNullChar
        @NotBlank(message = "venue is required")
        @Size(max = 255, message = "venue must be at most 255 characters")
        String venue,

        @NotBlank(message = "startTimestamp is required")
        String startTimestamp) {
}
