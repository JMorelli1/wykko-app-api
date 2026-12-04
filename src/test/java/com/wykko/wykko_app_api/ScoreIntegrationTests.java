package com.wykko.wykko_app_api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.wykko.wykko_app_api.model.dto.CreateEventRequest;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.service.EventService;
import com.wykko.wykko_app_api.service.ScoreService;
import com.wykko.wykko_app_api.service.TournamentService;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.transaction.support.TransactionTemplate;

class ScoreIntegrationTests extends SessionHttpTestSupport {
    private final List<Long> tournamentIds = new ArrayList<>();

    @Autowired private EventService eventService;
    @Autowired private ScoreService scoreService;
    @Autowired private TournamentService tournamentService;
    @Autowired private TransactionTemplate transactions;

    @AfterEach
    void cleanScores() {
        for (long tournamentId : tournamentIds) {
            jdbc.update("DELETE FROM event_entries WHERE event_id IN (SELECT id FROM events WHERE tournament_id = ?)", tournamentId);
            jdbc.update("DELETE FROM events WHERE tournament_id = ?", tournamentId);
            jdbc.update("DELETE FROM rings WHERE tournament_id = ?", tournamentId);
            jdbc.update("DELETE FROM competitors WHERE tournament_id = ?", tournamentId);
            jdbc.update("DELETE FROM tournaments WHERE id = ?", tournamentId);
        }
    }

    @Test
    void reloadsAndCorrectsScoresWhileKeepingEventAndChairValuesIndependent() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        long tournamentId = tournament();
        var first = event(tournamentId, user.getId(), ring(tournamentId), 5);
        var second = event(tournamentId, user.getId(), ring(tournamentId), 3);
        var firstEntry = entry(first);
        var otherEntry = entry(first);
        var secondEventEntry = enter(second, firstEntry.registrationId());
        String csrf = owner.csrf();

        assertThat(node(owner.get(first.scores())).size()).isZero();
        var created = save(owner, firstEntry, 5, "8.1", csrf);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(created.headers().firstValue("Location")).contains(first.scores());
        assertThat(node(owner.get(first.path())).path("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(save(owner, firstEntry, 5, "8.100", csrf).statusCode()).isEqualTo(200);
        assertError(save(owner, otherEntry, 5, "8.100", csrf), 409, "DUPLICATE_SCORE");
        assertThat(save(owner, otherEntry, 5, "6", csrf).statusCode()).isEqualTo(201);
        assertThat(save(owner, otherEntry, 1, "8.1", csrf).statusCode()).isEqualTo(201);
        assertThat(save(owner, secondEventEntry, 1, "8.1", csrf).statusCode()).isEqualTo(201);
        assertError(save(owner, otherEntry, 5, "8.1", csrf), 409, "DUPLICATE_SCORE");

        var correction = save(owner, firstEntry, 5, "9.125", csrf);
        assertThat(correction.statusCode()).isEqualTo(200);

        var reopened = login(user);
        var scores = node(reopened.get(first.scores()));
        assertThat(scores.size()).isEqualTo(3);
        assertThat(scores.get(0)).isEqualTo(node(correction));
        assertThat(scores.get(0).path("eventId").asLong()).isEqualTo(first.eventId());
        assertThat(scores.get(0).path("eventEntryId").asLong()).isEqualTo(firstEntry.entryId());
        assertThat(scores.get(0).path("registrationId").asLong()).isEqualTo(firstEntry.registrationId());
        assertThat(scores.get(0).path("judgeChairNumber").asInt()).isEqualTo(5);
        assertThat(scores.get(0).path("score").decimalValue()).isEqualByComparingTo("9.125");
        assertThat(scores.get(1).path("judgeChairNumber").asInt()).isEqualTo(1);
        assertThat(scores.get(2).path("score").decimalValue()).isEqualByComparingTo("6.000");
        assertThat(node(reopened.get(second.scores())).size()).isEqualTo(1);
        assertThat(save(owner, otherEntry, 5, "8.1", csrf).statusCode()).isEqualTo(200);
    }

    @Test
    void invalidRequestsDoNotStartTheEvent() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), null, 3);
        var entry = entry(event);
        String csrf = owner.csrf();

        assertError(save(owner, entry, 1, "8.125", csrf), 409, "RING_REQUIRED");
        jdbc.update("UPDATE events SET ring_id = ? WHERE id = ?", ring(tournamentId), event.eventId());

        for (String invalid : List.of("-0.001", "10.001", "8.1234", "8.1000", "null", "\"8.1\"")) {
            assertError(save(owner, entry, 1, invalid, csrf), 400, "INVALID_INPUT");
        }
        for (String invalidBody : List.of(
                "{\"judgeChairNumber\":1,\"score\":8.125}",
                "{\"entryId\":%d,\"score\":8.125}".formatted(entry.entryId()),
                "{\"entryId\":%d.5,\"judgeChairNumber\":1,\"score\":8.125}".formatted(entry.entryId()),
                "{\"entryId\":%d,\"judgeChairNumber\":1.5,\"score\":8.125}".formatted(entry.entryId()))) {
            assertError(owner.send("PUT", event.scores(), invalidBody, "application/json", csrf), 400, "INVALID_INPUT");
        }
        assertError(save(owner, entry, 0, "8.125", csrf), 400, "INVALID_INPUT");
        assertError(save(owner, entry, 4, "8.125", csrf), 400, "INVALID_INPUT");
        assertThat(node(owner.get(event.path())).path("status").asString()).isEqualTo("SETUP");
        assertThat(node(owner.get(event.scores())).size()).isZero();

        assertThat(save(owner, entry, 1, "0", csrf).statusCode()).isEqualTo(201);
        var saved = node(owner.get(event.scores()));
        assertThat(saved.size()).isEqualTo(1);
        assertThat(saved.get(0).path("score").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void scoreRoutesEnforceScorekeeperAssignmentAndScopeEntriesToTheEvent() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var replacement = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        var other = login(replacement);
        var admin = login(account(AccountRole.ADMIN));
        long tournamentId = tournament();
        long foreignTournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 3);
        var entry = entry(event);
        var foreignEvent = event(foreignTournamentId, user.getId(), ring(foreignTournamentId), 3);
        var foreignEntry = entry(foreignEvent);
        String csrf = owner.csrf();

        assertError(browser().get(event.scores()), 401, "UNAUTHENTICATED");
        assertError(other.get(event.scores()), 403, "FORBIDDEN");
        assertError(save(other, entry, 1, "9", other.csrf()), 403, "FORBIDDEN");
        assertError(save(owner, entry, 1, "9", null), 403, "INVALID_CSRF");
        assertError(owner.get(new ScoringEvent(tournamentId, foreignEvent.eventId()).scores()), 404, "EVENT_NOT_FOUND");
        assertError(save(owner, new Entry(event, foreignEntry.entryId(), foreignEntry.registrationId()), 1, "9", csrf),
                404, "EVENT_ENTRY_NOT_FOUND");
        assertError(admin.get(new ScoringEvent(tournamentId, foreignEvent.eventId()).scores()), 404, "EVENT_NOT_FOUND");
        assertError(save(admin, new Entry(event, foreignEntry.entryId(), foreignEntry.registrationId()), 1, "9", admin.csrf()),
                404, "EVENT_ENTRY_NOT_FOUND");

        assertThat(save(owner, entry, 1, "8", csrf).statusCode()).isEqualTo(201);
        String assignment = "{\"eventId\":%d,\"scorekeeperId\":%d}".formatted(event.eventId(), replacement.getId());
        assertThat(admin.send("PATCH", event.collection() + "/assignScorekeeper", assignment, "application/json", admin.csrf())
                .statusCode()).isEqualTo(200);
        assertError(save(owner, entry, 1, "7", csrf), 403, "FORBIDDEN");
        assertThat(node(other.get(event.scores())).get(0).path("score").decimalValue()).isEqualByComparingTo("8");
        assertThat(save(other, entry, 1, "7", other.csrf()).statusCode()).isEqualTo(200);

        assertThat(admin.send("DELETE", "/users/" + replacement.getId(), null, null, admin.csrf()).statusCode())
                .isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT scorekeeper_id FROM scores WHERE event_entry_id = ?", Long.class, entry.entryId()))
                .isNull();
    }

    @Test
    void allScoreRoutesReturnEventNotFoundForAMissingTournament() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 1);
        var entry = entry(event);
        var missing = new ScoringEvent(Long.MAX_VALUE, event.eventId());
        var entryAtMissingTournament = new Entry(missing, entry.entryId(), entry.registrationId());
        String csrf = owner.csrf();

        assertError(owner.get(missing.scores()), 404, "EVENT_NOT_FOUND");
        assertError(save(owner, entryAtMissingTournament, 1, "9", csrf), 404, "EVENT_NOT_FOUND");
        assertError(calculate(owner, missing, csrf), 404, "EVENT_NOT_FOUND");
        assertError(resultAction(owner, missing, "post", csrf), 404, "EVENT_NOT_FOUND");
        assertError(resultAction(owner, missing, "unpost", csrf), 404, "EVENT_NOT_FOUND");
        assertError(owner.get(missing.scores() + "/published"), 404, "EVENT_NOT_FOUND");
    }

    @Test
    void concurrentWritesOfTheSameChairAndValueCommitOnce() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        var secondSession = login(user);
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 3);
        var first = entry(event);
        var second = entry(event);
        String ownerCsrf = owner.csrf();
        String otherCsrf = secondSession.csrf();
        var start = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstSave = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return save(owner, first, 1, "8.125", ownerCsrf);
            });
            var secondSave = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return save(secondSession, second, 1, "8.125", otherCsrf);
            });
            var responses = List.of(firstSave.get(15, TimeUnit.SECONDS), secondSave.get(15, TimeUnit.SECONDS));
            assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201, 409);
            assertError(responses.stream().filter(response -> response.statusCode() == 409).findFirst().orElseThrow(),
                    409, "DUPLICATE_SCORE");
        }
        assertThat(node(owner.get(event.scores())).size()).isEqualTo(1);
        assertThat(node(owner.get(event.path())).path("status").asString()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void startingScoringFreezesJudgeCountAndProtectsTheActiveRingAndRoster() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        var admin = login(account(AccountRole.ADMIN));
        long tournamentId = tournament();
        long originalRing = ring(tournamentId);
        long newRing = ring(tournamentId);
        var event = event(tournamentId, user.getId(), originalRing, 3);
        var scoredEntry = entry(event);
        var unscoredEntry = entry(event);
        String csrf = admin.csrf();

        assertThat(save(owner, scoredEntry, 3, "8.125", owner.csrf()).statusCode()).isEqualTo(201);
        assertError(admin.send("PATCH", event.path(), "{\"judgeCount\":1}", "application/json", csrf),
                409, "JUDGE_COUNT_LOCKED");
        assertError(admin.send("DELETE", ringPath(tournamentId, originalRing), null, null, csrf), 409, "RING_DELETE_BLOCKED");
        assertError(admin.send("DELETE", "/tournaments/" + tournamentId + "/competitors/" + unscoredEntry.registrationId(),
                null, null, csrf), 409, "DELETE_BLOCKED");

        var reassigned = assignRing(admin, event, newRing, csrf);
        assertThat(reassigned.statusCode()).isEqualTo(200);
        assertThat(node(reassigned).path("ring").path("ringId").asLong()).isEqualTo(newRing);
        assertThat(node(reassigned).path("judgeCount").asInt()).isEqualTo(3);
        assertThat(admin.send("DELETE", ringPath(tournamentId, originalRing), null, null, csrf).statusCode()).isEqualTo(204);
        assertThat(node(owner.get(event.scores())).get(0).path("score").decimalValue()).isEqualByComparingTo("8.125");

        jdbc.update("UPDATE events SET status = 'FINISHED' WHERE id = ?", event.eventId());
        assertError(assignRing(admin, event, newRing, csrf), 409, "EVENT_RING_LOCKED");
    }

    @Test
    void aFinishedEventKeepsItsRingWhileTheNextEventUsesIt() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        var admin = login(account(AccountRole.ADMIN));
        long tournamentId = tournament();
        long ringId = ring(tournamentId);
        var first = event(tournamentId, user.getId(), ringId, 3);
        var next = event(tournamentId, user.getId(), null, 3);
        String ownerCsrf = owner.csrf();
        String adminCsrf = admin.csrf();

        assertThat(save(owner, entry(first), 1, "8", ownerCsrf).statusCode()).isEqualTo(201);
        assertError(assignRing(admin, next, ringId, adminCsrf), 409, "RING_ALREADY_ASSIGNED");
        assertThat(node(owner.get(next.path() + "/available-rings")).size()).isZero();

        jdbc.update("UPDATE events SET status = 'FINISHED' WHERE id = ?", first.eventId());
        var choices = node(owner.get(next.path() + "/available-rings"));
        assertThat(choices.size()).isEqualTo(1);
        assertThat(choices.get(0).path("ringId").asLong()).isEqualTo(ringId);
        var assignment = assignRing(admin, next, ringId, adminCsrf);
        assertThat(assignment.statusCode()).isEqualTo(200);
        assertThat(node(assignment).path("ring").path("ringId").asLong()).isEqualTo(ringId);
        assertError(admin.send("DELETE", ringPath(tournamentId, ringId), null, null, adminCsrf), 409, "RING_DELETE_BLOCKED");
        assertThat(save(owner, entry(next), 1, "9", ownerCsrf).statusCode()).isEqualTo(201);

        var finished = node(owner.get(first.path()));
        assertThat(finished.path("status").asString()).isEqualTo("FINISHED");
        assertThat(finished.path("ring").path("ringId").asLong()).isEqualTo(ringId);
        assertThat(node(owner.get(first.scores())).get(0).path("score").decimalValue()).isEqualByComparingTo("8");
        assertThat(node(owner.get(next.path())).path("status").asString()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void calculationRequiresAssignmentCsrfAndCompleteScores() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        var other = login(account(AccountRole.SCOREKEEPER));
        var admin = login(account(AccountRole.ADMIN));
        var anonymous = browser();
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 1);
        String csrf = owner.csrf();

        assertError(calculate(anonymous, event, anonymous.csrf()), 401, "UNAUTHENTICATED");
        assertError(calculate(owner, event, null), 403, "INVALID_CSRF");
        assertError(calculate(other, event, other.csrf()), 403, "FORBIDDEN");
        assertError(calculate(admin, event, admin.csrf()), 409, "EVENT_EMPTY");
        assertError(calculate(owner, new ScoringEvent(tournament(), event.eventId()), csrf), 404, "EVENT_NOT_FOUND");
        assertError(calculate(owner, event, csrf), 409, "EVENT_EMPTY");
        var entry = entry(event);
        assertError(calculate(owner, event, csrf), 409, "INCOMPLETE_SCORES");

        assertThat(save(owner, entry, 1, "0", csrf).statusCode()).isEqualTo(201);
        var calculation = calculate(owner, event, csrf);
        assertThat(calculation.statusCode()).isEqualTo(200);
        var body = node(calculation);
        assertThat(body.path("eventId").asLong()).isEqualTo(event.eventId());
        assertThat(body.path("judgeCount").asInt()).isEqualTo(1);
        assertThat(body.has("calculationId")).isFalse();
        assertThat(body.path("standings").size()).isEqualTo(1);
        var standing = body.path("standings").get(0);
        assertThat(standing.path("eventEntryId").asLong()).isEqualTo(entry.entryId());
        assertThat(standing.path("registrationId").asLong()).isEqualTo(entry.registrationId());
        assertThat(standing.path("firstName").asString()).isEqualTo("Ava");
        assertThat(standing.path("lastName").asString()).isEqualTo("Jones");
        assertThat(standing.path("placementTotal").asLong()).isEqualTo(10);
        assertThat(standing.path("average").decimalValue()).isEqualByComparingTo("10");
        assertThat(standing.path("place").asInt()).isEqualTo(1);
        assertThat(node(owner.get(event.path())).path("status").asString()).isEqualTo("IN_PROGRESS");

        assertThat(resultAction(owner, event, "post", csrf).statusCode()).isEqualTo(204);
        assertError(calculate(owner, event, csrf), 409, "EVENT_ALREADY_POSTED");
    }

    @Test
    void storesAndReturnsEveryEntryIncludingUnrankedEntriesAndFourthPlaceTies() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 3);
        String csrf = owner.csrf();
        int[][] scores = {{9, 9, 9}, {8, 8, 8}, {7, 7, 7}, {6, 5, 4}, {5, 6, 5}, {4, 4, 6}, {3, 3, 3}};
        for (int[] rawScores : scores) {
            var entry = entry(event);
            for (int chair = 1; chair <= rawScores.length; chair++) {
                assertThat(save(owner, entry, chair, Integer.toString(rawScores[chair - 1]), csrf).statusCode())
                        .isEqualTo(201);
            }
        }

        var response = calculate(owner, event, csrf);
        assertThat(response.statusCode()).isEqualTo(200);
        var body = node(response);
        var standings = body.path("standings");
        List<Integer> places = new ArrayList<>();
        standings.forEach(row -> places.add(row.path("place").isNull() ? null : row.path("place").asInt()));
        assertThat(places).containsExactly(1, 2, 3, 4, 4, 4, null);
        assertThat(standings.get(6).path("placementTotal").asLong()).isZero();
        assertThat(standings.get(6).path("average").decimalValue()).isEqualByComparingTo("0");

        var draft = storedResults(event);
        assertThat(draft).extracting(StoredResult::place, StoredResult::total)
                .containsExactly(tuple(1, 30L), tuple(2, 24L), tuple(3, 18L), tuple(4, 4L), tuple(4, 4L),
                        tuple(4, 4L), tuple(null, 0L));
        assertThat(draft.get(3).average()).isBetween(new BigDecimal("1.333333"), new BigDecimal("1.333334"));
    }

    @Test
    void postsUnpostsAndPublishesCorrectedStandingsWithoutReopeningPerformances() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        var other = login(account(AccountRole.SCOREKEEPER));
        var admin = login(account(AccountRole.ADMIN));
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 1);
        var first = entry(event);
        var second = entry(event);
        String csrf = owner.csrf();
        String publishedPath = event.scores() + "/published";

        assertError(resultAction(owner, event, "post", csrf), 409, "CALCULATION_REQUIRED");
        assertThat(save(owner, first, 1, "8", csrf).statusCode()).isEqualTo(201);
        assertThat(save(owner, second, 1, "9", csrf).statusCode()).isEqualTo(201);
        var calculated = calculate(owner, event, csrf);
        assertThat(calculated.statusCode()).isEqualTo(200);
        var originalRows = storedResults(event);
        assertThat(resultState(owner, event)).isEqualTo("DRAFT");
        assertError(owner.get(publishedPath), 404, "RESULTS_NOT_PUBLISHED");
        assertError(resultAction(owner, event, "post", null), 403, "INVALID_CSRF");
        assertError(resultAction(other, event, "post", other.csrf()), 403, "FORBIDDEN");

        assertThat(resultAction(owner, event, "post", csrf).statusCode()).isEqualTo(204);
        assertThat(node(owner.get(event.path())).path("status").asString()).isEqualTo("FINISHED");
        assertThat(resultState(owner, event)).isEqualTo("PUBLISHED");
        var published = admin.get(publishedPath);
        assertThat(published.statusCode()).isEqualTo(200);
        assertThat(node(published)).isEqualTo(node(calculated));
        assertError(other.get(publishedPath), 403, "FORBIDDEN");
        assertError(save(owner, first, 1, "10", csrf), 409, "EVENT_SCORES_LOCKED");
        assertError(resultAction(other, event, "unpost", other.csrf()), 403, "FORBIDDEN");

        assertThat(resultAction(owner, event, "unpost", csrf).statusCode()).isEqualTo(204);
        assertThat(resultState(owner, event)).isEqualTo("DRAFT");
        assertError(owner.get(publishedPath), 404, "RESULTS_NOT_PUBLISHED");
        assertThat(node(owner.get(event.path())).path("status").asString()).isEqualTo("FINISHED");
        assertThat(save(owner, first, 1, "8.000", csrf).statusCode()).isEqualTo(200);
        assertError(save(owner, first, 1, "9", csrf), 409, "DUPLICATE_SCORE");
        assertThat(resultState(owner, event)).isEqualTo("DRAFT");
        assertThat(resultAction(owner, event, "post", csrf).statusCode()).isEqualTo(204);
        assertThat(storedResults(event)).isEqualTo(originalRows);

        assertThat(resultAction(owner, event, "unpost", csrf).statusCode()).isEqualTo(204);
        assertThat(save(owner, first, 1, "10", csrf).statusCode()).isEqualTo(200);
        assertThat(resultState(owner, event)).isEqualTo("STALE");
        assertThat(storedResults(event)).isEqualTo(originalRows);
        assertError(resultAction(owner, event, "post", csrf), 409, "CALCULATION_REQUIRED");
        assertThat(calculate(owner, event, csrf).statusCode()).isEqualTo(200);
        assertThat(resultState(owner, event)).isEqualTo("DRAFT");
        assertThat(resultAction(owner, event, "post", csrf).statusCode()).isEqualTo(204);
        assertThat(node(owner.get(publishedPath)).path("standings").get(0).path("eventEntryId").asLong())
                .isEqualTo(first.entryId());
        assertThat(node(owner.get(event.path())).path("status").asString()).isEqualTo("FINISHED");
    }

    @Test
    void setupChangesInvalidateTheDraft() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        var event = event(tournament(), user.getId(), null, 1);
        String csrf = owner.csrf();
        var second = entry(event);
        // Only setup permits changes to the panel or roster. Prepare an event with a draft in that state.
        jdbc.update("UPDATE events SET result_state = 'DRAFT' WHERE id = ?", event.eventId());
        assertThat(owner.send("PATCH", event.path(), "{\"judgeCount\":3}", "application/json", csrf).statusCode())
                .isEqualTo(200);
        assertThat(resultState(owner, event)).isEqualTo("STALE");

        jdbc.update("UPDATE events SET result_state = 'DRAFT' WHERE id = ?", event.eventId());
        jdbc.update("DELETE FROM event_entries WHERE id = ?", second.entryId());
        assertThat(owner.send("POST", event.path() + "/entries", "{\"registrationId\":" + second.registrationId() + "}",
                "application/json", csrf).statusCode()).isEqualTo(201);
        assertThat(resultState(owner, event)).isEqualTo("STALE");
    }

    @Test
    void rollsBackDraftReplacementIfAnInsertFails() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 1);
        var entry = entry(event);
        String csrf = owner.csrf();
        assertThat(save(owner, entry, 1, "8", csrf).statusCode()).isEqualTo(201);
        assertThat(calculate(owner, event, csrf).statusCode()).isEqualTo(200);
        assertThat(save(owner, entry, 1, "9", csrf).statusCode()).isEqualTo(200);
        var staleRows = storedResults(event);
        assertThat(staleRows).hasSize(1);
        assertThat(resultState(owner, event)).isEqualTo("STALE");

        jdbc.execute("""
                ALTER TABLE event_results ADD CONSTRAINT test_reject_result_insert
                CHECK (event_id <> %d) NOT VALID
                """.formatted(event.eventId()));
        try {
            assertError(calculate(owner, event, csrf), 500, "CALCULATION_SAVE_FAILED");
            assertThat(storedResults(event)).isEqualTo(staleRows);
            assertThat(resultState(owner, event)).isEqualTo("STALE");
        } finally {
            jdbc.execute("ALTER TABLE event_results DROP CONSTRAINT test_reject_result_insert");
        }
        assertThat(calculate(owner, event, csrf).statusCode()).isEqualTo(200);
        assertThat(resultState(owner, event)).isEqualTo("DRAFT");
    }

    @Test
    void postingHoldsTheEventLockUntilTheTransactionEnds() throws Exception {
        var user = account(AccountRole.SCOREKEEPER);
        var principal = AccountPrincipal.from(user);
        var owner = login(user);
        long tournamentId = tournament();
        var event = event(tournamentId, user.getId(), ring(tournamentId), 1);
        var entry = entry(event);
        String csrf = owner.csrf();
        assertThat(save(owner, entry, 1, "8", csrf).statusCode()).isEqualTo(201);
        assertThat(calculate(owner, event, csrf).statusCode()).isEqualTo(200);

        assertCompetingWriteWaits(
                () -> scoreService.post(principal, tournamentId, event.eventId()),
                () -> jdbc.queryForObject("SELECT id FROM events WHERE id = ? FOR NO KEY UPDATE",
                        Long.class, event.eventId()));
        assertThat(resultState(owner, event)).isEqualTo("PUBLISHED");
        assertError(save(owner, entry, 1, "10", csrf), 409, "EVENT_SCORES_LOCKED");
    }

    @Test
    void onlyAdministratorsCanCloseAndAnEmptyTournamentCanClose() throws Exception {
        var admin = login(account(AccountRole.ADMIN));
        var keeper = login(account(AccountRole.SCOREKEEPER));
        var signedOut = browser();
        var created = send(admin, "POST", "/tournaments",
                "{\"name\":\"Empty\",\"venue\":\"Hall\",\"startTimestamp\":\"2026-12-01T15:00:00Z\"}");
        assertThat(created.statusCode()).isEqualTo(201);
        long id = node(created).path("tournamentId").asLong();
        tournamentIds.add(id);
        assertThat(node(created).path("status").asString()).isEqualTo("SETUP");
        String path = "/tournaments/" + id;

        assertError(send(signedOut, "POST", path + "/close", null), 401, "UNAUTHENTICATED");
        assertError(send(keeper, "POST", path + "/close", null), 403, "FORBIDDEN");
        assertError(admin.send("POST", path + "/close", null, null, null), 403, "INVALID_CSRF");
        assertError(send(admin, "POST", "/tournaments/" + Long.MAX_VALUE + "/close", null),
                404, "TOURNAMENT_NOT_FOUND");
        assertThat(node(admin.get(path)).path("status").asString()).isEqualTo("SETUP");

        var closed = send(admin, "POST", path + "/close", null);
        assertThat(closed.statusCode()).isEqualTo(200);
        assertThat(node(closed).path("status").asString()).isEqualTo("CLOSED");
        assertThat(node(send(admin, "POST", path + "/close", null))).isEqualTo(node(closed));
    }

    @Test
    void closureRejectsAllTournamentWritesAndKeepsPublishedResultsAndAccountsAvailable() throws Exception {
        var admin = login(account(AccountRole.ADMIN));
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        long tournamentId = tournament();
        long ringId = ring(tournamentId);
        var event = event(tournamentId, user.getId(), ringId, 1);
        var entry = entry(event);
        String tournamentPath = "/tournaments/" + tournamentId;
        String closePath = tournamentPath + "/close";
        String publishedPath = event.scores() + "/published";
        String csrf = owner.csrf();

        assertThat(send(admin, "POST", tournamentPath + "/activate", null).statusCode()).isEqualTo(200);
        assertError(send(admin, "POST", closePath, null), 409, "TOURNAMENT_EVENTS_NOT_POSTED");
        publish(owner, entry);
        assertThat(resultAction(owner, event, "unpost", csrf).statusCode()).isEqualTo(204);
        assertThat(node(admin.get(event.path())).path("status").asString()).isEqualTo("FINISHED");
        assertError(send(admin, "POST", closePath, null), 409, "TOURNAMENT_EVENTS_NOT_POSTED");
        assertThat(node(admin.get(tournamentPath)).path("status").asString()).isEqualTo("ACTIVE");
        assertThat(resultAction(owner, event, "post", csrf).statusCode()).isEqualTo(204);

        var published = node(admin.get(publishedPath));
        assertThat(send(admin, "POST", closePath, null).statusCode()).isEqualTo(200);
        var closed = node(admin.get(tournamentPath));
        assertThat(closed.path("status").asString()).isEqualTo("CLOSED");
        assertThat(node(admin.get("/tournaments"))).contains(closed);

        String rings = tournamentPath + "/rings";
        String registration = "{\"firstName\":\"New\",\"lastName\":\"Name\"}";
        String competitors = tournamentPath + "/competitors";
        String eventDetails = "{\"name\":\"New event\",\"judgeCount\":1}";
        assertClosed(send(admin, "POST", rings, "{\"name\":\"New ring\"}"));
        assertClosed(send(admin, "PATCH", rings + "/" + ringId, "{\"name\":\"Renamed ring\"}"));
        assertClosed(send(admin, "DELETE", rings + "/" + ringId, null));
        assertClosed(send(admin, "POST", competitors, registration));
        assertClosed(send(admin, "PATCH", competitors + "/" + entry.registrationId(), registration));
        assertClosed(send(admin, "DELETE", competitors + "/" + entry.registrationId(), null));
        assertClosed(send(admin, "POST", event.collection(), eventDetails));
        assertClosed(send(owner, "PATCH", event.path(), eventDetails));
        assertClosed(send(admin, "DELETE", event.path(), null));
        assertClosed(assignRing(admin, event, ringId, admin.csrf()));
        assertClosed(send(admin, "PATCH", event.collection() + "/assignScorekeeper",
                "{\"eventId\":%d,\"scorekeeperId\":null}".formatted(event.eventId())));
        assertClosed(send(owner, "POST", event.path() + "/entries",
                "{\"registrationId\":%d}".formatted(entry.registrationId())));
        assertClosed(save(owner, entry, 1, "9", csrf));
        String adminCsrf = admin.csrf();
        assertClosed(save(admin, entry, 1, "9", adminCsrf));
        for (String action : List.of("calculate", "post", "unpost")) {
            assertClosed(resultAction(owner, event, action, csrf));
            assertClosed(resultAction(admin, event, action, adminCsrf));
        }

        assertThat(node(admin.get(tournamentPath))).isEqualTo(closed);
        assertThat(admin.get(rings).statusCode()).isEqualTo(200);
        assertThat(admin.get(competitors).statusCode()).isEqualTo(200);
        assertThat(owner.get(event.collection()).statusCode()).isEqualTo(200);
        assertThat(owner.get(event.path() + "/entries").statusCode()).isEqualTo(200);
        assertThat(owner.get(event.scores()).statusCode()).isEqualTo(200);
        assertThat(node(admin.get(event.scores()))).isEqualTo(node(owner.get(event.scores())));
        assertThat(node(owner.get(publishedPath))).isEqualTo(published);
        assertThat(owner.get("/auth/me").statusCode()).isEqualTo(200);
        assertThat(send(admin, "DELETE", "/users/" + user.getId(), null).statusCode()).isEqualTo(204);
        assertThat(node(admin.get(event.path())).path("scorekeeperId").isNull()).isTrue();
        assertThat(node(admin.get(publishedPath))).isEqualTo(published);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void closeAndEventCreationUseTheSameTournamentLock(boolean closeFirst) throws Exception {
        var admin = login(account(AccountRole.ADMIN));
        long id = tournament();
        String closePath = "/tournaments/" + id + "/close";
        String eventsPath = "/tournaments/" + id + "/events";
        Runnable close = () -> tournamentService.closeTournament(id);
        Runnable create = () -> eventService.create(id, new CreateEventRequest("Forms", 1));

        assertCompetingWriteWaits(closeFirst ? close : create, closeFirst ? create : close);

        if (closeFirst) {
            assertClosed(send(admin, "POST", eventsPath, "{\"name\":\"Forms\",\"judgeCount\":1}"));
            assertThat(node(admin.get(eventsPath)).isEmpty()).isTrue();
        } else {
            assertError(send(admin, "POST", closePath, null), 409, "TOURNAMENT_EVENTS_NOT_POSTED");
            assertThat(node(admin.get("/tournaments/" + id)).path("status").asString()).isEqualTo("SETUP");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void closeAndUnpostUseTheSameTournamentLock(boolean closeFirst) throws Exception {
        var admin = login(account(AccountRole.ADMIN));
        var user = account(AccountRole.SCOREKEEPER);
        var owner = login(user);
        long id = tournament();
        var event = event(id, user.getId(), ring(id), 1);
        publish(owner, entry(event));
        Runnable close = () -> tournamentService.closeTournament(id);
        Runnable unpost = () -> scoreService.unpost(AccountPrincipal.from(user), id, event.eventId());

        assertCompetingWriteWaits(closeFirst ? close : unpost, closeFirst ? unpost : close);

        if (closeFirst) {
            assertClosed(resultAction(owner, event, "unpost", owner.csrf()));
            assertThat(resultState(owner, event)).isEqualTo("PUBLISHED");
        } else {
            assertError(send(admin, "POST", "/tournaments/" + id + "/close", null),
                    409, "TOURNAMENT_EVENTS_NOT_POSTED");
            assertThat(resultState(owner, event)).isEqualTo("DRAFT");
        }
    }

    private void assertCompetingWriteWaits(Runnable first, Runnable competing) throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            transactions.executeWithoutResult(status -> {
                first.run();
                var attempt = executor.submit(() -> transactions.executeWithoutResult(competingStatus -> {
                    jdbc.execute("SET LOCAL lock_timeout = '500ms'");
                    competing.run();
                }));
                assertThatThrownBy(() -> attempt.get(10, TimeUnit.SECONDS))
                        .isInstanceOf(ExecutionException.class)
                        .satisfies(error -> assertThat(NestedExceptionUtils.getMostSpecificCause(error))
                                .isInstanceOfSatisfying(SQLException.class, sql -> assertThat(sql.getSQLState()).isEqualTo("55P03")));
            });
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void administratorCanScoreAndPublishRegardlessOfAssignment(boolean assigned) throws Exception {
        var administrator = account(AccountRole.ADMIN);
        var admin = login(administrator);
        var keeper = account(AccountRole.SCOREKEEPER);
        Long assignedId = assigned ? keeper.getId() : null;
        long tournamentId = tournament();
        var event = event(tournamentId, assignedId, ring(tournamentId), 1);
        var first = entry(event);
        var second = entry(event);
        var otherEvent = event(tournamentId, null, null, 1);
        var otherEntry = entry(otherEvent);
        assertError(save(admin, new Entry(event, otherEntry.entryId(), otherEntry.registrationId()), 1, "8", admin.csrf()),
                404, "EVENT_ENTRY_NOT_FOUND");
        assertError(save(admin, otherEntry, 1, "8", admin.csrf()), 409, "RING_REQUIRED");
        String csrf = admin.csrf();
        var permissions = node(admin.get("/auth/me")).path("permissions");
        for (String permission : List.of("scores:write", "scores:calculate", "scores:post", "scores:unpost")) {
            assertThat(permissions.valueStream().map(value -> value.asString())).contains(permission);
        }
        assertThat(node(admin.get(event.scores()))).isEmpty();
        assertError(save(admin, first, 1, "8", null), 403, "INVALID_CSRF");
        assertThat(save(admin, first, 1, "8", csrf).statusCode()).isEqualTo(201);
        assertError(calculate(admin, event, csrf), 409, "INCOMPLETE_SCORES");
        assertThat(save(admin, second, 1, "9", csrf).statusCode()).isEqualTo(201);
        assertThat(node(admin.get(event.scores())).size()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT scorekeeper_id FROM scores WHERE event_entry_id = ?", Long.class, first.entryId()))
                .isEqualTo(administrator.getId());

        assertThat(calculate(admin, event, csrf).statusCode()).isEqualTo(200);
        assertThat(resultAction(admin, event, "post", csrf).statusCode()).isEqualTo(204);
        assertError(save(admin, first, 1, "10", csrf), 409, "EVENT_SCORES_LOCKED");
        assertThat(resultAction(admin, event, "unpost", csrf).statusCode()).isEqualTo(204);
        assertThat(save(admin, first, 1, "10", csrf).statusCode()).isEqualTo(200);
        assertThat(resultState(admin, event)).isEqualTo("STALE");
        assertError(resultAction(admin, event, "post", csrf), 409, "CALCULATION_REQUIRED");
        assertThat(calculate(admin, event, csrf).statusCode()).isEqualTo(200);
        assertThat(resultAction(admin, event, "post", csrf).statusCode()).isEqualTo(204);
        var published = admin.get(event.scores() + "/published");
        assertThat(published.statusCode()).isEqualTo(200);
        assertThat(node(published).path("standings").path(0).path("eventEntryId").asLong()).isEqualTo(first.entryId());
        assertThat(jdbc.queryForObject("SELECT scorekeeper_id FROM scores WHERE event_entry_id = ?", Long.class, first.entryId()))
                .isEqualTo(administrator.getId());
        assertThat(jdbc.queryForObject("SELECT scorekeeper_id FROM events WHERE id = ?", Long.class, event.eventId()))
                .isEqualTo(assignedId);
    }

    private void publish(Browser owner, Entry entry) throws Exception {
        String csrf = owner.csrf();
        assertThat(save(owner, entry, 1, "8", csrf).statusCode()).isEqualTo(201);
        assertThat(calculate(owner, entry.event(), csrf).statusCode()).isEqualTo(200);
        assertThat(resultAction(owner, entry.event(), "post", csrf).statusCode()).isEqualTo(204);
    }

    private HttpResponse<String> send(Browser browser, String method, String path, String body) throws Exception {
        return browser.send(method, path, body, body == null ? null : "application/json", browser.csrf());
    }

    private void assertClosed(HttpResponse<String> response) {
        assertError(response, 409, "TOURNAMENT_CLOSED");
    }

    private List<StoredResult> storedResults(ScoringEvent event) {
        return jdbc.query("""
                SELECT id, final_rank, total_placement_points, avg_placement_points
                FROM event_results WHERE event_id = ?
                ORDER BY final_rank NULLS LAST, event_entry_id
                """, (row, index) -> new StoredResult(row.getLong("id"), row.getObject("final_rank", Integer.class),
                row.getLong("total_placement_points"), row.getBigDecimal("avg_placement_points")), event.eventId());
    }

    private String resultState(Browser owner, ScoringEvent event) throws Exception {
        return node(owner.get(event.path())).path("resultState").asString();
    }

    private HttpResponse<String> resultAction(Browser browser, ScoringEvent event, String action, String csrf) throws Exception {
        return browser.send("POST", event.scores() + "/" + action, null, null, csrf);
    }

    private HttpResponse<String> calculate(Browser browser, ScoringEvent event, String csrf) throws Exception {
        return browser.send("POST", event.scores() + "/calculate", null, null, csrf);
    }

    private long tournament() {
        long tournamentId = jdbc.queryForObject(
                "INSERT INTO tournaments (name, venue, start_timestamp) VALUES ('Scoring', 'Venue', now()) RETURNING id",
                Long.class);
        tournamentIds.add(tournamentId);
        return tournamentId;
    }

    private long ring(long tournamentId) {
        return jdbc.queryForObject("INSERT INTO rings (tournament_id, name) VALUES (?, 'Ring') RETURNING id", Long.class, tournamentId);
    }

    private ScoringEvent event(long tournamentId, Long scorekeeperId, Long ringId, int judgeCount) {
        long eventId = jdbc.queryForObject("""
                INSERT INTO events (tournament_id, scorekeeper_id, ring_id, name, judge_count)
                VALUES (?, ?, ?, 'Forms', ?) RETURNING id
                """, Long.class, tournamentId, scorekeeperId, ringId, judgeCount);
        return new ScoringEvent(tournamentId, eventId);
    }

    private Entry entry(ScoringEvent event) {
        long registrationId = jdbc.queryForObject("""
                INSERT INTO competitors (tournament_id, first_name, last_name)
                VALUES (?, 'Ava', 'Jones') RETURNING id
                """, Long.class, event.tournamentId());
        return enter(event, registrationId);
    }

    private Entry enter(ScoringEvent event, long registrationId) {
        long entryId = jdbc.queryForObject("INSERT INTO event_entries (event_id, registration_id) VALUES (?, ?) RETURNING id",
                Long.class, event.eventId(), registrationId);
        return new Entry(event, entryId, registrationId);
    }

    private Browser login(User user) throws Exception {
        var browser = browser();
        assertThat(browser.login(user.getEmail(), PASSWORD, browser.csrf()).statusCode()).isEqualTo(200);
        return browser;
    }

    private HttpResponse<String> assignRing(Browser admin, ScoringEvent event, long ringId, String csrf) throws Exception {
        String body = "{\"eventId\":%d,\"ringId\":%d}".formatted(event.eventId(), ringId);
        return admin.send("PATCH", event.collection() + "/assignToRing", body, "application/json", csrf);
    }

    private HttpResponse<String> save(Browser browser, Entry entry, int chair, String value, String csrf) throws Exception {
        String body = "{\"entryId\":%d,\"judgeChairNumber\":%d,\"score\":%s}".formatted(entry.entryId(), chair, value);
        return browser.send("PUT", entry.event().scores(), body, "application/json", csrf);
    }

    private void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as("Response body %s", response.body()).isEqualTo(status);
        assertThat(node(response).path("code").asString()).isEqualTo(code);
    }

    private static String ringPath(long tournamentId, long ringId) {
        return "/tournaments/" + tournamentId + "/rings/" + ringId;
    }

    private record ScoringEvent(long tournamentId, long eventId) {
        String collection() { return "/tournaments/" + tournamentId + "/events"; }
        String path() { return collection() + "/" + eventId; }
        String scores() { return path() + "/scores"; }
    }

    private record Entry(ScoringEvent event, long entryId, long registrationId) {}

    private record StoredResult(long id, Integer place, long total, BigDecimal average) {}
}
