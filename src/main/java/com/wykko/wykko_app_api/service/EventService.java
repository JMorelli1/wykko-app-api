package com.wykko.wykko_app_api.service;

import java.sql.SQLException;
import java.util.List;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.wykko.wykko_app_api.annotation.TournamentRequired;
import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.RingAlreadyAssignedException;
import com.wykko.wykko_app_api.exception.RingNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateEventRequest;
import com.wykko.wykko_app_api.model.dto.EventResponse;
import com.wykko.wykko_app_api.model.dto.PatchEventRequest;
import com.wykko.wykko_app_api.model.dto.RingResponse;
import com.wykko.wykko_app_api.model.enums.ResultState;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.Ring;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.RingRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;

import com.wykko.wykko_app_api.model.dto.AssignScorekeeperRequest;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service
@RequiredArgsConstructor 
public class EventService {
    private final EventRepository events;
    private final TournamentRepository tournaments;
    private final RingRepository ringRepository;
    private final UserRepository users;

    @TournamentRequired
    public EventResponse create(Long tournamentId, CreateEventRequest request) {
        Tournament tournament = tournaments.getReferenceById(tournamentId);
        if (request == null) {
            throw new EventApiException(400, "INVALID_INPUT", "Event details are required");
        }
        return save(new Event(tournament, validName(request.name()), validJudgeCount(request.judgeCount())));
    }

    @TournamentRequired(readOnly = true, tournamentIdArgument = 1)
    public List<EventResponse> list(AccountPrincipal account, Long tournamentId) {
        var selected = account.accountRole() == AccountRole.SCOREKEEPER
                ? events.findAllByTournamentIdAndScorekeeperIdOrderByIdAsc(tournamentId, account.id())
                : events.findAllByTournamentIdOrderByIdAsc(tournamentId);
        return selected.stream().map(EventResponse::from).toList();
    }
    
    @TournamentRequired(readOnly = true, tournamentIdArgument = 1)
    public EventResponse get(AccountPrincipal account, Long tournamentId, Long eventId) {
        Event event = event(tournamentId, eventId, false);
        EventAccess.requireAssignment(event, account);
        return EventResponse.from(event);
    }

    @TournamentRequired(tournamentIdArgument = 1)
    public EventResponse patchEvent(AccountPrincipal account, Long tournamentId, Long eventId, PatchEventRequest request) {
        Event event = event(tournamentId, eventId, true);
        EventAccess.requireAssignment(event, account);
        if (request == null) {
            throw new EventApiException(400, "INVALID_INPUT", "Event changes are required");
        }
        // Validate every supplied field before mutating the managed entity.
        String name = request.name() == null ? event.getName() : validName(request.name());
        int judgeCount = request.judgeCount() == null ? event.getJudgeCount() : validJudgeCount(request.judgeCount());
        if (event.getStatus() != EventStatus.SETUP && judgeCount != event.getJudgeCount()) {
            throw new EventApiException(409, "JUDGE_COUNT_LOCKED", "Judge count cannot change after scoring starts");
        }
        event.setName(name);
        if (judgeCount != event.getJudgeCount()) {
            event.setJudgeCount(judgeCount);
            event.invalidateDraft();
        }
        return save(event);
    }

    @TournamentRequired
    public void delete(Long tournamentId, Long eventId) {
        try {
            // A single SQL delete leaves dependency checks and concurrent inserts to restrictive foreign keys.
            if (events.deleteInTournament(tournamentId, eventId) == 0) {
                throw new EventApiException(404, "EVENT_NOT_FOUND", "Event not found in the selected tournament");
            }
        } catch (DataAccessException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql && "23503".equals(sql.getSQLState())) {
                throw new EventApiException(409, "EVENT_DELETE_BLOCKED", "Events with entries or scores cannot be deleted.");
            }
            log.error("Could not delete event {} in tournament {}", eventId, tournamentId, ex);
            throw new EventApiException(500, "EVENT_DELETE_FAILED", "The event could not be deleted.");
        }
    }

    @TournamentRequired(readOnly = true, tournamentIdArgument = 1)
    public List<RingResponse> availableRings(AccountPrincipal account, Long tournamentId, Long eventId) {
        Event event = event(tournamentId, eventId, false);
        requireRingAssignmentAccess(event, account);
        return ringRepository.findAvailableInTournament(tournamentId).stream().map(RingResponse::from).toList();
    }

    @TournamentRequired(tournamentIdArgument = 1)
    public EventResponse assignToRing(AccountPrincipal account, Long tournamentId, Long eventId, Long ringId) {
        Event event = event(tournamentId, eventId, true);
        requireRingAssignmentAccess(event, account);
        if (event.getStatus() == EventStatus.FINISHED) {
            throw new EventApiException(409, "EVENT_RING_LOCKED", "The ring cannot change after an event finishes");
        }
        Ring ring = ringRepository.findByTournamentIdAndId(tournamentId, ringId)
                .orElseThrow(() -> new RingNotFoundException(ringId));
        event.setRing(ring);
        try {
            return EventResponse.from(events.saveAndFlush(event));
        } catch (DataIntegrityViolationException ex) {
            if (PersistenceConstraints.matches(ex, "uk_events_ring")) {
                throw new RingAlreadyAssignedException(ringId);
            }
            if (PersistenceConstraints.matches(ex, "fk_events_ring")) {
                throw new RingNotFoundException(ringId);
            }
            throw new EventApiException(ex);
        }
    }

    private static void requireRingAssignmentAccess(Event event, AccountPrincipal account) {
        EventAccess.requireAssignment(event, account);
        if (account.accountRole() == AccountRole.SCOREKEEPER &&
                (event.getStatus() != EventStatus.SETUP || event.getRing() != null || event.getResultState() == ResultState.PUBLISHED)) {
            throw new EventApiException(409, "EVENT_RING_LOCKED", "Only an unstarted event without a ring can be assigned by a scorekeeper");
        }
    }

    @TournamentRequired
    public EventResponse assignScorekeeper(Long tournamentId, AssignScorekeeperRequest request) {
        // Match account deletion's lock order before changing a scorekeeper reference.
        var scorekeeper = request.scorekeeperId() == null ? null : users.findForUpdate(request.scorekeeperId())
                .orElseThrow(() -> new EventApiException(404, "SCOREKEEPER_NOT_FOUND", "Scorekeeper account not found"));
        if (scorekeeper != null && scorekeeper.getAccountRole() != AccountRole.SCOREKEEPER) {
            throw new EventApiException(400, "INVALID_INPUT", "The account must have the scorekeeper role");
        }
        Event event = event(tournamentId, request.eventId(), true);
        event.setScorekeeper(scorekeeper);
        return save(event);
    }

    private Event event(Long tournamentId, Long id, boolean forUpdate) {
        return (forUpdate ? events.findForUpdate(id, tournamentId) : events.findByIdAndTournamentId(id, tournamentId)).orElseThrow(() ->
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
