package com.wykko.wykko_app_api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.wykko.wykko_app_api.model.entity.Competitor;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.CompetitorRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.service.CompetitorParticipationGuard;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;

class EventEntryIntegrationTests extends SessionHttpTestSupport {

    @MockitoSpyBean CompetitorParticipationGuard participationGuard;

    @Autowired TournamentRepository tournaments;
    @Autowired EventRepository events;
    @Autowired CompetitorRepository registrations;

    @AfterEach
    void cleanEventEntries() {
        jdbc.update("DELETE FROM event_entries");
        jdbc.update("DELETE FROM competitors");
        jdbc.update("DELETE FROM events");
        jdbc.update("DELETE FROM rings");
        jdbc.update("DELETE FROM tournaments");
}

    private Browser login(AccountRole role) throws Exception {
        var user = account(role);
        var browser = browser();

        assertThat(
                browser.login(
                        user.getEmail(),
                        PASSWORD,
                        browser.csrf())
                        .statusCode())
                .isEqualTo(200);

        return browser;
    }

    private Setup setup() {
        Tournament tournament =
                tournaments.saveAndFlush(
                        Tournament.builder()
                                .name("Tournament")
                                .venue("Venue")
                                .startTimestamp(Instant.now())
                                .build());

        Event event =
                events.saveAndFlush(
                        new Event(
                                tournament,
                                "Open Forms", 3));

        Competitor registration =
                registrations.saveAndFlush(
                        new Competitor("Ava", "Jones", tournament));

        String path =
                "/tournaments/"
                        + tournament.getId()
                        + "/events/"
                        + event.getId()
                        + "/entries";

        return new Setup(
                tournament,
                event,
                registration,
                path);
    }

    private long addEntry(Browser admin, String path, Competitor registration) throws Exception {
        var created = admin.send("POST", path, "{\"registrationId\":%d}".formatted(registration.getId()),
                "application/json", admin.csrf());
        assertThat(created.statusCode()).isEqualTo(201);
        return node(created).path("eventEntryId").asLong();
    }

    // Raw scores and a calculated result row, as written by the scoring feature.
    private void addScoresAndResult(long eventId, long entryId, double firstScore) {
        jdbc.update("INSERT INTO scores(event_id, event_entry_id, judge_chair_number, score) VALUES (?, ?, 1, ?), (?, ?, 2, ?)",
                eventId, entryId, firstScore, eventId, entryId, firstScore + 0.1);
        jdbc.update("INSERT INTO event_results(event_id, event_entry_id, competitor_first_name, competitor_last_name,"
                + " judge_count_at_calculation, total_placement_points) VALUES (?, ?, 'Ava', 'Jones', 3, 3)",
                eventId, entryId);
    }

    private long count(String table, String column, long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Long.class, id);
    }

    @Test
    void removalDeletesOnlySelectedEntryAndItsScoresAndOutdatesDraft() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);
        long tournamentId = setup.tournament().getId();
        long eventId = setup.event().getId();
        Competitor other = registrations.saveAndFlush(new Competitor("Noah", "Smith", setup.tournament()));
        Event second = events.saveAndFlush(new Event(setup.tournament(), "Weapons", 3));
        String secondPath = "/tournaments/" + tournamentId + "/events/" + second.getId() + "/entries";

        long removed = addEntry(admin, setup.path(), setup.registration());
        long sibling = addEntry(admin, setup.path(), other);
        long inOtherEvent = addEntry(admin, secondPath, setup.registration());
        addScoresAndResult(eventId, removed, 8.0);
        addScoresAndResult(eventId, sibling, 7.0);
        addScoresAndResult(second.getId(), inOtherEvent, 6.0);
        jdbc.update("UPDATE events SET result_state = 'DRAFT' WHERE id IN (?, ?)", eventId, second.getId());

        var response = admin.send("DELETE", setup.path() + "/" + removed, null, null, admin.csrf());

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(count("event_entries", "id", removed)).isZero();
        assertThat(count("scores", "event_entry_id", removed)).isZero();
        assertThat(count("scores", "event_entry_id", sibling)).isEqualTo(2);
        assertThat(count("event_results", "event_entry_id", removed)).isZero();
        assertThat(count("event_results", "event_entry_id", sibling)).isEqualTo(1);
        assertThat(count("event_results", "event_entry_id", inOtherEvent)).isEqualTo(1);
        assertThat(count("scores", "event_entry_id", inOtherEvent)).isEqualTo(2);
        assertThat(count("event_entries", "id", sibling)).isEqualTo(1);
        assertThat(count("event_entries", "id", inOtherEvent)).isEqualTo(1);
        assertThat(registrations.existsById(setup.registration().getId())).isTrue();
        assertThat(jdbc.queryForObject("SELECT result_state FROM events WHERE id = ?", String.class, eventId))
                .isEqualTo("STALE");
        assertThat(jdbc.queryForObject("SELECT result_state FROM events WHERE id = ?", String.class, second.getId()))
                .isEqualTo("DRAFT");
    }

    @Test
    void postedEventRejectsRemovalAndKeepsEverything() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);
        long eventId = setup.event().getId();
        long entry = addEntry(admin, setup.path(), setup.registration());
        addScoresAndResult(eventId, entry, 8.0);
    Long ringId = jdbc.queryForObject(
        "INSERT INTO rings (tournament_id, name) VALUES (?, ?) RETURNING id",
        Long.class,
        setup.tournament().getId(),
        "Ring A");

    jdbc.update(
        "UPDATE events SET ring_id = ?, status = 'FINISHED', result_state = 'PUBLISHED' WHERE id = ?",
        ringId,
        eventId);
        var response = admin.send("DELETE", setup.path() + "/" + entry, null, null, admin.csrf());

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(node(response).path("code").asString()).isEqualTo("EVENT_POSTED");
        assertThat(count("event_entries", "id", entry)).isEqualTo(1);
        assertThat(count("scores", "event_entry_id", entry)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT result_state FROM events WHERE id = ?", String.class, eventId))
                .isEqualTo("PUBLISHED");
    }

    @Test
    void reinstatedCompetitorStartsWithNoOldScores() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);
        long first = addEntry(admin, setup.path(), setup.registration());
        addScoresAndResult(setup.event().getId(), first, 8.0);

        assertThat(admin.send("DELETE", setup.path() + "/" + first, null, null, admin.csrf()).statusCode())
                .isEqualTo(204);
        long second = addEntry(admin, setup.path(), setup.registration());

        assertThat(second).isNotEqualTo(first);
        assertThat(count("scores", "event_entry_id", first)).isZero();
        assertThat(count("scores", "event_entry_id", second)).isZero();
    }

    @Test
    void removingUnknownOrForeignEntryReturnsNotFound() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);
        Event second = events.saveAndFlush(new Event(setup.tournament(), "Weapons", 3));
        String secondPath = "/tournaments/" + setup.tournament().getId() + "/events/" + second.getId() + "/entries";
        long inOtherEvent = addEntry(admin, secondPath, setup.registration());

        for (long id : new long[] {9223372036854775807L, inOtherEvent}) {
            var response = admin.send("DELETE", setup.path() + "/" + id, null, null, admin.csrf());
            assertThat(response.statusCode()).isEqualTo(404);
            assertThat(node(response).path("code").asString()).isEqualTo("EVENT_ENTRY_NOT_FOUND");
        }
        assertThat(count("event_entries", "id", inOtherEvent)).isEqualTo(1);
    }

    @Test
    void removalRequiresCsrfAndSession() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);
        long entry = addEntry(admin, setup.path(), setup.registration());

        assertThat(admin.send("DELETE", setup.path() + "/" + entry, null, null, null).statusCode()).isEqualTo(403);
        Browser anonymous = browser();
        assertThat(anonymous.send("DELETE", setup.path() + "/" + entry, null, null, anonymous.csrf()).statusCode())
                .isIn(401, 403);
        assertThat(count("event_entries", "id", entry)).isEqualTo(1);
    }

    @Test
    void eventDeletionAndRosterInsertCannotBothSucceed() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);
        Browser other = login(AccountRole.ADMIN);
        String eventPath = setup.path().substring(0, setup.path().lastIndexOf('/'));
        String entryBody = "{\"registrationId\":%d}".formatted(setup.registration().getId());
        String adminCsrf = admin.csrf();
        String otherCsrf = other.csrf();
        var start = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var deletion = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return admin.send("DELETE", eventPath, null, null, adminCsrf);
            });
            var insertion = executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return other.send("POST", setup.path(), entryBody, "application/json", otherCsrf);
            });
            var deleted = deletion.get(15, TimeUnit.SECONDS);
            var inserted = insertion.get(15, TimeUnit.SECONDS);

            if (deleted.statusCode() == 204) {
                assertThat(inserted.statusCode()).isEqualTo(404);
                assertThat(node(inserted).path("code").asString()).isEqualTo("EVENT_NOT_FOUND");
                assertThat(admin.get(eventPath).statusCode()).isEqualTo(404);
            } else {
                assertThat(inserted.statusCode()).isEqualTo(201);
                assertThat(deleted.statusCode()).isEqualTo(409);
                assertThat(node(deleted).path("code").asString()).isEqualTo("EVENT_DELETE_BLOCKED");
                var event = node(admin.get(eventPath));
                assertThat(event.path("entryCount").asInt()).isEqualTo(1);
                assertThat(event.path("entries").get(0).path("firstName").asString()).isEqualTo("Ava");
            }
        }
    }

    @Test
    void eventWithRosterEntriesReturnsAnEventConflictOnDelete() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);
        String eventPath = setup.path().substring(0, setup.path().lastIndexOf('/'));
        String body = "{\"registrationId\":%d}".formatted(setup.registration().getId());
        assertThat(admin.send("POST", setup.path(), body, "application/json", admin.csrf()).statusCode())
                .isEqualTo(201);

        var blocked = admin.send("DELETE", eventPath, null, null, admin.csrf());
        assertThat(blocked.statusCode()).isEqualTo(409);
        assertThat(node(blocked).path("code").asString()).isEqualTo("EVENT_DELETE_BLOCKED");
        assertThat(node(admin.get(eventPath)).path("entryCount").asInt()).isEqualTo(1);
    }

    @Test
    void administratorCanAddAndListEventEntries() throws Exception {
        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);

        assertThat(node(admin.get(setup.path())).size()).isZero();

        var created =
                admin.send(
                        "POST",
                        setup.path(),
                        """
                        {
                          "registrationId": %d
                        }
                        """.formatted(setup.registration().getId()),
                        "application/json",
                        admin.csrf());

        assertThat(created.statusCode()).isEqualTo(201);

        var body = node(created);

        assertThat(body.path("eventEntryId").asLong())
                .isPositive();

        assertThat(body.path("eventId").asLong())
                .isEqualTo(setup.event().getId());

        assertThat(body.path("registrationId").asLong())
                .isEqualTo(setup.registration().getId());

        assertThat(body.path("firstName").asString())
                .isEqualTo("Ava");

        assertThat(body.path("lastName").asString())
                .isEqualTo("Jones");

        assertThat(body.path("createdAt").asString())
                .isNotBlank();

        var list = node(admin.get(setup.path()));

        assertThat(list.size()).isEqualTo(1);

        assertThat(list.get(0).path("eventEntryId").asLong())
                .isEqualTo(body.path("eventEntryId").asLong());
    }

    @Test
    void duplicateCompetitorCannotBeAddedTwiceToSameEvent()
            throws Exception {

        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);

        String body =
                """
                {
                  "registrationId": %d
                }
                """.formatted(setup.registration().getId());

        assertThat(
                admin.send(
                        "POST",
                        setup.path(),
                        body,
                        "application/json",
                        admin.csrf())
                        .statusCode())
                .isEqualTo(201);

        var duplicate =
                admin.send(
                        "POST",
                        setup.path(),
                        body,
                        "application/json",
                        admin.csrf());

        assertThat(duplicate.statusCode()).isEqualTo(409);

        assertThat(node(duplicate).path("code").asString())
                .isEqualTo("DUPLICATE_EVENT_ENTRY");

        assertThat(node(admin.get(setup.path())).size())
                .isEqualTo(1);
    }

    @Test
    void sameCompetitorCanEnterAnotherEvent()
            throws Exception {

        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);

        Event secondEvent =
                events.saveAndFlush(
                        new Event(
                                setup.tournament(),
                                "Weapons", 3));

        String firstBody =
                """
                {
                  "registrationId": %d
                }
                """.formatted(setup.registration().getId());

        assertThat(
                admin.send(
                        "POST",
                        setup.path(),
                        firstBody,
                        "application/json",
                        admin.csrf())
                        .statusCode())
                .isEqualTo(201);

        String secondPath =
                "/tournaments/"
                        + setup.tournament().getId()
                        + "/events/"
                        + secondEvent.getId()
                        + "/entries";

        assertThat(
                admin.send(
                        "POST",
                        secondPath,
                        firstBody,
                        "application/json",
                        admin.csrf())
                        .statusCode())
                .isEqualTo(201);

        assertThat(node(admin.get(setup.path())).size())
                .isEqualTo(1);

        assertThat(node(admin.get(secondPath)).size())
                .isEqualTo(1);
    }

    @Test
    void competitorFromAnotherTournamentCannotBeAdded()
            throws Exception {

        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);

        Tournament otherTournament =
                tournaments.saveAndFlush(
                        Tournament.builder()
                                .name("Other Tournament")
                                .venue("Other Venue")
                                .startTimestamp(Instant.now())
                                .build());

        Competitor foreignRegistration =
                registrations.saveAndFlush(
                        new Competitor("Noah", "Smith", otherTournament));

        var response =
                admin.send(
                        "POST",
                        setup.path(),
                        """
                        {
                          "registrationId": %d
                        }
                        """.formatted(foreignRegistration.getId()),
                        "application/json",
                        admin.csrf());

        assertThat(response.statusCode()).isEqualTo(404);

        assertThat(node(response).path("code").asString())
                .isEqualTo("REGISTRATION_NOT_FOUND");

        assertThat(node(admin.get(setup.path())).size())
                .isZero();
    }

    @Test
    void unknownEventAndRegistrationAreRejected()
            throws Exception {

        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);

        String unknownEventPath =
                "/tournaments/"
                        + setup.tournament().getId()
                        + "/events/9223372036854775807/entries";

        assertThat(admin.get(unknownEventPath).statusCode())
                .isEqualTo(404);

        var unknownRegistration =
                admin.send(
                        "POST",
                        setup.path(),
                        """
                        {
                          "registrationId": 9223372036854775807
                        }
                        """,
                        "application/json",
                        admin.csrf());

        assertThat(unknownRegistration.statusCode())
                .isEqualTo(404);

        assertThat(
                node(unknownRegistration)
                        .path("code")
                        .asString())
                .isEqualTo("REGISTRATION_NOT_FOUND");
    }

    @Test
    void scorekeepersAndSignedOutUsersCannotManageEntries()
            throws Exception {

        Setup setup = setup();

        for (Browser actor :
                new Browser[]{
                        login(AccountRole.SCOREKEEPER),
                        browser()
                }) {

            assertThat(actor.get(setup.path()).statusCode())
                    .isIn(401, 403);

            assertThat(
                    actor.send(
                            "POST",
                            setup.path(),
                            """
                            {
                              "registrationId": %d
                            }
                            """.formatted(
                                    setup.registration().getId()),
                            "application/json",
                            actor.csrf())
                            .statusCode())
                    .isIn(401, 403);
        }
    }

    @Test
    void csrfIsRequiredForAddingCompetitor()
            throws Exception {

        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);

        var response =
                admin.send(
                        "POST",
                        setup.path(),
                        """
                        {
                          "registrationId": %d
                        }
                        """.formatted(setup.registration().getId()),
                        "application/json",
                        null);

        assertThat(response.statusCode()).isEqualTo(403);

        assertThat(node(admin.get(setup.path())).size())
                .isZero();
    }

    @Test
    void missingRegistrationIdIsRejectedWithoutSaving()
            throws Exception {

        Setup setup = setup();
        Browser admin = login(AccountRole.ADMIN);

        for (String body :
                new String[]{
                        "{}",
                        "{\"registrationId\":null}",
                        "null"
                }) {

            assertThat(
                    admin.send(
                            "POST",
                            setup.path(),
                            body,
                            "application/json",
                            admin.csrf())
                            .statusCode())
                    .isEqualTo(400);
        }

        assertThat(node(admin.get(setup.path())).size())
                .isZero();
    }

    private record Setup(
            Tournament tournament,
            Event event,
            Competitor registration,
            String path) {}
}
