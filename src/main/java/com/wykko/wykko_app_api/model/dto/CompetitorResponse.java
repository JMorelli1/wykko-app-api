package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.Competitor;

public record CompetitorResponse(
    Long registrationId,
    Long tournamentId,
    String firstName,
    String lastName
) {
    public static CompetitorResponse from(Competitor competitor) {
        return new CompetitorResponse(
            competitor.getId(),
            competitor.getTournament().getId(),
            competitor.getFirstName(),
            competitor.getLastName()
        );
    }
}
