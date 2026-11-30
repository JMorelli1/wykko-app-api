package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateEventEntryRequest;
import com.wykko.wykko_app_api.model.dto.EventEntryResponse;
import com.wykko.wykko_app_api.model.entity.Competitor;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.EventEntry;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.repository.CompetitorRepository;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventEntryService {

    private final TournamentRepository tournaments;
    private final EventRepository events;
    private final CompetitorRepository registrations;
    private final EventEntryRepository entries;

    public EventEntryService(
            TournamentRepository tournaments,
            EventRepository events,
            CompetitorRepository registrations,
            EventEntryRepository entries) {
        this.tournaments = tournaments;
        this.events = events;
        this.registrations = registrations;
        this.entries = entries;
    }

    public List<EventEntryResponse> list(AccountPrincipal account, Long tournamentId, Long eventId) {
        requireTournament(tournamentId);
        EventAccess.requireAssignment(requireEvent(tournamentId, eventId, false), account);

        return entries.findByEventIdOrderByCreatedAtAsc(eventId)
                .stream()
                .map(EventEntryResponse::from)
                .toList();
    }

    @Transactional
    public EventEntryResponse create(
            AccountPrincipal account,
            Long tournamentId,
            Long eventId,
            CreateEventEntryRequest request) {

        requireTournament(tournamentId);

        Event event = requireEvent(tournamentId, eventId, true);
        EventAccess.requireAssignment(event, account);

        if (request == null || request.registrationId() == null) {
            throw new EventApiException(
                    400,
                    "INVALID_INPUT",
                    "registrationId is required");
        }

        Competitor registration =
                registrations.findByIdAndTournamentId(
                        request.registrationId(),
                        tournamentId)
                .orElseThrow(() ->
                        new EventApiException(
                                404,
                                "REGISTRATION_NOT_FOUND",
                                "Competitor registration not found in the selected tournament"));

        requireOpenEvent(event);

        if (entries.existsByEventIdAndRegistrationId(
                eventId,
                registration.getId())) {
            throw new EventApiException(
                    409,
                    "DUPLICATE_EVENT_ENTRY",
                    "Competitor is already entered in this event");
        }

        try {
            EventEntry saved =
                    entries.saveAndFlush(
                            new EventEntry(event, registration));

            return EventEntryResponse.from(saved);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && "event_entries_event_id_fkey".equals(violation.getConstraintName())) {
                throw new EventApiException(404, "EVENT_NOT_FOUND", "Event not found in the selected tournament");
            }
            throw new EventApiException(
                    409,
                    "DUPLICATE_EVENT_ENTRY",
                    "Competitor is already entered in this event");
        }
    }

    @Transactional
    public void remove(AccountPrincipal account, Long tournamentId, Long eventId, Long entryId) {
        requireTournament(tournamentId);

        Event event = requireEvent(tournamentId, eventId, true);
        EventAccess.requireAssignment(event, account);

        if (event.getStatus() == EventStatus.FINISHED) {
            throw new EventApiException(
                    409,
                    "EVENT_POSTED",
                    "Competitors cannot be removed after results have been posted");
        }

        EventEntry entry = entries.findByIdAndEventId(entryId, eventId)
                .orElseThrow(() ->
                        new EventApiException(
                                404,
                                "EVENT_ENTRY_NOT_FOUND",
                                "Event entry not found in the selected event"));

        // Plain SQL statements only (no managed-entity state): scores first because of the restrictive FK,
        // then the entry. Registration and other events' entries stay untouched.
        entries.deleteScoresByEntryId(entry.getId());
        entries.deleteEntry(entry.getId(), eventId);
        events.markCalculationsOutdated(eventId);
    }

    private void requireTournament(Long tournamentId) {
        if (!tournaments.existsById(tournamentId)) {
            throw new TournamentNotFoundException(tournamentId);
        }
    }

    private Event requireEvent(Long tournamentId, Long eventId, boolean forUpdate) {
        return (forUpdate ? events.findForUpdate(eventId, tournamentId) : events.findByIdAndTournamentId(eventId, tournamentId))
                .orElseThrow(() ->
                        new EventApiException(
                                404,
                                "EVENT_NOT_FOUND",
                                "Event not found in the selected tournament"));
    }

    private static void requireOpenEvent(Event event) {
        if (event.getStatus() != EventStatus.SETUP) {
            throw new EventApiException(
                    409,
                    "EVENT_ENTRY_LOCKED",
                    "Competitors cannot be added after scoring has started or results have been posted");
        }
    }

}
