package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.EventNameRequest;
import com.wykko.wykko_app_api.model.dto.EventResponse;
import com.wykko.wykko_app_api.service.EventService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/tournaments/{tournamentId}/events")
public class EventController {
    private final EventService events;
    public EventController(EventService events) { this.events = events; }
    @PostMapping
    public ResponseEntity<EventResponse> create(@PathVariable Long tournamentId, @RequestBody EventNameRequest request) {
        EventResponse saved = events.create(tournamentId, request);
        return ResponseEntity.created(URI.create("/tournaments/" + tournamentId + "/events/" + saved.id())).body(saved);
    }
    @GetMapping
    public List<EventResponse> list(@PathVariable Long tournamentId) { return events.list(tournamentId); }
    @GetMapping("/{eventId}")
    public EventResponse get(@PathVariable Long tournamentId, @PathVariable Long eventId) {
        return events.get(tournamentId, eventId);
    }
    @PatchMapping("/{eventId}")
    public EventResponse rename(@PathVariable Long tournamentId, @PathVariable Long eventId,
                                @RequestBody EventNameRequest request) {
        return events.rename(tournamentId, eventId, request);
    }
}
