package com.wykko.wykko_app_api.model.dto;

import java.time.Instant;

import com.wykko.wykko_app_api.model.entity.EventEntry;

public record EventEntryResponse(
    Long eventEntryId,
    Long eventId,
    Long registrationId,
    String firstName,
    String lastName,
    Instant createdAt
) {
    public static EventEntryResponse from(EventEntry entry){
        return new EventEntryResponse(
            entry.getId(),
            entry.getEvent().getId(),
            entry.getRegistration().getId(),
            entry.getRegistration().getFirstName(),
            entry.getRegistration().getLastName(),
            entry.getCreatedAt());
    }
}