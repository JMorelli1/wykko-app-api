package com.wykko.wykko_app_api.model.dto;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.model.enums.ResultState;

public record EventResponse(
    Long eventId,
    Long tournamentId,
    Integer entryCount,
    List<EventEntryResponse> entries,
    String name,
    int judgeCount,
    EventStatus status,
    ResultState resultState,
    Long scorekeeperId,
    RingResponse ring,
    Instant createdAt
) {
    public static EventResponse from(Event event) {
        return new EventResponse(
            event.getId(),
            event.getTournament().getId(),
            event.getEntries().size(),
            event.getEntries().stream().map(EventEntryResponse::from).toList(),
            event.getName(),
            event.getJudgeCount(),
            event.getStatus(),
            event.getResultState(),
            Objects.isNull(event.getScorekeeper()) ? null : event.getScorekeeper().getId(),
            event.getRing() == null ? null : RingResponse.from(event.getRing()),
            event.getCreatedAt());
    }
}
