package com.wykko.wykko_app_api.model.dto;

import java.time.Instant;

public record EventEntryResponse(
    Long eventEntryId,
    Long eventId,
    Long registrationId,
    String firstName,
    String lastName,
    Instant createdAt
) {}