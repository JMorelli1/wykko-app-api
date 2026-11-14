package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.exception.TournamentSaveException;
import com.wykko.wykko_app_api.exception.TournamentValidationException;
import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import com.wykko.wykko_app_api.model.dto.TournamentResponse;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
 
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
 
@Service
public class TournamentService {
    private static final Logger log = LoggerFactory.getLogger(TournamentService.class);
    private static final String START_FORMAT_MESSAGE = "startTimestamp must be a valid ISO-8601 date-time with an "
            + "explicit offset, e.g. 2026-09-12T10:00:00-05:00 or 2026-09-12T15:00:00Z";
 
    private final TournamentRepository tournamentRepository;
    private final Validator validator;
 
    public TournamentService(TournamentRepository tournamentRepository, Validator validator) {
        this.tournamentRepository = tournamentRepository;
        this.validator = validator;
    }
 
    @Transactional
    public Tournament createTournament(CreateTournamentRequest request) {
        if (request == null) {
            throw new TournamentValidationException(List.of(new FieldIssue("request", "Request body is required")));
        }
 
        List<FieldIssue> issues = new ArrayList<>();
        for (ConstraintViolation<CreateTournamentRequest> violation : validator.validate(request)) {
            issues.add(new FieldIssue(violation.getPropertyPath().toString(), violation.getMessage()));
        }
        rejectNullCharacter(issues, "name", request.name());
        rejectNullCharacter(issues, "venue", request.venue());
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
 
    @Transactional(readOnly = true)
    public List<TournamentResponse> getTournaments() {
        return tournamentRepository
            .findAllByOrderByStartTimestampDescIdDesc()
            .stream()
            .map(TournamentResponse::from)
            .toList();
    }
 
    @Transactional(readOnly = true)
    public TournamentResponse getTournament(Long id) {
        Tournament foundTournament = tournamentRepository.findById(id).orElseThrow(() -> new TournamentNotFoundException(id));
        return TournamentResponse.from(foundTournament);
    }
 
    private static void rejectNullCharacter(List<FieldIssue> issues, String field, String value) {
        // PostgreSQL cannot store NUL characters; reject them as input instead of failing the save.
        if (value != null && value.indexOf('\0') >= 0) {
            issues.add(new FieldIssue(field, field + " must not contain null characters"));
        }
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
