package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import com.wykko.wykko_app_api.model.dto.PatchTournamentRequest;
import com.wykko.wykko_app_api.model.dto.TournamentResponse;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.service.TournamentService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
 
/** Permissions are enforced in SecurityConfig (tournaments:manage), like /users. */
@RestController
public class TournamentController {
    private final TournamentService tournamentService;
 
    public TournamentController(TournamentService tournamentService) {
        this.tournamentService = tournamentService;
    }
 
    @GetMapping("/tournaments")
    public ResponseEntity<List<TournamentResponse>> getTournaments() {
        return ResponseEntity.ok(tournamentService.getTournaments());
    }
 
    @GetMapping("/tournaments/{id}")
    public ResponseEntity<TournamentResponse> getTournament(@PathVariable Long id) {
        return ResponseEntity.ok(tournamentService.getTournament(id));
    }
 
    @PostMapping("/tournaments/{id}/activate")
    public ResponseEntity<TournamentResponse> activateTournament(@PathVariable Long id) {
        return ResponseEntity.ok(tournamentService.activateTournament(id));
    }

    @PostMapping("/tournaments/{id}/close")
    public ResponseEntity<TournamentResponse> closeTournament(@PathVariable Long id) {
        return ResponseEntity.ok(tournamentService.closeTournament(id));
    }

    @PostMapping("/tournaments")
    public ResponseEntity<TournamentResponse> createTournament(@Valid @RequestBody CreateTournamentRequest request) {
        Tournament saved = tournamentService.createTournament(request);
        return ResponseEntity.created(URI.create("/tournaments/" + saved.getId()))
                .body(TournamentResponse.from(saved));
    }

    @PatchMapping("/tournaments/{id}")
    public ResponseEntity<TournamentResponse> patchTournament(@PathVariable Long id, @Valid @RequestBody PatchTournamentRequest request) {
        return ResponseEntity.ok(tournamentService.patchTournament(id, request));
    }
}