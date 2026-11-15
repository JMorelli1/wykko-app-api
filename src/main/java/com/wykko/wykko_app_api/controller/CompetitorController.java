package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.CreateCompetitorRequest;
import com.wykko.wykko_app_api.model.dto.CompetitorResponse;
import com.wykko.wykko_app_api.service.CompetitorService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/tournaments/{tournamentId}/competitors")
@RequiredArgsConstructor 
public class CompetitorController {
    private final CompetitorService service;

    @GetMapping
    public List<CompetitorResponse> list(@PathVariable Long tournamentId) {
        return service.list(tournamentId).stream().map(CompetitorResponse::from).toList();
    }

    @GetMapping("/{registrationId}")
    public CompetitorResponse get(@PathVariable Long tournamentId, @PathVariable Long registrationId) {
        return CompetitorResponse.from(service.get(tournamentId, registrationId));
    }

    @PostMapping
    public ResponseEntity<CompetitorResponse> create(@PathVariable Long tournamentId, @Valid @RequestBody CreateCompetitorRequest request) {
        var result = service.create(tournamentId, request);
        return ResponseEntity.created(URI.create("/tournaments/" + tournamentId + "/competitors/" + result.getId()))
                .body(CompetitorResponse.from(result));
    }

    @PatchMapping("/{registrationId}")
    public CompetitorResponse update(
        @PathVariable Long tournamentId,
        @PathVariable Long registrationId,
        @Valid @RequestBody CreateCompetitorRequest request
    ) {
        return CompetitorResponse.from(service.update(tournamentId, registrationId, request));
    }
    
    @DeleteMapping("/{registrationId}")
    public ResponseEntity<Void> delete(@PathVariable Long tournamentId, @PathVariable Long registrationId) {
        service.delete(tournamentId, registrationId);
        return ResponseEntity.noContent().build();
    }
}
