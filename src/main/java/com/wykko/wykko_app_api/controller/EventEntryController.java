package com.wykko.wykko_app_api.controller;

import com.wykko.wykko_app_api.model.dto.CompetitorResponse;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import com.wykko.wykko_app_api.model.dto.CreateEventEntryRequest;
import com.wykko.wykko_app_api.model.dto.EventEntryResponse;
import com.wykko.wykko_app_api.service.EventEntryService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tournaments/{tournamentId}/events/{eventId}")
public class EventEntryController {

    private final EventEntryService eventEntries;

    public EventEntryController(EventEntryService eventEntries) {
        this.eventEntries = eventEntries;
    }

    @GetMapping("/eligible-competitors")
    public List<CompetitorResponse> eligible(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId, @PathVariable Long eventId) {
        return eventEntries.eligible(account, tournamentId, eventId);
    }

    @GetMapping("/entries")
    public List<EventEntryResponse> list(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId,
            @PathVariable Long eventId) {
        return eventEntries.list(account, tournamentId, eventId);
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public EventEntryResponse create(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId,
            @PathVariable Long eventId,
            @RequestBody CreateEventEntryRequest request) {
        return eventEntries.create(account, tournamentId, eventId, request);
    }

    @DeleteMapping("/entries/{entryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal AccountPrincipal account, @PathVariable Long tournamentId,
            @PathVariable Long eventId, @PathVariable Long entryId) {
        eventEntries.remove(account, tournamentId, eventId, entryId);
    }
}
