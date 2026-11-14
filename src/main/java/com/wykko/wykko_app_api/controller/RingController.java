package com.wykko.wykko_app_api.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.wykko.wykko_app_api.model.dto.CreateRingRequest;
import com.wykko.wykko_app_api.model.dto.RingResponse;
import com.wykko.wykko_app_api.model.entity.Ring;
import com.wykko.wykko_app_api.service.RingService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
 
@RestController
@RequestMapping("/tournaments/{tournamentId}/rings")
@RequiredArgsConstructor
public class RingController {
    private final RingService ringService;
 
    @GetMapping
    public ResponseEntity<List<RingResponse>> getRings(@PathVariable Long tournamentId) {
        return ResponseEntity.ok(ringService.getRingList(tournamentId).stream().map(RingResponse::from).toList());
    }
 
    @GetMapping("/{ringId}")
    public ResponseEntity<RingResponse> getRing(@PathVariable Long tournamentId, @PathVariable Long ringId) {
        return ResponseEntity.ok(RingResponse.from(ringService.getRing(tournamentId, ringId)));
    }
 
    @PostMapping
    public ResponseEntity<RingResponse> createTournament(@PathVariable Long tournamentId, @Valid @RequestBody CreateRingRequest request) {
        Ring saved = ringService.createRing(tournamentId, request);

        return ResponseEntity
            .created(URI.create("/tournaments/" + tournamentId + "/rings/" + saved.getId()))
            .body(RingResponse.from(saved));
    }
}