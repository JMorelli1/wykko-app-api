package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.Event;
import java.time.Instant;

public record EventResponse(Long id, Long tournamentId, String name, String status,
                            Long scorekeeperId, Instant createdAt) {
    public static EventResponse from(Event event) {
        return new EventResponse(event.getId(), event.getTournament().getId(), event.getName(),
                event.getStatus(), event.getScorekeeper() == null ? null : event.getScorekeeper().getId(),
                event.getCreatedAt());
    }
}
