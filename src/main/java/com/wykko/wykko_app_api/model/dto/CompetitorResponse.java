package com.wykko.wykko_app_api.model.dto;

import com.wykko.wykko_app_api.model.entity.CompetitorRegistration;

public record CompetitorResponse(Long registrationId, Long tournamentId, String firstName, String lastName, String email) {
    public static CompetitorResponse from(CompetitorRegistration registration) {
        return new CompetitorResponse(registration.getId(), registration.getTournament().getId(),
                registration.getFirstName(), registration.getLastName(), registration.getEmail());
    }
}
