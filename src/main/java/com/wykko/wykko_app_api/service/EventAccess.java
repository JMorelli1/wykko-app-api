package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.security.AccountPrincipal;

final class EventAccess {
    private EventAccess() {}

    static void requireAssignment(Event event, AccountPrincipal account) {
        var assignee = event.getScorekeeper();
        if (account.accountRole() == AccountRole.SCOREKEEPER
                && (assignee == null || !account.id().equals(assignee.getId()))) {
            throw new EventApiException(403, "FORBIDDEN", "Insufficient permissions");
        }
    }
}
