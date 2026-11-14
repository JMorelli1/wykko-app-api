package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.CompetitorNotFoundException;
import com.wykko.wykko_app_api.exception.CompetitorValidationException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CompetitorRequest;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
import com.wykko.wykko_app_api.model.entity.Competitor;
import com.wykko.wykko_app_api.repository.CompetitorRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class CompetitorService {
    private final TournamentRepository tournaments;
    private final CompetitorRepository registrations;
    private final CompetitorParticipationGuard participationGuard;

    public CompetitorService(TournamentRepository tournaments, CompetitorRepository registrations,
            CompetitorParticipationGuard participationGuard) {
        this.tournaments = tournaments;
        this.registrations = registrations;
        this.participationGuard = participationGuard;
    }
    @Transactional(readOnly = true)
    public List<Competitor> list(Long tournamentId) {
        requireTournament(tournamentId);
        return registrations.findAllByTournamentIdOrderByLastNameAscFirstNameAscIdAsc(tournamentId);
    }
    @Transactional(readOnly = true)
    public Competitor get(Long tournamentId, Long registrationId) {
        requireTournament(tournamentId);
        return registrations.findByIdAndTournamentId(registrationId, tournamentId)
                .orElseThrow(CompetitorNotFoundException::new);
    }
    @Transactional
    public Competitor create(Long tournamentId, CompetitorRequest request) {
        var tournament = tournaments.findById(tournamentId).orElseThrow(() -> new TournamentNotFoundException(tournamentId));
        validate(request);
        return registrations.saveAndFlush(
            Competitor
                .builder()
                .firstName(request.firstName())
                .lastName(request.lastName())
                .tournament(tournament)
                .build()
        );
    }
    @Transactional
    public Competitor update(Long tournamentId, Long registrationId, CompetitorRequest request) {
        Competitor registration = get(tournamentId, registrationId);
        validate(request);
        registration.setFirstName(request.firstName().strip());
        registration.setLastName(request.lastName().strip());
        return registrations.saveAndFlush(registration);
    }
    @Transactional
    public void delete(Long tournamentId, Long registrationId) {
        Competitor registration = get(tournamentId, registrationId);
        // This delegate MUST be integrated with scored events/matches before they are introduced.
        // By default the application has no event or match records, only registrations.
        participationGuard.assertDeletionAllowed(registrationId);
        registrations.delete(registration);
        registrations.flush();
    }
    private void requireTournament(Long id) {
        if (!tournaments.existsById(id)) throw new TournamentNotFoundException(id);
    }
    private static void validate(CompetitorRequest input) {
        List<FieldIssue> fields = new ArrayList<>();
        if (input == null) {
            fields.add(new FieldIssue("request", "Registration details are required."));
        } else {
            validateName("firstName", input.firstName(), fields);
            validateName("lastName", input.lastName(), fields);
        }
        if (!fields.isEmpty()) throw new CompetitorValidationException(fields);
    }
    private static void validateName(String field, String value, List<FieldIssue> errors) {
        if (value == null || value.isBlank()) errors.add(new FieldIssue(field, field + " is required."));
        else if (value.strip().length() > 100 || value.indexOf('\0') >= 0)
            errors.add(new FieldIssue(field, field + " must be 100 characters or fewer and contain no null characters."));
    }
}
