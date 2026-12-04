package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.security.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import com.wykko.wykko_app_api.model.dto.AssignRingRequest;
import com.wykko.wykko_app_api.model.dto.AssignScorekeeperRequest;
import com.wykko.wykko_app_api.model.dto.CreateEventRequest;
import com.wykko.wykko_app_api.model.dto.EventResponse;
import com.wykko.wykko_app_api.model.dto.PatchEventRequest;
import com.wykko.wykko_app_api.model.dto.RingResponse;
import com.wykko.wykko_app_api.service.EventService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/tournaments/{tournamentId}/events")
@RequiredArgsConstructor 
public class EventController {
    private final EventService events;

    @PostMapping
    public ResponseEntity<EventResponse> create(@PathVariable Long tournamentId, @Valid @RequestBody CreateEventRequest request) {
        EventResponse saved = events.create(tournamentId, request);
        return ResponseEntity.created(URI.create("/tournaments/" + tournamentId + "/events/" + saved.eventId())).body(saved);
    }

    @GetMapping
    public ResponseEntity<List<EventResponse>> list(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId) {
        return ResponseEntity.ok().body(events.list(account, tournamentId));
    }

    @GetMapping("/{eventId}")
    public ResponseEntity<EventResponse> get(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId, @PathVariable Long eventId) {
        return ResponseEntity.ok().body(events.get(account, tournamentId, eventId));
    }

    @DeleteMapping("/{eventId}")
    public ResponseEntity<Void> delete(@PathVariable Long tournamentId, @PathVariable Long eventId) {
        events.delete(tournamentId, eventId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{eventId}")
    public ResponseEntity<EventResponse> patchEvent(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId, @PathVariable Long eventId,
                                @Valid @RequestBody PatchEventRequest request) {
        return ResponseEntity.ok().body(events.patchEvent(account, tournamentId, eventId, request));
    }

    @GetMapping("/{eventId}/available-rings")
    public ResponseEntity<List<RingResponse>> availableRings(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId, @PathVariable Long eventId) {
        return ResponseEntity.ok(events.availableRings(account, tournamentId, eventId));
    }

    @PatchMapping("/assignToRing")
    public ResponseEntity<EventResponse> assignToRing(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId, @Valid @RequestBody AssignRingRequest request) {
        return ResponseEntity.ok(events.assignToRing(account, tournamentId, request.eventId(), request.ringId()));
    }

    @PatchMapping("/assignScorekeeper")
    public ResponseEntity<EventResponse> assignScorekeeper(@PathVariable Long tournamentId, @Valid @RequestBody AssignScorekeeperRequest request) {
        return ResponseEntity.ok(events.assignScorekeeper(tournamentId, request));
    }
}
