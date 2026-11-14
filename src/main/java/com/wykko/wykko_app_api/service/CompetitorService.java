package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.*;
import com.wykko.wykko_app_api.model.dto.CompetitorRequest;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
import com.wykko.wykko_app_api.model.entity.CompetitorRegistration;
import com.wykko.wykko_app_api.repository.CompetitorRegistrationRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompetitorService {
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private final TournamentRepository tournaments;
    private final CompetitorRegistrationRepository registrations;
    private final CompetitorParticipationGuard participationGuard;

    public CompetitorService(TournamentRepository tournaments, CompetitorRegistrationRepository registrations,
            CompetitorParticipationGuard participationGuard) {
        this.tournaments = tournaments;
        this.registrations = registrations;
        this.participationGuard = participationGuard;
    }
    @Transactional(readOnly = true)
    public List<CompetitorRegistration> list(Long tournamentId) {
        requireTournament(tournamentId);
        return registrations.findAllByTournamentIdOrderByLastNameAscFirstNameAscIdAsc(tournamentId);
    }
    @Transactional(readOnly = true)
    public CompetitorRegistration get(Long tournamentId, Long registrationId) {
        requireTournament(tournamentId);
        return registrations.findByIdAndTournamentId(registrationId, tournamentId)
                .orElseThrow(CompetitorNotFoundException::new);
    }
    @Transactional
    public CompetitorRegistration create(Long tournamentId, CompetitorRequest request) {
        var tournament = tournaments.findById(tournamentId).orElseThrow(() -> new TournamentNotFoundException(tournamentId));
        validate(request);
        return registrations.saveAndFlush(new CompetitorRegistration(tournament,
                request.firstName().strip(), request.lastName().strip(), optionalEmail(request.email())));
    }
    @Transactional
    public CompetitorRegistration update(Long tournamentId, Long registrationId, CompetitorRequest request) {
        CompetitorRegistration registration = get(tournamentId, registrationId);
        validate(request);
        registration.update(request.firstName().strip(), request.lastName().strip(),
                request.email() == null ? registration.getEmail() : optionalEmail(request.email()));
        return registrations.saveAndFlush(registration);
    }
    @Transactional
    public void delete(Long tournamentId, Long registrationId) {
        CompetitorRegistration registration = get(tournamentId, registrationId);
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
            String email = input.email();
            if (email != null && !email.isBlank()
                    && (email.strip().length() > 255 || !EMAIL.matcher(email.strip()).matches() || email.indexOf('\0') >= 0))
                fields.add(new FieldIssue("email", "Enter a valid email address (255 characters maximum)."));
        }
        if (!fields.isEmpty()) throw new CompetitorValidationException(fields);
    }
    private static String optionalEmail(String email) {
        return email == null || email.isBlank() ? null : email.strip();
    }
    private static void validateName(String field, String value, List<FieldIssue> errors) {
        if (value == null || value.isBlank()) errors.add(new FieldIssue(field, field + " is required."));
        else if (value.strip().length() > 100 || value.indexOf('\0') >= 0)
            errors.add(new FieldIssue(field, field + " must be 100 characters or fewer and contain no null characters."));
    }
}
