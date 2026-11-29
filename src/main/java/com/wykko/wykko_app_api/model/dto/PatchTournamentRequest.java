package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.annotation.NoNullChar;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record PatchTournamentRequest(
        @NoNullChar
        @Pattern(regexp = "(?s).*\\S.*", message = "Tournament name must not be blank")
        @Size(max = 255, message = "Tournament name must be at most 255 characters")
        String name,
        @NoNullChar
        @Pattern(regexp = "(?s).*\\S.*", message = "Tournament venue must not be blank")
        @Size(max = 255, message = "Tournament venue must be at most 255 characters")
        String venue
//        String venue,
//        String startTimestamp

) {}
