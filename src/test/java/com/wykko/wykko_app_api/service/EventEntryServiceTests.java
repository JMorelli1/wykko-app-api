package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateEventEntryRequest;
import com.wykko.wykko_app_api.model.entity.Competitor;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.EventEntry;
import com.wykko.wykko_app_api.model.enums.EventStatus;
import com.wykko.wykko_app_api.repository.CompetitorRepository;
import com.wykko.wykko_app_api.repository.EventEntryRepository;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EventEntryServiceTests {
    AccountPrincipal admin = new AccountPrincipal(1L, "Admin", "User", "admin@example.com", AccountRole.ADMIN);

    TournamentRepository tournaments = mock(TournamentRepository.class);
    EventRepository events = mock(EventRepository.class);
    CompetitorRepository registrations =
            mock(CompetitorRepository.class);
    EventEntryRepository entries = mock(EventEntryRepository.class);

    EventEntryService service =
            new EventEntryService(tournaments, events, registrations, entries);

    Event event = mock(Event.class);
    Competitor registration = mock(Competitor.class);

    @BeforeEach
    void setup() {
        when(tournaments.existsById(1L)).thenReturn(true);

        when(events.findByIdAndTournamentId(10L, 1L)).thenReturn(Optional.of(event));
        when(events.findForUpdate(10L, 1L)).thenReturn(Optional.of(event));

        when(event.getId()).thenReturn(10L);
        when(event.getStatus()).thenReturn(EventStatus.SETUP);

        when(registrations.findByIdAndTournamentId(20L, 1L))
                .thenReturn(Optional.of(registration));

        when(registration.getId()).thenReturn(20L);
        when(registration.getFirstName()).thenReturn("Ava");
        when(registration.getLastName()).thenReturn("Jones");
    }

    @Test
    void createsEntryForRegisteredCompetitorInSameTournament() {
        EventEntry saved = mock(EventEntry.class);

        when(saved.getId()).thenReturn(100L);
        when(saved.getEvent()).thenReturn(event);
        when(saved.getRegistration()).thenReturn(registration);
        when(saved.getCreatedAt()).thenReturn(Instant.parse("2026-11-16T18:00:00Z"));

        when(entries.existsByEventIdAndRegistrationId(10L, 20L))
                .thenReturn(false);

        when(entries.saveAndFlush(any(EventEntry.class)))
                .thenReturn(saved);

        var response =
                service.create(
                        admin,
                        1L,
                        10L,
                        new CreateEventEntryRequest(20L));

        assertThat(response.eventEntryId()).isEqualTo(100L);
        assertThat(response.eventId()).isEqualTo(10L);
        assertThat(response.registrationId()).isEqualTo(20L);
        assertThat(response.firstName()).isEqualTo("Ava");
        assertThat(response.lastName()).isEqualTo("Jones");
        assertThat(response.createdAt())
                .isEqualTo(Instant.parse("2026-11-16T18:00:00Z"));

        verify(entries).saveAndFlush(any(EventEntry.class));
    }

    @Test
    void duplicateEntryIsRejectedWithoutSaving() {
        when(entries.existsByEventIdAndRegistrationId(10L, 20L))
                .thenReturn(true);

        assertThatThrownBy(
                () ->
                        service.create(
                                admin,
                                1L,
                                10L,
                                new CreateEventEntryRequest(20L)))
                .isInstanceOfSatisfying(
                        EventApiException.class,
                        ex -> {
                            assertThat(ex.getStatus()).isEqualTo(409);
                            assertThat(ex.getCode())
                                    .isEqualTo("DUPLICATE_EVENT_ENTRY");
                        });

        verify(entries, never()).saveAndFlush(any());
    }

    @Test
    void databaseUniqueConstraintProtectsConcurrentDuplicateRequests() {
        when(entries.existsByEventIdAndRegistrationId(10L, 20L))
                .thenReturn(false);

        when(entries.saveAndFlush(any(EventEntry.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(
                () ->
                        service.create(
                                admin,
                                1L,
                                10L,
                                new CreateEventEntryRequest(20L)))
                .isInstanceOfSatisfying(
                        EventApiException.class,
                        ex -> {
                            assertThat(ex.getStatus()).isEqualTo(409);
                            assertThat(ex.getCode())
                                    .isEqualTo("DUPLICATE_EVENT_ENTRY");
                        });
    }

    @Test
    void registrationMustBelongToSelectedTournament() {
        when(registrations.findByIdAndTournamentId(20L, 1L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(
                () ->
                        service.create(
                                admin,
                                1L,
                                10L,
                                new CreateEventEntryRequest(20L)))
                .isInstanceOfSatisfying(
                        EventApiException.class,
                        ex -> {
                            assertThat(ex.getStatus()).isEqualTo(404);
                            assertThat(ex.getCode())
                                    .isEqualTo("REGISTRATION_NOT_FOUND");
                        });

        verify(entries, never()).saveAndFlush(any());
    }

    @Test
    void eventMustBelongToSelectedTournament() {
        when(events.findForUpdate(10L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(
                () ->
                        service.create(
                                admin,
                                1L,
                                10L,
                                new CreateEventEntryRequest(20L)))
                .isInstanceOfSatisfying(
                        EventApiException.class,
                        ex -> {
                            assertThat(ex.getStatus()).isEqualTo(404);
                            assertThat(ex.getCode())
                                    .isEqualTo("EVENT_NOT_FOUND");
                        });

        verify(entries, never()).saveAndFlush(any());
    }

    @Test
    void missingRegistrationIdIsRejected() {
        assertThatThrownBy(
                () ->
                        service.create(
                                admin,
                                1L,
                                10L,
                                new CreateEventEntryRequest(null)))
                .isInstanceOfSatisfying(
                        EventApiException.class,
                        ex -> {
                            assertThat(ex.getStatus()).isEqualTo(400);
                            assertThat(ex.getCode())
                                    .isEqualTo("INVALID_INPUT");
                        });

        verify(entries, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = EventStatus.class, names = {"IN_PROGRESS", "FINISHED"})
    void entriesCannotBeAddedAfterEventLeavesSetup(EventStatus status) {
        when(event.getStatus()).thenReturn(status);

        assertThatThrownBy(
                () ->
                        service.create(
                                admin,
                                1L,
                                10L,
                                new CreateEventEntryRequest(20L)))
                .isInstanceOfSatisfying(
                        EventApiException.class,
                        ex -> {
                            assertThat(ex.getStatus()).isEqualTo(409);
                            assertThat(ex.getCode())
                                    .isEqualTo("EVENT_ENTRY_LOCKED");
                        });

        verify(entries, never()).saveAndFlush(any());
    }

    @Test
    void emptyEventReturnsEmptyEntryList() {
        when(entries.findByEventIdOrderByCreatedAtAsc(10L))
                .thenReturn(List.of());

        assertThat(service.list(admin, 1L, 10L)).isEmpty();
    }

    @Test
    void unknownTournamentIsRejected() {
        when(tournaments.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> service.list(admin, 99L, 10L))
                .isInstanceOf(TournamentNotFoundException.class);

        verifyNoInteractions(entries);
    }

    @Test
    void scorekeeperCannotReadOrAddEntriesOutsideAssignment() {
        var account = new AccountPrincipal(7L, "Score", "Keeper", "score@example.com", AccountRole.SCOREKEEPER);
        var other = mock(com.wykko.wykko_app_api.model.entity.User.class);
        when(other.getId()).thenReturn(8L);
        when(event.getScorekeeper()).thenReturn(null, null, other);

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> service.list(account, 1L, 10L))
                    .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(403));
            assertThatThrownBy(() -> service.create(account, 1L, 10L, new CreateEventEntryRequest(20L)))
                    .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(403));
        }
        verifyNoInteractions(entries, registrations);
    }

    // ---- removal ----

    private EventEntry existingEntry() {
        EventEntry entry = mock(EventEntry.class);
        when(entry.getId()).thenReturn(100L);
        when(entries.findByIdAndEventId(100L, 10L)).thenReturn(Optional.of(entry));
        return entry;
    }

    @ParameterizedTest
    @EnumSource(value = EventStatus.class, names = {"SETUP", "IN_PROGRESS"})
    void removalDeletesOnlySelectedEntryAndItsScoresAndOutdatesCalculations(EventStatus status) {
        when(event.getStatus()).thenReturn(status);
        EventEntry entry = existingEntry();

        service.remove(admin, 1L, 10L, 100L);

        var order = inOrder(entries, events);
        order.verify(entries).deleteScoresByEntryId(100L);
        order.verify(entries).deleteEntry(100L, 10L);
        order.verify(events).markCalculationsOutdated(10L);
        verify(entries, never()).deleteAll();
        verify(entries, never()).deleteById(any());
        verifyNoInteractions(registrations);
    }

    @Test
    void removalKeepsTournamentRegistration() {
        existingEntry();

        service.remove(admin, 1L, 10L, 100L);

        verify(registrations, never()).delete(any());
        verify(registrations, never()).deleteById(any());
        verifyNoMoreInteractions(registrations);
    }

    @Test
    void postedEventRejectsRemovalWithoutChanges() {
        when(event.getStatus()).thenReturn(EventStatus.FINISHED);
        existingEntry();

        assertThatThrownBy(() -> service.remove(admin, 1L, 10L, 100L))
                .isInstanceOfSatisfying(EventApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(409);
                    assertThat(ex.getCode()).isEqualTo("EVENT_POSTED");
                });

        verify(entries, never()).deleteScoresByEntryId(any());
        verify(entries, never()).deleteEntry(any(), any());
        verify(events, never()).markCalculationsOutdated(any());
    }

    @Test
    void removingUnknownEntryIsNotFoundAndChangesNothing() {
        when(entries.findByIdAndEventId(999L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.remove(admin, 1L, 10L, 999L))
                .isInstanceOfSatisfying(EventApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(404);
                    assertThat(ex.getCode()).isEqualTo("EVENT_ENTRY_NOT_FOUND");
                });

        verify(entries, never()).deleteScoresByEntryId(any());
        verify(entries, never()).deleteEntry(any(), any());
        verify(events, never()).markCalculationsOutdated(any());
    }

    @Test
    void removalRejectsEventOutsideTournament() {
        when(events.findForUpdate(10L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.remove(admin, 1L, 10L, 100L))
                .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("EVENT_NOT_FOUND"));

        verify(entries, never()).deleteEntry(any(), any());
    }

    @Test
    void scorekeeperCannotRemoveEntryOutsideAssignment() {
        var account = new AccountPrincipal(7L, "Score", "Keeper", "score@example.com", AccountRole.SCOREKEEPER);
        when(event.getScorekeeper()).thenReturn(null);

        assertThatThrownBy(() -> service.remove(account, 1L, 10L, 100L))
                .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(403));

        verifyNoInteractions(entries);
    }

    @Test
    void assignedScorekeeperCanRemoveEntry() {
        var account = new AccountPrincipal(7L, "Score", "Keeper", "score@example.com", AccountRole.SCOREKEEPER);
        var assignee = mock(com.wykko.wykko_app_api.model.entity.User.class);
        when(assignee.getId()).thenReturn(7L);
        when(event.getScorekeeper()).thenReturn(assignee);
        EventEntry entry = existingEntry();

        service.remove(account, 1L, 10L, 100L);

        verify(entries).deleteEntry(100L, 10L);
    }

    @Test
    void reinstatedCompetitorGetsNewEntryAndOldScoresAreGone() {
        EventEntry old = existingEntry();
        service.remove(admin, 1L, 10L, 100L);

        EventEntry fresh = mock(EventEntry.class);
        when(fresh.getId()).thenReturn(101L);
        when(fresh.getEvent()).thenReturn(event);
        when(fresh.getRegistration()).thenReturn(registration);
        when(entries.existsByEventIdAndRegistrationId(10L, 20L)).thenReturn(false);
        when(entries.saveAndFlush(any(EventEntry.class))).thenReturn(fresh);

        var response = service.create(admin, 1L, 10L, new CreateEventEntryRequest(20L));

        assertThat(response.eventEntryId()).isEqualTo(101L).isNotEqualTo(old.getId());
        verify(entries).deleteScoresByEntryId(100L);
        verify(entries, never()).deleteScoresByEntryId(101L);
    }
}
