package com.wykko.wykko_app_api.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.wykko.wykko_app_api.model.dto.CreateRingRequest;
import com.wykko.wykko_app_api.model.dto.PatchRingRequest;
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
 
    @PatchMapping("/{ringId}")
    public ResponseEntity<RingResponse> patchRing(@PathVariable Long tournamentId, @PathVariable Long ringId,
                                                 @Valid @RequestBody PatchRingRequest request) {
        return ResponseEntity.ok(RingResponse.from(ringService.patchRing(tournamentId, ringId, request)));
    }

    @DeleteMapping("/{ringId}")
    public ResponseEntity<Void> deleteRing(@PathVariable Long tournamentId, @PathVariable Long ringId) {
        ringService.deleteRing(tournamentId, ringId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    public ResponseEntity<RingResponse> createRing(@PathVariable Long tournamentId, @Valid @RequestBody CreateRingRequest request) {
        Ring saved = ringService.createRing(tournamentId, request);

        return ResponseEntity
            .created(URI.create("/tournaments/" + tournamentId + "/rings/" + saved.getId()))
            .body(RingResponse.from(saved));
    }
}
