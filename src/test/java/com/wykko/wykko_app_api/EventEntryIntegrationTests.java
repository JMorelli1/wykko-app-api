package com.wykko.wykko_app_api;

import com.wykko.wykko_app_api.model.entity.CompetitorRegistration;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import com.wykko.wykko_app_api.repository.CompetitorRegistrationRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.support.SessionHttpTestSupport;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class EventEntryIntegrationTests extends SessionHttpTestSupport {

    @Autowired TournamentRepository tournaments;
    @Autowired EventRepository events;
    @Autowired CompetitorRegistrationRepository registrations;

    @AfterEach
    void cleanEventEntries() {
        jdbc.update("DELETE FROM event_entries");
        jdbc.update("DELETE FROM competitor_registrations");
        jdbc.update("DELETE FROM events");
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
                                "Open Forms"));

        CompetitorRegistration registration =
                registrations.saveAndFlush(
                        new CompetitorRegistration(
                                tournament,
                                "Ava",
                                "Jones",
                                null));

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
                                "Weapons"));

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

        CompetitorRegistration foreignRegistration =
                registrations.saveAndFlush(
                        new CompetitorRegistration(
                                otherTournament,
                                "Noah",
                                "Smith",
                                null));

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
            CompetitorRegistration registration,
            String path) {}
}