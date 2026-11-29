package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.ScoreResponse;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.Score;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.ScoreRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.repository.UserRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ScoreService {
    private final TournamentRepository tournaments;
    private final EventRepository events;
    private final EventEntryRepository entries;
    private final ScoreRepository scores;
    private final UserRepository users;

    public List<ScoreResponse> list(AccountPrincipal account, Long tournamentId, Long eventId) {
        requireTournament(tournamentId);
        EventAccess.requireAssignment(requireEvent(tournamentId, eventId, false), account);
        return scores.findByEventIdOrderByEntryIdAscJudgeChairNumberAsc(eventId)
                .stream().map(ScoreResponse::from).toList();
    }

    @Transactional
    public SavedScore save(AccountPrincipal account, Long tournamentId, Long eventId,
            Long eventEntryId, int judgeChairNumber, BigDecimal value) {
        requireTournament(tournamentId);
        // Assignment and account deletion take the user lock before the event lock.
        var scorekeeper = users.findForUpdate(account.id()).orElseThrow(() ->
                new EventApiException(403, "FORBIDDEN", "Insufficient permissions"));
        Event event = requireEvent(tournamentId, eventId, true);
        EventAccess.requireAssignment(event, account);
        var entry = entries.findByIdAndEventId(eventEntryId, eventId).orElseThrow(() ->
                new EventApiException(404, "EVENT_ENTRY_NOT_FOUND", "Entry not found in the selected event"));

        requireEditableChair(event, judgeChairNumber);
        var existing = scores.findByEventIdAndEntryIdAndJudgeChairNumber(eventId, eventEntryId, judgeChairNumber);
        if (existing.isPresent() && existing.get().getValue().compareTo(value) == 0) {
            return new SavedScore(ScoreResponse.from(existing.get()), false);
        }

        BigDecimal storedValue = value.setScale(3);
        Score score = existing.orElseGet(() -> new Score(entry, judgeChairNumber, storedValue, scorekeeper));
        if (existing.isPresent()) {
            score.correct(storedValue, scorekeeper);
        }
        if (event.getStatus() == EventStatus.SETUP) {
            event.setStatus(EventStatus.IN_PROGRESS);
        }
        try {
            Score saved = scores.saveAndFlush(score);
            return new SavedScore(ScoreResponse.from(saved), existing.isEmpty());
        } catch (DataAccessException ex) {
            if (ex instanceof DataIntegrityViolationException violation
                    && PersistenceConstraints.matches(violation, "uk_scores_event_chair_score")) {
                throw new EventApiException(409, "DUPLICATE_SCORE",
                        "This judge chair has already given that score to another competitor in this event");
            }
            throw new EventApiException(500, "SCORE_SAVE_FAILED", "The score could not be saved", ex);
        }
    }

    private void requireTournament(Long tournamentId) {
        if (!tournaments.existsById(tournamentId)) {
            throw new TournamentNotFoundException(tournamentId);
        }
    }

    private Event requireEvent(Long tournamentId, Long eventId, boolean forUpdate) {
        return (forUpdate ? events.findForUpdate(eventId, tournamentId) : events.findByIdAndTournamentId(eventId, tournamentId))
                .orElseThrow(() -> new EventApiException(404, "EVENT_NOT_FOUND", "Event not found in the selected tournament"));
    }

    private static void requireEditableChair(Event event, int judgeChairNumber) {
        if (event.getStatus() == EventStatus.FINISHED) {
            throw new EventApiException(409, "EVENT_SCORES_LOCKED", "Scores cannot be changed after posting");
        }
        if (event.getRing() == null) {
            throw new EventApiException(409, "RING_REQUIRED", "Assign a ring before saving scores");
        }
        if (judgeChairNumber < 1 || judgeChairNumber > event.getJudgeCount()) {
            throw new EventApiException(400, "INVALID_INPUT", "Judge chair must be between 1 and " + event.getJudgeCount());
        }
    }

    public record SavedScore(ScoreResponse score, boolean created) {}
}
