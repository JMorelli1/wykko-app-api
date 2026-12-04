package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.annotation.TournamentRequired;
import com.wykko.wykko_app_api.exception.EventApiException;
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
import com.wykko.wykko_app_api.model.dto.CompetitorResponse;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EventEntryService {

    private final EventRepository events;
    private final CompetitorRepository registrations;
    private final EventEntryRepository entries;

    @TournamentRequired(readOnly = true, tournamentIdArgument = 1)
    public List<CompetitorResponse> eligible(AccountPrincipal account, Long tournamentId, Long eventId) {
        Event event = requireEvent(tournamentId, eventId, false);
        EventAccess.requireAssignment(event, account);
        requireOpenEvent(event);
        return registrations.findEligible(tournamentId, eventId).stream().map(CompetitorResponse::from).toList();
    }

    @TournamentRequired(readOnly = true, tournamentIdArgument = 1)
    public List<EventEntryResponse> list(AccountPrincipal account, Long tournamentId, Long eventId) {
        EventAccess.requireAssignment(requireEvent(tournamentId, eventId, false), account);

        return entries.findByEventIdOrderByCreatedAtAsc(eventId)
                .stream()
                .map(EventEntryResponse::from)
                .toList();
    }

    @TournamentRequired(tournamentIdArgument = 1)
    public EventEntryResponse create(
            AccountPrincipal account,
            Long tournamentId,
            Long eventId,
            CreateEventEntryRequest request) {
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

    @TournamentRequired (tournamentIdArgument = 1)
    public void remove(AccountPrincipal account, Long tournamentId, Long eventId, Long entryId) {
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
