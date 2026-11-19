package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.enums.EventStatus;

import java.time.Instant;
import java.util.Objects;

public record EventResponse(
    Long eventId,
    Long tournamentId,
    String name,
    int judgeCount,
    EventStatus status,
    Long scorekeeperId,
    Instant createdAt
) {
    public static EventResponse from(Event event) {
        return new EventResponse(
            event.getId(),
            event.getTournament().getId(),
            event.getName(),
            event.getJudgeCount(),
            event.getStatus(),
            Objects.isNull(event.getScorekeeper()) ? null : event.getScorekeeper().getId(),
            event.getCreatedAt());
    }
}
