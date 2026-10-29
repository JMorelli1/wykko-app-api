package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import com.wykko.wykko_app_api.model.dto.TournamentResponse;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.service.TournamentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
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
        return ResponseEntity.ok(tournamentService.getTournaments().stream().map(TournamentResponse::from).toList());
    }
 
    @GetMapping("/tournaments/{id}")
    public ResponseEntity<TournamentResponse> getTournament(@PathVariable Long id) {
        return ResponseEntity.ok(TournamentResponse.from(tournamentService.getTournament(id)));
    }
 
    @PostMapping("/tournaments")
    public ResponseEntity<TournamentResponse> createTournament(@RequestBody CreateTournamentRequest request) {
        Tournament saved = tournamentService.createTournament(request);
        return ResponseEntity.created(URI.create("/tournaments/" + saved.getId()))
                .body(TournamentResponse.from(saved));
    }
}