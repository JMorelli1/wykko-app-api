package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateEventEntryRequest;
import com.wykko.wykko_app_api.model.dto.EventEntryResponse;
import com.wykko.wykko_app_api.model.entity.Competitor;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.EventEntry;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.model.enums.ResultState;
import com.wykko.wykko_app_api.repository.CompetitorRepository;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EventEntryService {

    private final TournamentRepository tournaments;
    private final EventRepository events;
    private final CompetitorRepository registrations;
    private final EventEntryRepository entries;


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

        EventEntry saved;
        try {
            saved =
                    entries.saveAndFlush(
                            new EventEntry(event, registration));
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
        event.invalidateDraft();
        return EventEntryResponse.from(saved);
    }

    @Transactional
    public void remove(AccountPrincipal account, Long tournamentId, Long eventId, Long entryId) {
        requireTournament(tournamentId);

        Event event = requireEvent(tournamentId, eventId, true);
        EventAccess.requireAssignment(event, account);

        if (event.getResultState() == ResultState.PUBLISHED) {
            throw new EventApiException(
                    409,
                    "EVENT_POSTED",
                    "Competitors cannot be removed while results are posted");
        }

        EventEntry entry = entries.findByIdAndEventId(entryId, eventId)
                .orElseThrow(() ->
                        new EventApiException(
                                404,
                                "EVENT_ENTRY_NOT_FOUND",
                                "Event entry not found in the selected event"));

        // The database cascades this entry's raw scores and calculated results.
        // The tournament registration and the competitor's other entries are untouched.
        entries.delete(entry);
        entries.flush();
        event.invalidateDraft();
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
                    "Competitors cannot be added after scoring has started");
        }
    }

}
