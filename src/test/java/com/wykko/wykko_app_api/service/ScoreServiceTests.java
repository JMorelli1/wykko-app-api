package com.wykko.wykko_app_api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.model.dto.SaveScoreRequest;
import com.wykko.wykko_app_api.model.entity.Competitor;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.EventEntry;
import com.wykko.wykko_app_api.model.entity.Ring;
import com.wykko.wykko_app_api.model.entity.Score;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.ScoreRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

class ScoreServiceTests {
    private static final long TOURNAMENT_ID = 1L;
    private static final long EVENT_ID = 2L;
    private static final long ENTRY_ID = 3L;
    private static final long REGISTRATION_ID = 4L;
    private static final long SCOREKEEPER_ID = 5L;

    private final TournamentRepository tournaments = mock(TournamentRepository.class);
    private final EventRepository events = mock(EventRepository.class);
    private final EventEntryRepository entries = mock(EventEntryRepository.class);
    private final ScoreRepository scores = mock(ScoreRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ScoreService service = new ScoreService(tournaments, events, entries, scores, users);

    private final Tournament tournament = Tournament.builder().name("Tournament").build();
    private final Event event = new Event(tournament, "Forms", 5);
    private final User scorekeeper = User.builder().accountRole(AccountRole.SCOREKEEPER).build();
    private final AccountPrincipal account = new AccountPrincipal(SCOREKEEPER_ID, "Test", "Keeper",
            "keeper@example.com", AccountRole.SCOREKEEPER);
    private final EventEntry entry = mock(EventEntry.class);

    @BeforeEach
    void setUp() {
        Competitor registration = new Competitor("Ava", "Jones", tournament);
        registration.setId(REGISTRATION_ID);
        event.setId(EVENT_ID);
        event.setRing(Ring.builder().name("Ring A").tournament(tournament).build());
        scorekeeper.setId(SCOREKEEPER_ID);
        event.setScorekeeper(scorekeeper);
        when(tournaments.existsById(TOURNAMENT_ID)).thenReturn(true);
        when(users.findForUpdate(SCOREKEEPER_ID)).thenReturn(Optional.of(scorekeeper));
        when(events.findForUpdate(EVENT_ID, TOURNAMENT_ID)).thenReturn(Optional.of(event));
        when(entries.findByIdAndEventId(ENTRY_ID, EVENT_ID)).thenReturn(Optional.of(entry));
        when(entry.getEvent()).thenReturn(event);
        when(entry.getId()).thenReturn(ENTRY_ID);
        when(entry.getRegistration()).thenReturn(registration);
    }

    @Test
    void firstSaveStartsEventAndReloadsAgainstTheSameCompetitorAndChair() {
        when(scores.saveAndFlush(any(Score.class))).thenAnswer(call -> {
            assertThat(event.getStatus()).isEqualTo(EventStatus.IN_PROGRESS);
            return call.getArgument(0);
        });

        var saved = save(5, "10");

        assertThat(saved.created()).isTrue();
        assertThat(saved.score().eventId()).isEqualTo(EVENT_ID);
        assertThat(saved.score().eventEntryId()).isEqualTo(ENTRY_ID);
        assertThat(saved.score().registrationId()).isEqualTo(REGISTRATION_ID);
        assertThat(saved.score().judgeChairNumber()).isEqualTo(5);
        assertThat(saved.score().score()).isEqualByComparingTo("10");

        var persisted = new Score(entry, 5, new BigDecimal("10.000"), scorekeeper);
        when(events.findByIdAndTournamentId(EVENT_ID, TOURNAMENT_ID)).thenReturn(Optional.of(event));
        when(scores.findByEventIdOrderByEntryIdAscJudgeChairNumberAsc(EVENT_ID))
                .thenReturn(List.of(persisted));
        assertThat(service.list(account, TOURNAMENT_ID, EVENT_ID)).containsExactly(saved.score());
    }

    @Test
    void identicalRetryDoesNotWriteAndCorrectionUpdatesTheExistingScore() {
        event.setStatus(EventStatus.IN_PROGRESS);
        var existing = new Score(entry, 1, new BigDecimal("8.100"), scorekeeper);
        when(scores.findByEventIdAndEntryIdAndJudgeChairNumber(EVENT_ID, ENTRY_ID, 1)).thenReturn(Optional.of(existing));

        assertThat(save(1, "8.1").created()).isFalse();
        verify(scores, never()).saveAndFlush(any(Score.class));

        when(scores.saveAndFlush(existing)).thenReturn(existing);
        var corrected = save(1, "9.025");
        assertThat(corrected.created()).isFalse();
        assertThat(corrected.score().score()).isEqualByComparingTo("9.025");
        verify(scores).saveAndFlush(existing);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 6})
    void rejectsChairsOutsideTheConfiguredCount(int chair) {
        assertRejected(chair, "INVALID_INPUT");
        assertThat(event.getStatus()).isEqualTo(EventStatus.SETUP);
    }

    @Test
    void rejectsScoresWithoutARingAndAfterPosting() {
        event.setRing(null);
        assertRejected(1, "RING_REQUIRED");
        assertThat(event.getStatus()).isEqualTo(EventStatus.SETUP);

        event.setStatus(EventStatus.FINISHED);
        assertRejected(1, "EVENT_SCORES_LOCKED");
        assertThat(event.getStatus()).isEqualTo(EventStatus.FINISHED);
    }

    @Test
    void mapsTheEventChairScoreConstraintToADuplicateScoreConflict() {
        event.setStatus(EventStatus.IN_PROGRESS);
        when(scores.saveAndFlush(any(Score.class))).thenThrow(new DataIntegrityViolationException("Duplicate",
                new ConstraintViolationException("Duplicate", new SQLException("Duplicate", "23505"),
                        "uk_scores_event_chair_score")));

        assertThatThrownBy(() -> save(1, "8.1"))
                .isInstanceOfSatisfying(EventApiException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(409);
                    assertThat(exception.getCode()).isEqualTo("DUPLICATE_SCORE");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.000", "8.125", "10", "10.000"})
    void acceptsScoresWithinRangeAndPrecision(String value) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(new SaveScoreRequest(ENTRY_ID, 1, new BigDecimal(value)))).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.001", "10.001", "8.1234", "8.1000"})
    void rejectsScoresOutsideRangeOrPrecision(String value) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(new SaveScoreRequest(ENTRY_ID, 1, new BigDecimal(value)))).isNotEmpty();
        }
    }

    private ScoreService.SavedScore save(int chair, String score) {
        return service.save(account, TOURNAMENT_ID, EVENT_ID, ENTRY_ID, chair, new BigDecimal(score));
    }

    private void assertRejected(int chair, String code) {
        assertThatThrownBy(() -> save(chair, "8.125"))
                .isInstanceOfSatisfying(EventApiException.class, exception -> assertThat(exception.getCode()).isEqualTo(code));
        verifyNoInteractions(scores);
    }
}
