package com.wykko.wykko_app_api.service;

import org.springframework.stereotype.Component;

/**
 * Extension seam for the event/match module, which is not in the supplied API yet.
 * The current API stores registrations only, so it has no scored entries to inspect.
 * Before accepting event entries, replace this guard with a transactional check that
 * refuses deletion when scores/results exist and cascades unscored associations.
 */
@Component
public class CompetitorParticipationGuard {
    public void assertDeletionAllowed(Long registrationId) {
        // No event/match persistence exists in this snapshot of the API.
    }
}
