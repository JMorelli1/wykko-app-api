package com.wykko.wykko_app_api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.model.dto.CalculationResponse;
import com.wykko.wykko_app_api.model.dto.CalculationResponse.Standing;
import com.wykko.wykko_app_api.model.entity.Competitor;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.EventEntry;
import com.wykko.wykko_app_api.model.entity.Score;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.EventResultRepository;
import com.wykko.wykko_app_api.model.entity.EventResult;
import com.wykko.wykko_app_api.model.enums.ResultState;
import com.wykko.wykko_app_api.repository.ScoreRepository;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ScoreCalculationTests {
    private static final long TOURNAMENT_ID = 1L;
    private static final long EVENT_ID = 2L;

    private final ScoreRepository scores = mock(ScoreRepository.class);
    private final EventEntryRepository entries = mock(EventEntryRepository.class);
    private final EventRepository events = mock(EventRepository.class);
    private final EventResultRepository results = mock(EventResultRepository.class);
    private final ScoreService service = new ScoreService(events, entries, scores,
            mock(UserRepository.class), results);

    private final Event event = new Event(null, "Forms", 3);
    private final User keeper = User.builder().accountRole(AccountRole.SCOREKEEPER).build();
    private AccountPrincipal account;

    @BeforeEach
    void setUp() {
        keeper.setId(3L);
        event.setId(EVENT_ID);
        event.setScorekeeper(keeper);
        account = AccountPrincipal.from(keeper);
        when(events.findForUpdate(EVENT_ID, TOURNAMENT_ID)).thenReturn(Optional.of(event));
    }

    @Test
    void recalculatesAfterACorrectionAndRejectsTheStaleDraft() {
        var savedScores = scoreEvent(new int[][] {{9, 8, 9}, {8, 9, 7}, {7, 7, 8}, {6, 5, 6}, {5, 6, 5}});

        var original = calculate();
        assertThat(original.judgeCount()).isEqualTo(3);
        assertThat(original.standings())
                .extracting(Standing::firstName, Standing::placementTotal, ScoreCalculationTests::average, Standing::place)
                .containsExactly(tuple("Alex", 28L, "9.333333", 1), tuple("Blair", 24L, "8.000000", 2),
                        tuple("Casey", 20L, "6.666667", 3), tuple("Devon", 8L, "2.666667", 4),
                        tuple("Emery", 4L, "1.333333", null));
        ArgumentCaptor<List<EventResult>> writtenDraft = ArgumentCaptor.captor();
        verify(results).saveAllAndFlush(writtenDraft.capture());
        var originalDraft = writtenDraft.getValue();
        assertThat(originalDraft).extracting(EventResult::getFirstName, EventResult::getPlacementTotal, EventResult::getPlace)
                .containsExactly(tuple("Alex", 28L, 1), tuple("Blair", 24L, 2), tuple("Casey", 20L, 3),
                        tuple("Devon", 8L, 4), tuple("Emery", 4L, null));
        assertThat(event.getResultState()).isEqualTo(ResultState.DRAFT);

        savedScores.get(5).correct(new BigDecimal("9.5"), keeper);
        event.invalidateDraft();
        assertConflict("CALCULATION_REQUIRED", () -> service.post(account, TOURNAMENT_ID, EVENT_ID));

        var corrected = calculate();
        assertThat(event.getResultState()).isEqualTo(ResultState.DRAFT);
        assertThat(corrected.standings())
                .extracting(Standing::firstName, Standing::placementTotal, ScoreCalculationTests::average, Standing::place)
                .containsExactly(tuple("Blair", 28L, "9.333333", 1), tuple("Alex", 26L, "8.666667", 2),
                        tuple("Casey", 18L, "6.000000", 3), tuple("Devon", 8L, "2.666667", 4),
                        tuple("Emery", 4L, "1.333333", null));
    }

    @Test
    void rejectsAnEmptyEventWithoutCreatingADraft() {
        assertConflict("EVENT_EMPTY", this::calculate);

        verify(results, never()).saveAllAndFlush(any());
    }

    @Test
    void anOutOfRangeScoreCannotReplaceAMissingRequiredScore() {
        var savedScores = scoreEvent(new int[][] {{9, 8, 9}, {8, 9}});
        savedScores.add(new Score(savedScores.getLast().getEntry(), 4, BigDecimal.ZERO, keeper));

        assertConflict("INCOMPLETE_SCORES", this::calculate);

        verify(results, never()).saveAllAndFlush(any());
    }

    private CalculationResponse calculate() {
        return service.calculate(account, TOURNAMENT_ID, EVENT_ID);
    }

    private List<Score> scoreEvent(int[][] rawScores) {
        String[] names = {"Alex", "Blair", "Casey", "Devon", "Emery", "Finley"};
        List<EventEntry> competitors = new ArrayList<>();
        List<Score> savedScores = new ArrayList<>();
        for (int index = 0; index < rawScores.length; index++) {
            var entry = mock(EventEntry.class);
            var registration = new Competitor(names[index], "Test", null);
            registration.setId(20L + index);
            when(entry.getId()).thenReturn(10L + index);
            when(entry.getEvent()).thenReturn(event);
            when(entry.getRegistration()).thenReturn(registration);
            competitors.add(entry);
            for (int chair = 0; chair < rawScores[index].length; chair++) {
                savedScores.add(new Score(entry, chair + 1, BigDecimal.valueOf(rawScores[index][chair]), keeper));
            }
        }
        when(entries.findByEventIdOrderByCreatedAtAsc(EVENT_ID)).thenReturn(competitors.reversed());
        when(scores.findByEventIdOrderByEntryIdAscJudgeChairNumberAsc(EVENT_ID)).thenReturn(savedScores);
        return savedScores;
    }

    private static String average(Standing standing) {
        return standing.average().toPlainString();
    }

    private static void assertConflict(String code, Runnable operation) {
        assertThatThrownBy(operation::run).isInstanceOfSatisfying(EventApiException.class, exception -> {
            assertThat(exception.getStatus()).isEqualTo(409);
            assertThat(exception.getCode()).isEqualTo(code);
        });
    }
}
