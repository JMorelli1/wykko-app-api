package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.EventNameRequest;
import com.wykko.wykko_app_api.model.dto.EventResponse;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class EventService {
    private static final Logger log = LoggerFactory.getLogger(EventService.class);
    private final EventRepository events;
    private final TournamentRepository tournaments;
    public EventService(EventRepository events, TournamentRepository tournaments) {
        this.events = events;
        this.tournaments = tournaments;
    }
    @Transactional
    public EventResponse create(Long tournamentId, EventNameRequest request) {
        Tournament tournament = tournament(tournamentId);
        return save(new Event(tournament, validName(request)));
    }
    public List<EventResponse> list(Long tournamentId) {
        tournament(tournamentId);
        return events.findAllByTournamentIdOrderByIdAsc(tournamentId).stream().map(EventResponse::from).toList();
    }
    public EventResponse get(Long tournamentId, Long eventId) {
        tournament(tournamentId);
        return EventResponse.from(event(tournamentId, eventId));
    }
    @Transactional
    public EventResponse rename(Long tournamentId, Long eventId, EventNameRequest request) {
        tournament(tournamentId);
        Event event = event(tournamentId, eventId);
        String name = validName(request);
        event.rename(name);
        return save(event);
    }
    private Tournament tournament(Long id) {
        return tournaments.findById(id).orElseThrow(() -> new TournamentNotFoundException(id));
    }
    private Event event(Long tournamentId, Long id) {
        return events.findByIdAndTournamentId(id, tournamentId).orElseThrow(() ->
                new EventApiException(404, "EVENT_NOT_FOUND", "Event not found in the selected tournament"));
    }
    private EventResponse save(Event event) {
        try {
            return EventResponse.from(events.saveAndFlush(event));
        } catch (DataAccessException ex) {
            log.error("Failed to save event", ex);
            throw new EventApiException(ex);
        }
    }
    private static String validName(EventNameRequest request) {
        String name = request == null ? null : request.name();
        if (name == null || name.isBlank() || name.strip().isEmpty() || name.length() > 255 || name.indexOf('\0') >= 0) {
            throw new EventApiException(400, "INVALID_INPUT", "name is required, must be at most 255 characters, and cannot contain null characters");
        }
        return name.strip();
    }
}
