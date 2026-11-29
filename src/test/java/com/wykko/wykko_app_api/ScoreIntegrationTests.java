package com.wykko.wykko_app_api;

import static org.assertj.core.api.Assertions.assertThat;

import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ScoreIntegrationTests extends SessionHttpTestSupport {
    private final List<Long> tournamentIds = new ArrayList<>();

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
    void invalidRequestsDoNotStartTheEventAndPostedScoresRemainReadable() throws Exception {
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
        jdbc.update("UPDATE events SET status = 'FINISHED' WHERE id = ?", event.eventId());
        assertError(save(owner, entry, 1, "10", csrf), 409, "EVENT_SCORES_LOCKED");
        assertError(save(owner, entry, 2, "10", csrf), 409, "EVENT_SCORES_LOCKED");
        var saved = node(owner.get(event.scores()));
        assertThat(saved.size()).isEqualTo(1);
        assertThat(saved.get(0).path("score").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void scoreRoutesRequireTheAssignedScorekeeperAndScopeEntriesToTheEvent() throws Exception {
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
        assertError(admin.get(event.scores()), 403, "FORBIDDEN");
        assertError(save(admin, entry, 1, "9", admin.csrf()), 403, "FORBIDDEN");
        assertError(other.get(event.scores()), 403, "FORBIDDEN");
        assertError(save(other, entry, 1, "9", other.csrf()), 403, "FORBIDDEN");
        assertError(save(owner, entry, 1, "9", null), 403, "INVALID_CSRF");
        assertError(owner.get(new ScoringEvent(tournamentId, foreignEvent.eventId()).scores()), 404, "EVENT_NOT_FOUND");
        assertError(save(owner, new Entry(event, foreignEntry.entryId(), foreignEntry.registrationId()), 1, "9", csrf),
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

        jdbc.update("UPDATE events SET status = 'FINISHED' WHERE id = ?", first.eventId());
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
}
