package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.Competitor;

public record CompetitorResponse(Long registrationId, Long tournamentId, String firstName, String lastName) {
    public static CompetitorResponse from(Competitor registration) {
        return new CompetitorResponse(
            registration.getId(),
            registration.getTournament().getId(),
            registration.getFirstName(),
            registration.getLastName()
        );
    }
}
