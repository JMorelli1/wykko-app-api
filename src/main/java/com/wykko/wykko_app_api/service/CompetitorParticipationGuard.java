package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.CompetitorDeleteBlockedException;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.ScoreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CompetitorParticipationGuard {
    private final EventRepository events;
    private final ScoreRepository scores;

    // The caller holds these event locks through registration deletion.
    public void assertDeletionAllowed(Long registrationId) {
        var associated = events.findAllForRegistrationForUpdate(registrationId);
        if (associated.isEmpty()) {
            return;
        }
        if (associated.stream().anyMatch(event -> event.getStatus() == EventStatus.FINISHED)
                || scores.existsByEventIdIn(associated.stream().map(Event::getId).toList())) {
            throw new CompetitorDeleteBlockedException();
        }
    }
}
