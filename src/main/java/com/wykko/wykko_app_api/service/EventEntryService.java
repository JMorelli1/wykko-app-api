package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateEventEntryRequest;
import com.wykko.wykko_app_api.model.dto.EventEntryResponse;
import com.wykko.wykko_app_api.model.entity.CompetitorRegistration;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.EventEntry;
import com.wykko.wykko_app_api.repository.CompetitorRegistrationRepository;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventEntryService {

    private final TournamentRepository tournaments;
    private final EventRepository events;
    private final CompetitorRegistrationRepository registrations;
    private final EventEntryRepository entries;

    public EventEntryService(
            TournamentRepository tournaments,
            EventRepository events,
            CompetitorRegistrationRepository registrations,
            EventEntryRepository entries) {
        this.tournaments = tournaments;
        this.events = events;
        this.registrations = registrations;
        this.entries = entries;
    }

    public List<EventEntryResponse> list(Long tournamentId, Long eventId) {
        requireTournament(tournamentId);
        requireEvent(tournamentId, eventId);

        return entries.findByEventIdOrderByCreatedAtAsc(eventId)
                .stream()
                .map(EventEntryService::response)
                .toList();
    }

    @Transactional
    public EventEntryResponse create(
            Long tournamentId,
            Long eventId,
            CreateEventEntryRequest request) {

        requireTournament(tournamentId);

        Event event = requireEvent(tournamentId, eventId);

        if (request == null || request.registrationId() == null) {
            throw new EventApiException(
                    400,
                    "INVALID_INPUT",
                    "registrationId is required");
        }

        CompetitorRegistration registration =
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

            return response(saved);
        } catch (DataIntegrityViolationException exception) {
            /*
             * The database unique constraint protects against two
             * requests adding the same competitor at the same time.
             */
            throw new EventApiException(
                    409,
                    "DUPLICATE_EVENT_ENTRY",
                    "Competitor is already entered in this event");
        }
    }

    private void requireTournament(Long tournamentId) {
        if (!tournaments.existsById(tournamentId)) {
            throw new TournamentNotFoundException(tournamentId);
        }
    }

    private Event requireEvent(Long tournamentId, Long eventId) {
        return events.findByIdAndTournamentId(eventId, tournamentId)
                .orElseThrow(() ->
                        new EventApiException(
                                404,
                                "EVENT_NOT_FOUND",
                                "Event not found in the selected tournament"));
    }

    private static void requireOpenEvent(Event event) {
        if (!"SETUP".equals(event.getStatus())) {
            throw new EventApiException(
                    409,
                    "EVENT_ENTRY_LOCKED",
                    "Competitors cannot be added after scoring has started or results have been posted");
        }
    }

    private static EventEntryResponse response(EventEntry entry) {
        CompetitorRegistration registration = entry.getRegistration();

        return new EventEntryResponse(
                entry.getId(),
                entry.getEvent().getId(),
                registration.getId(),
                registration.getFirstName(),
                registration.getLastName(),
                entry.getCreatedAt());
    }
}