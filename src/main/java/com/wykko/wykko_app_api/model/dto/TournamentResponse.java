package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.enums.TournamentStatus;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

// startTimestamp is always returned in UTC ("2026-09-12T15:00:00Z").
public record TournamentResponse(
    Long tournamentId,
    String name,
    String venue,
    OffsetDateTime startTimestamp,
    TournamentStatus status,
    List<RingResponse> rings,
    List<CompetitorResponse> competitors,
    List<EventResponse> events
) {
    public static TournamentResponse from(Tournament tournament) {
        return new TournamentResponse(
            tournament.getId(),
            tournament.getName(),
            tournament.getVenue(),
            tournament.getStartTimestamp().atOffset(ZoneOffset.UTC),
            tournament.getStatus(),
            tournament.getRings().stream().map(RingResponse::from).toList(),
            tournament.getCompetitors().stream().map(CompetitorResponse::from).toList(),
            tournament.getEvents().stream().map(EventResponse::from).toList()
        );
    }
}
