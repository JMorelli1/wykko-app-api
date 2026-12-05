package com.wykko.wykko_app_api.service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.wykko.wykko_app_api.model.dto.PatchTournamentRequest;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.wykko.wykko_app_api.annotation.TournamentRequired;
import com.wykko.wykko_app_api.exception.TournamentConflictException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.exception.TournamentSaveException;
import com.wykko.wykko_app_api.exception.TournamentValidationException;
import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import com.wykko.wykko_app_api.model.dto.TournamentResponse;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.enums.ResultState;
import com.wykko.wykko_app_api.model.enums.TournamentStatus;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TournamentService {
    private static final String START_FORMAT_MESSAGE = "startTimestamp must be a valid ISO-8601 date-time with an "
            + "explicit offset, e.g. 2026-09-12T10:00:00-05:00 or 2026-09-12T15:00:00Z";
 
    private final TournamentRepository tournamentRepository;
    private final Validator validator;
    private final EventRepository events;

    @Transactional
    public Tournament createTournament(CreateTournamentRequest request) {
        if (request == null) {
            throw new TournamentValidationException(List.of(new FieldIssue("request", "Request body is required")));
        }
 
        List<FieldIssue> issues = new ArrayList<>();
        for (ConstraintViolation<CreateTournamentRequest> violation : validator.validate(request)) {
            issues.add(new FieldIssue(violation.getPropertyPath().toString(), violation.getMessage()));
        }
        Instant start = parseStart(request.startTimestamp(), issues);
 
        if (!issues.isEmpty()) {
            issues.sort(Comparator.comparing(FieldIssue::field).thenComparing(FieldIssue::message));
            throw new TournamentValidationException(issues);
        }
 
        Tournament tournament = Tournament.builder()
                .name(request.name().strip())
                .venue(request.venue().strip())
                .startTimestamp(start)
                .build();
 
        try {
            // saveAndFlush so a database failure surfaces here instead of at commit time.
            // Catching DataAccessException (which includes DataIntegrityViolationException) also keeps
            // ApiExceptionHandler's account "EMAIL_EXISTS" handler from ever answering a tournament save.
            return tournamentRepository.saveAndFlush(tournament);
        } catch (DataAccessException ex) {
            log.error("Failed to save tournament", ex);
            throw new TournamentSaveException(ex);
        }
    }
 
    @TournamentRequired
    public TournamentResponse activateTournament(Long id) {
        Tournament tournament = tournamentRepository.getReferenceById(id);
        if (tournament.getStatus() == TournamentStatus.ACTIVE) {
            return TournamentResponse.from(tournament);
        }

        tournament.activate();
        try {
            tournamentRepository.flush();
        } catch (DataAccessException ex) {
            if (ex instanceof DataIntegrityViolationException violation
                    && PersistenceConstraints.matches(violation, "uk_tournaments_active")) {
                throw new TournamentConflictException("ACTIVE_TOURNAMENT_EXISTS",
                        "Close the active tournament before activating another one.");
            }
            throw new TournamentSaveException(ex);
        }
        return TournamentResponse.from(tournament);
    }

    @Transactional
    public TournamentResponse closeTournament(Long id) {
        Tournament tournament = tournamentRepository.findForUpdate(id).orElseThrow(() -> new TournamentNotFoundException(id));
        if (tournament.getStatus() == TournamentStatus.CLOSED) {
            return TournamentResponse.from(tournament);
        }
        if (events.countUnpublished(id, ResultState.PUBLISHED) > 0) {
            throw new TournamentConflictException("TOURNAMENT_EVENTS_NOT_POSTED",
                    "Post the results for every event before closing the tournament.");
        }
        tournament.close();
        try {
            tournamentRepository.flush();
        } catch (DataAccessException ex) {
            throw new TournamentSaveException(ex);
        }
        return TournamentResponse.from(tournament);
    }

    public List<TournamentResponse> getTournaments() {
        return tournamentRepository
            .findAllByOrderByStartTimestampDescIdDesc()
            .stream()
            .map(TournamentResponse::from)
            .toList();
    }

    @TournamentRequired(readOnly = true)
    public TournamentResponse getTournament(Long id) {
        return TournamentResponse.from(tournamentRepository.getReferenceById(id));
    }

    @Transactional
    public TournamentResponse patchTournament(Long id, PatchTournamentRequest request) {

        //Checks if Tournament exist, if not throws Exception
        Tournament tournament = findTournament(id);

        if (request == null) {
            throw new TournamentValidationException(List.of(new FieldIssue("request", "Request body is required")));
        }

        List<FieldIssue> issues = new ArrayList<>();
        for (ConstraintViolation<PatchTournamentRequest> violation : validator.validate(request)) {
            issues.add(new FieldIssue(violation.getPropertyPath().toString(), violation.getMessage()));
        }

        // startTimestamp checked for issues
        Instant start = parseStart(request.startTimestamp(), issues);

        if (!issues.isEmpty()) {
            issues.sort(Comparator.comparing(FieldIssue::field).thenComparing(FieldIssue::message));
            throw new TournamentValidationException(issues);
        }


        // Check and save Tournament values
        if (request.name() != null) {
            tournament.setName(request.name().trim());
        }
        if (request.venue() != null) {
            tournament.setVenue(request.venue().trim());
        }
        if (start != null) {
            tournament.setStartTimestamp(start);
        }


        try {
            // saveAndFlush so a database failure surfaces here instead of at commit time.
            // Catching DataAccessException (which includes DataIntegrityViolationException) also keeps
            // ApiExceptionHandler's account "EMAIL_EXISTS" handler from ever answering a tournament save.
            return TournamentResponse.from(tournamentRepository.saveAndFlush(tournament));
        } catch (DataAccessException ex) {
            log.error("Failed to save tournament", ex);
            throw new TournamentSaveException(ex);
        }

    }

    private Tournament findTournament(Long id) {
        return tournamentRepository.findById(id).orElseThrow(() -> new TournamentNotFoundException(id));
    }

    private static Instant parseStart(String value, List<FieldIssue> issues) {
        if (value == null || value.isBlank()) {
            return null; // already reported by @NotBlank
        }
        try {
            OffsetDateTime parsed = OffsetDateTime.parse(value); // ISO-8601, offset or Z required
            if (parsed.getYear() < 1 || parsed.getYear() > 9999) {
                issues.add(new FieldIssue("startTimestamp", START_FORMAT_MESSAGE));
                return null;
            }
            return parsed.toInstant();
        } catch (DateTimeParseException ex) {
            issues.add(new FieldIssue("startTimestamp", START_FORMAT_MESSAGE));
            return null;
        }
    }
}
