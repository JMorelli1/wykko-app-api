package com.wykko.wykko_app_api.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.wykko.wykko_app_api.model.dto.CalculationResponse;
import com.wykko.wykko_app_api.model.dto.SaveScoreRequest;
import com.wykko.wykko_app_api.model.dto.ScoreResponse;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.service.ScoreService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/tournaments/{tournamentId}/events/{eventId}/scores")
@RequiredArgsConstructor
public class ScoreController {
    private final ScoreService scores;

    @GetMapping
    public ResponseEntity<List<ScoreResponse>> list(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable Long tournamentId, @PathVariable Long eventId) {
        return ResponseEntity.ok(scores.list(account, tournamentId, eventId));
    }

    @PutMapping
    public ResponseEntity<ScoreResponse> save(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable Long tournamentId, @PathVariable Long eventId, @Valid @RequestBody SaveScoreRequest request) {
        var saved = scores.save(account, tournamentId, eventId, request.entryId(), request.judgeChairNumber(), request.score());
        if (saved.created()) {
            URI location = URI.create("/tournaments/" + tournamentId + "/events/" + eventId + "/scores");
            return ResponseEntity.created(location).body(saved.score());
        }
        return ResponseEntity.ok(saved.score());
    }

    @PostMapping("/calculate")
    public ResponseEntity<CalculationResponse> calculate(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable Long tournamentId, @PathVariable Long eventId) {
        return ResponseEntity.ok(scores.calculate(account, tournamentId, eventId));
    }

    @PostMapping("/post")
    public ResponseEntity<Void> post(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable Long tournamentId, @PathVariable Long eventId) {
        scores.post(account, tournamentId, eventId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/unpost")
    public ResponseEntity<Void> unpost(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable Long tournamentId, @PathVariable Long eventId) {
        scores.unpost(account, tournamentId, eventId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/published")
    public CalculationResponse published(@AuthenticationPrincipal AccountPrincipal account,
            @PathVariable Long tournamentId, @PathVariable Long eventId) {
        return scores.published(account, tournamentId, eventId);
    }
}
