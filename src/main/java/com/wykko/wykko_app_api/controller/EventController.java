package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.AssignRingRequest;
import com.wykko.wykko_app_api.model.dto.CreateEventRequest;
import com.wykko.wykko_app_api.model.dto.EventResponse;
import com.wykko.wykko_app_api.model.dto.PatchEventRequest;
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
    public ResponseEntity<List<EventResponse>> list(@PathVariable Long tournamentId) {
        return ResponseEntity.ok().body(events.list(tournamentId));
    }

    @GetMapping("/{eventId}")
    public ResponseEntity<EventResponse> get(@PathVariable Long tournamentId, @PathVariable Long eventId) {
        return ResponseEntity.ok().body(events.get(tournamentId, eventId));
    }
    @PatchMapping("/{eventId}")
    public ResponseEntity<EventResponse> patchEvent(@PathVariable Long tournamentId, @PathVariable Long eventId,
                                @Valid @RequestBody PatchEventRequest request) {
        return ResponseEntity.ok().body(events.patchEvent(tournamentId, eventId, request));
    }

    @DeleteMapping("/{eventId}")
    public ResponseEntity<String> deleteEvent(@PathVariable Long tournamentId, @PathVariable Long eventId) {
        events.deleteEvent(tournamentId, eventId);
        return ResponseEntity.ok(String.format("Event %d deleted successfully.", eventId));
    }

    @PatchMapping("/assignToRing")
    public ResponseEntity<EventResponse> assignToRing(@PathVariable Long tournamentId, @Valid @RequestBody AssignRingRequest request) {
        return ResponseEntity.ok(events.assignToRing(tournamentId, request.eventId(), request.ringId()));
    }
}
