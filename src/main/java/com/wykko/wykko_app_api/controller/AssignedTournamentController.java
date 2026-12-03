package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.enums.TournamentStatus;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AssignedTournamentController {
    private final TournamentRepository tournaments;

    public record Summary(Long tournamentId, String name, Instant startTimestamp, TournamentStatus status) {}

    @GetMapping("/me/assigned-tournaments")
    public List<Summary> assigned(@AuthenticationPrincipal AccountPrincipal account) {
        return tournaments.findAssigned(account.id()).stream()
                .map(t -> new Summary(t.getId(), t.getName(), t.getStartTimestamp().atOffset(ZoneOffset.UTC).toInstant(), t.getStatus()))
                .toList();
    }
}
