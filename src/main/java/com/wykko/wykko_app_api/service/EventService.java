package com.wykko.wykko_app_api.service;

import java.util.List;

import com.wykko.wykko_app_api.model.dto.PatchEventRequest;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateEventRequest;
import com.wykko.wykko_app_api.model.dto.EventResponse;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor 
public class EventService {
    private final EventRepository events;
    private final TournamentRepository tournaments;

    @Transactional
    public EventResponse create(Long tournamentId, CreateEventRequest request) {
        Tournament tournament = tournament(tournamentId);
        if (request == null) {
            throw new EventApiException(400, "INVALID_INPUT", "Event details are required");
        }
        return save(new Event(tournament, validName(request.name()), validJudgeCount(request.judgeCount())));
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
    public EventResponse patchEvent(Long tournamentId, Long eventId, PatchEventRequest request) {
        tournament(tournamentId);
        Event event = event(tournamentId, eventId);
        if (request == null) {
            throw new EventApiException(400, "INVALID_INPUT", "Event changes are required");
        }
        // Validate every supplied field before mutating the managed entity.
        String name = request.name() == null ? event.getName() : validName(request.name());
        int judgeCount = request.judgeCount() == null ? event.getJudgeCount() : validJudgeCount(request.judgeCount());
        event.setName(name);
        event.setJudgeCount(judgeCount);
        return save(event);
    }

    @Transactional
    public void deleteEvent(Long tournamentId, Long eventId){
        try{
        Event foundEvent = event(tournamentId, eventId);
        events.delete(foundEvent);
        }
        catch (Exception e){
            log.error("Error deleting event id: {}", eventId);
            throw e;
        }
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
    private static String validName(String name) {
        if (name == null || name.isBlank() || name.strip().isEmpty() || name.length() > 255 || name.indexOf('\0') >= 0) {
            throw new EventApiException(400, "INVALID_INPUT", "name is required, must be at most 255 characters, and cannot contain null characters");
        }
        return name.strip();
    }

    private static int validJudgeCount(Integer judgeCount) {
        if (judgeCount == null || judgeCount <= 0 || judgeCount % 2 == 0) {
            throw new EventApiException(400, "INVALID_INPUT", "judgeCount must be a positive odd integer");
        }
        return judgeCount;
    }
}
