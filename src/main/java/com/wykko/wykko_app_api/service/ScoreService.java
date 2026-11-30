package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.annotation.TournamentRequired;
import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.model.dto.CalculationResponse;
import com.wykko.wykko_app_api.model.dto.ScoreResponse;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.EventEntry;
import com.wykko.wykko_app_api.model.entity.EventResult;
import com.wykko.wykko_app_api.model.entity.Score;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.model.enums.ResultState;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.EventResultRepository;
import com.wykko.wykko_app_api.repository.ScoreRepository;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.service.StandingsCalculator.JudgeScore;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ScoreService {
    private final EventRepository events;
    private final EventEntryRepository entries;
    private final ScoreRepository scores;
    private final UserRepository users;
    private final EventResultRepository results;

    @TournamentRequired(readOnly = true, tournamentIdArgument = 1, eventNotFoundOnMissingTournament = true)
    public List<ScoreResponse> list(AccountPrincipal account, Long tournamentId, Long eventId) {
        EventAccess.requireAssignment(requireEvent(tournamentId, eventId, false), account);
        return scores.findByEventIdOrderByEntryIdAscJudgeChairNumberAsc(eventId)
                .stream().map(ScoreResponse::from).toList();
    }

    @TournamentRequired(tournamentIdArgument = 1, eventNotFoundOnMissingTournament = true)
    public SavedScore save(AccountPrincipal account, Long tournamentId, Long eventId,
            Long eventEntryId, int judgeChairNumber, BigDecimal value) {
        // Assignment and account deletion take the user lock before the event lock.
        var scorekeeper = users.findForUpdate(account.id()).orElseThrow(() ->
                new EventApiException(403, "FORBIDDEN", "Insufficient permissions"));
        Event event = lockAssignedEvent(account, tournamentId, eventId);
        var entry = entries.findByIdAndEventId(eventEntryId, eventId).orElseThrow(() ->
                new EventApiException(404, "EVENT_ENTRY_NOT_FOUND", "Entry not found in the selected event"));

        requireEditableChair(event, judgeChairNumber);
        Score score = scores.findByEventIdAndEntryIdAndJudgeChairNumber(eventId, eventEntryId, judgeChairNumber)
                .orElse(null);
        // A repeated save of the same numeric score leaves the current draft valid.
        if (score != null && score.getValue().compareTo(value) == 0) {
            return new SavedScore(ScoreResponse.from(score), false);
        }

        BigDecimal storedValue = value.setScale(3);
        boolean created = score == null;
        if (created) {
            score = new Score(entry, judgeChairNumber, storedValue, scorekeeper);
        } else {
            score.correct(storedValue, scorekeeper);
        }
        if (event.getStatus() == EventStatus.SETUP) {
            event.setStatus(EventStatus.IN_PROGRESS);
        }
        event.invalidateDraft();
        try {
            Score saved = scores.saveAndFlush(score);
            return new SavedScore(ScoreResponse.from(saved), created);
        } catch (DataAccessException ex) {
            if (ex instanceof DataIntegrityViolationException violation
                    && PersistenceConstraints.matches(violation, "uk_scores_event_chair_score")) {
                throw new EventApiException(409, "DUPLICATE_SCORE",
                        "This judge chair has already given that score to another competitor in this event");
            }
            throw new EventApiException(500, "SCORE_SAVE_FAILED", "The score could not be saved", ex);
        }
    }

    @TournamentRequired(tournamentIdArgument = 1, eventNotFoundOnMissingTournament = true)
    public CalculationResponse calculate(AccountPrincipal account, Long tournamentId, Long eventId) {
        Event event = lockAssignedEvent(account, tournamentId, eventId);
        if (event.getResultState() == ResultState.PUBLISHED) {
            throw new EventApiException(409, "EVENT_ALREADY_POSTED", "Unpost the results before calculating again");
        }
        Map<Long, EventEntry> entriesById = indexEntries(eventId);
        var scoresByChair = loadCompleteScores(event, entriesById.keySet());
        var draft = StandingsCalculator.calculate(entriesById.keySet(), scoresByChair).stream()
                .map(placement -> new EventResult(entriesById.get(placement.entryId()), placement.total(), placement.place()))
                .toList();
        replaceDraft(event, draft);
        return CalculationResponse.from(draft);
    }

    @TournamentRequired(tournamentIdArgument = 1, eventNotFoundOnMissingTournament = true)
    public void post(AccountPrincipal account, Long tournamentId, Long eventId) {
        Event event = lockAssignedEvent(account, tournamentId, eventId);
        if (event.getResultState() == ResultState.PUBLISHED) {
            throw new EventApiException(409, "EVENT_ALREADY_POSTED", "Results have already been posted for this event");
        }
        if (event.getResultState() != ResultState.DRAFT) {
            throw new EventApiException(409, "CALCULATION_REQUIRED", "Calculate and review the current results before posting");
        }
        event.setResultState(ResultState.PUBLISHED);
        event.setStatus(EventStatus.FINISHED);
    }

    @TournamentRequired(tournamentIdArgument = 1, eventNotFoundOnMissingTournament = true)
    public void unpost(AccountPrincipal account, Long tournamentId, Long eventId) {
        Event event = lockAssignedEvent(account, tournamentId, eventId);
        if (event.getResultState() != ResultState.PUBLISHED) {
            throw new EventApiException(409, "RESULTS_NOT_PUBLISHED", "No published results to unpost");
        }
        // Keep the event finished so its roster, judge count, and ring stay locked during score corrections.
        event.setResultState(ResultState.DRAFT);
    }

    @TournamentRequired(readOnly = true, tournamentIdArgument = 1, eventNotFoundOnMissingTournament = true)
    public CalculationResponse published(AccountPrincipal account, Long tournamentId, Long eventId) {
        Event event = requireEvent(tournamentId, eventId, false);
        EventAccess.requireAssignment(event, account);
        var published = results.findPublished(eventId);
        if (published.isEmpty()) {
            throw new EventApiException(404, "RESULTS_NOT_PUBLISHED", "No published results for this event");
        }
        return CalculationResponse.from(published);
    }

    private Event lockAssignedEvent(AccountPrincipal account, Long tournamentId, Long eventId) {
        // The event row lock makes score edits and standings updates wait for each other's transactions.
        Event event = requireEvent(tournamentId, eventId, true);
        EventAccess.requireAssignment(event, account);
        return event;
    }

    private void replaceDraft(Event event, List<EventResult> draft) {
        try {
            // Delete the old rows first because the database allows only one result per entry.
            results.deleteForEvent(event.getId());
            event.setResultState(ResultState.DRAFT);
            results.saveAllAndFlush(draft);
        } catch (DataAccessException ex) {
            throw new EventApiException(500, "CALCULATION_SAVE_FAILED", "The calculated standings could not be saved", ex);
        }
    }

    private Map<Long, EventEntry> indexEntries(Long eventId) {
        return entries.findByEventIdOrderByCreatedAtAsc(eventId).stream()
                .collect(Collectors.toMap(EventEntry::getId, Function.identity()));
    }

    private Event requireEvent(Long tournamentId, Long eventId, boolean forUpdate) {
        return (forUpdate ? events.findForUpdate(eventId, tournamentId) : events.findByIdAndTournamentId(eventId, tournamentId))
                .orElseThrow(() -> new EventApiException(404, "EVENT_NOT_FOUND", "Event not found in the selected tournament"));
    }

    private static void requireEditableChair(Event event, int judgeChairNumber) {
        if (event.getResultState() == ResultState.PUBLISHED) {
            throw new EventApiException(409, "EVENT_SCORES_LOCKED", "Unpost the results before changing scores");
        }
        if (event.getRing() == null) {
            throw new EventApiException(409, "RING_REQUIRED", "Assign a ring before saving scores");
        }
        if (judgeChairNumber < 1 || judgeChairNumber > event.getJudgeCount()) {
            throw new EventApiException(400, "INVALID_INPUT", "Judge chair must be between 1 and " + event.getJudgeCount());
        }
    }

    private Collection<List<JudgeScore>> loadCompleteScores(Event event, Set<Long> entryIds) {
        if (entryIds.isEmpty()) {
            throw new EventApiException(409, "EVENT_EMPTY", "Add at least one competitor before calculating results");
        }

        int judgeCount = event.getJudgeCount();
        var savedScores = scores.findByEventIdOrderByEntryIdAscJudgeChairNumberAsc(event.getId());
        Map<Integer, List<JudgeScore>> scoresByChair = new HashMap<>();
        for (Score score : savedScores) {
            int chair = score.getJudgeChairNumber();
            Long entryId = score.getEntry().getId();
            if (chair >= 1 && chair <= judgeCount && entryIds.contains(entryId)) {
                scoresByChair.computeIfAbsent(chair, ignored -> new ArrayList<>())
                        .add(new JudgeScore(entryId, score.getValue()));
            }
        }
        // The database allows one score per entry per chair, so counting scores checks that each judge scored everyone.
        if (scoresByChair.size() != judgeCount
                || scoresByChair.values().stream().anyMatch(chairScores -> chairScores.size() != entryIds.size())) {
            throw new EventApiException(409, "INCOMPLETE_SCORES", "Every competitor needs a score from every judge");
        }
        return scoresByChair.values();
    }

    public record SavedScore(ScoreResponse score, boolean created) {}
}
