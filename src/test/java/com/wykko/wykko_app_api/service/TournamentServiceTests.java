package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.TournamentConflictException;
import com.wykko.wykko_app_api.exception.TournamentSaveException;
import com.wykko.wykko_app_api.exception.TournamentValidationException;
import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import com.wykko.wykko_app_api.model.dto.ValidationApiError.FieldIssue;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.enums.ResultState;
import com.wykko.wykko_app_api.model.enums.TournamentStatus;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
 
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
 
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
 
@ExtendWith(MockitoExtension.class)
class TournamentServiceTests {
    private static final String NAME = "Sunshine Classic";
    private static final String VENUE = "Jinks Middle School";
    private static final String START = "2026-09-12T10:00:00-05:00";
 
    @Mock
    private TournamentRepository tournamentRepository;
 
    @Mock
    private EventRepository events;

    private TournamentService tournamentService;
 
    @BeforeEach
    void setUp() {
        // A real validator, so the actual @NotBlank/@Size rules are exercised.
        tournamentService = new TournamentService(
                tournamentRepository, Validation.buildDefaultValidatorFactory().getValidator(), events);
    }
 
    @Test
    void closesATournamentWithNoUnpublishedEventsAndReturnsItsSavedStateOnRetry() {
        Tournament tournament = tournamentForClosure();
        when(events.countUnpublished(1L, ResultState.PUBLISHED)).thenReturn(0L);

        assertThat(tournamentService.closeTournament(1L).status()).isEqualTo(TournamentStatus.CLOSED);
        assertThat(tournament.getStatus()).isEqualTo(TournamentStatus.CLOSED);
        assertThat(tournamentService.closeTournament(1L).status()).isEqualTo(TournamentStatus.CLOSED);

        verify(events).countUnpublished(1L, ResultState.PUBLISHED);
        verify(tournamentRepository).flush();
    }

    @Test
    void unpublishedEventsLeaveTheTournamentOpen() {
        Tournament tournament = tournamentForClosure();
        when(events.countUnpublished(1L, ResultState.PUBLISHED)).thenReturn(1L);

        var failure = assertThrows(TournamentConflictException.class, () -> tournamentService.closeTournament(1L));
        assertThat(failure.code()).isEqualTo("TOURNAMENT_EVENTS_NOT_POSTED");
        assertThat(tournament.getStatus()).isEqualTo(TournamentStatus.SETUP);
        verify(tournamentRepository, never()).flush();
    }

    private Tournament tournamentForClosure() {
        Tournament tournament = Tournament.builder().name(NAME).venue(VENUE)
                .startTimestamp(Instant.parse("2026-09-12T15:00:00Z")).build();
        tournament.setId(1L);
        when(tournamentRepository.findForUpdate(1L)).thenReturn(Optional.of(tournament));
        return tournament;
    }

    private static CreateTournamentRequest request(String name, String venue, String start) {
        return new CreateTournamentRequest(name, venue, start);
    }
 
    private List<String> rejectedFields(CreateTournamentRequest request) {
        TournamentValidationException exception = assertThrows(
                TournamentValidationException.class, () -> tournamentService.createTournament(request));
        verifyNoInteractions(tournamentRepository); // nothing was saved
        return exception.getIssues().stream().map(FieldIssue::field).toList();
    }
 
    // ---- create: valid ----
 
    @Test
    void createTournamentSavesTrimmedValuesAndReturnsTheSavedTournament() {
        when(tournamentRepository.saveAndFlush(any(Tournament.class))).thenAnswer(invocation -> {
            Tournament toSave = invocation.getArgument(0);
            toSave.setId(5L);
            return toSave;
        });
 
        Tournament saved = tournamentService.createTournament(request("  " + NAME + " ", " " + VENUE + "  ", START));
 
        assertThat(saved.getId()).isEqualTo(5L);
        assertThat(saved.getName()).isEqualTo(NAME);
        assertThat(saved.getVenue()).isEqualTo(VENUE);
        assertThat(saved.getStartTimestamp()).isEqualTo(Instant.parse("2026-09-12T15:00:00Z"));
 
        ArgumentCaptor<Tournament> captor = ArgumentCaptor.forClass(Tournament.class);
        verify(tournamentRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo(NAME);
        assertThat(captor.getValue().getVenue()).isEqualTo(VENUE);
    }
 
    @ParameterizedTest
    @CsvSource({
            "2026-09-12T10:00:00-05:00, 2026-09-12T15:00:00Z",
            "2026-09-12T15:00:00Z,      2026-09-12T15:00:00Z",
            "2026-09-12T20:30:00+05:30, 2026-09-12T15:00:00Z",
            "2026-11-01T01:30:00-04:00, 2026-11-01T05:30:00Z",   // first 1:30 AM on the day daylight saving ends
            "2026-11-01T01:30:00-05:00, 2026-11-01T06:30:00Z"    // second 1:30 AM: a different instant
    })
    void startTimestampKeepsTheSelectedInstant(String input, String expectedUtc) {
        when(tournamentRepository.saveAndFlush(any(Tournament.class))).thenAnswer(invocation -> invocation.getArgument(0));
 
        Tournament saved = tournamentService.createTournament(request(NAME, VENUE, input));
 
        assertThat(saved.getStartTimestamp()).isEqualTo(Instant.parse(expectedUtc));
    }
 
    // ---- create: invalid, never saved ----
 
    @Test
    void createTournamentRejectsABlankName() {
        assertThat(rejectedFields(request("   ", VENUE, START))).containsExactly("name");
    }
 
    @Test
    void createTournamentRejectsABlankVenue() {
        assertThat(rejectedFields(request(NAME, "", START))).containsExactly("venue");
    }
 
    @Test
    void createTournamentRejectsAMissingOrBlankStart() {
        assertThat(rejectedFields(request(NAME, VENUE, null))).containsExactly("startTimestamp");
        assertThat(rejectedFields(request(NAME, VENUE, "  "))).containsExactly("startTimestamp");
    }
 
    @ParameterizedTest
    @ValueSource(strings = {
            "2026-09-12T10:00:00",            // no offset: ambiguous, so rejected
            "2026-09-12",                     // date only
            "not a date",
            "2026-13-45T10:00:00-05:00",      // impossible month/day
            "2026-02-30T10:00:00Z",           // date that does not exist
            "+10000-01-01T00:00:00Z"          // year the database cannot be trusted to hold
    })
    void createTournamentRejectsAnInvalidStart(String start) {
        assertThat(rejectedFields(request(NAME, VENUE, start))).containsExactly("startTimestamp");
    }
 
    @Test
    void createTournamentRejectsOverlongAndNullCharacterValues() {
        assertThat(rejectedFields(request("x".repeat(256), VENUE, START))).containsExactly("name");
        assertThat(rejectedFields(request(NAME, "Gym\0", START))).containsExactly("venue");
    }
 
    @Test
    void createTournamentReportsEveryInvalidFieldAtOnce() {
        assertThat(rejectedFields(request("", " ", "nope"))).containsExactly("name", "startTimestamp", "venue");
    }
 
    @Test
    void createTournamentRejectsAMissingRequest() {
        assertThrows(TournamentValidationException.class, () -> tournamentService.createTournament(null));
        verify(tournamentRepository, never()).saveAndFlush(any());
    }
 
    // ---- create: failed save ----
 
    static Stream<DataAccessException> databaseFailures() {
        return Stream.of(
                new DataAccessResourceFailureException("database down"),
                new DataIntegrityViolationException("constraint violated"));
    }
 
    @ParameterizedTest
    @MethodSource("databaseFailures")
    void createTournamentReportsAFailedSaveInsteadOfReturningSuccess(DataAccessException failure) {
        when(tournamentRepository.saveAndFlush(any(Tournament.class))).thenThrow(failure);
 
        assertThrows(TournamentSaveException.class,
                () -> tournamentService.createTournament(request(NAME, VENUE, START)));
    }
 
    // ---- list / get ----
 
    @Test
    void getTournamentsReturnsSavedTournamentsFromTheRepository() {
        Tournament later = Tournament.builder().name("B").venue("V").startTimestamp(Instant.parse("2026-11-14T15:00:00Z")).build();
        Tournament earlier = Tournament.builder().name("A").venue("V").startTimestamp(Instant.parse("2026-09-12T15:00:00Z")).build();
        when(tournamentRepository.findAllByOrderByStartTimestampDescIdDesc()).thenReturn(List.of(later, earlier));
 
        assertThat(tournamentService.getTournaments()).containsExactly(com.wykko.wykko_app_api.model.dto.TournamentResponse.from(later),
                com.wykko.wykko_app_api.model.dto.TournamentResponse.from(earlier));
    }
 
    @Test
    void getTournamentsReturnsAnEmptyListWhenThereAreNoTournaments() {
        when(tournamentRepository.findAllByOrderByStartTimestampDescIdDesc()).thenReturn(List.of());
 
        assertThat(tournamentService.getTournaments()).isEmpty();
    }
 
    @Test
    void getTournamentReturnsTheSelectedTournament() {
        Tournament tournament = Tournament.builder().name(NAME).venue(VENUE).startTimestamp(Instant.parse("2026-09-12T15:00:00Z")).build();
        when(tournamentRepository.getReferenceById(3L)).thenReturn(tournament);
 
        assertThat(tournamentService.getTournament(3L)).isEqualTo(com.wykko.wykko_app_api.model.dto.TournamentResponse.from(tournament));
    }
 
}
