package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.EventApiException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateEventRequest;
import com.wykko.wykko_app_api.model.dto.PatchEventRequest;
import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.EventRepository;
import com.wykko.wykko_app_api.repository.RingRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import com.wykko.wykko_app_api.security.AccountPrincipal;
import com.wykko.wykko_app_api.model.enums.AccountRole;
import java.util.Optional;
import java.util.List;
import com.wykko.wykko_app_api.model.dto.AssignScorekeeperRequest;
import com.wykko.wykko_app_api.model.entity.User;
import com.wykko.wykko_app_api.repository.UserRepository;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class EventServiceTests {
    AccountPrincipal admin = new AccountPrincipal(1L, "Admin", "User", "admin@example.com", AccountRole.ADMIN);
    EventRepository events = mock(EventRepository.class);
    TournamentRepository tournaments = mock(TournamentRepository.class);
    RingRepository ringRepository = mock(RingRepository.class);
    UserRepository users = mock(UserRepository.class);
    EventService service = new EventService(events, tournaments, ringRepository, users);
    Tournament tournament = Tournament.builder().name("T").build();
    @BeforeEach void setup() { when(tournaments.findById(1L)).thenReturn(Optional.of(tournament)); }
    @Test void invalidRenameDoesNotMutateOrSave() {
        Event event = Event.builder().tournament(tournament).judgeCount(3).name("Original").build();
        when(events.findForUpdate(2L, 1L)).thenReturn(Optional.of(event));
        assertThatThrownBy(() -> service.patchEvent(admin, 1L, 2L, new PatchEventRequest(" ", 5))).isInstanceOf(EventApiException.class);
        assertThat(event.getName()).isEqualTo("Original");
        verify(events, never()).saveAndFlush(any());
    }
    @Test void invalidJudgeCountDoesNotMutateEitherFieldOrSave() {
        Event event = Event.builder().tournament(tournament).judgeCount(3).name("Original").build();
        when(events.findForUpdate(2L, 1L)).thenReturn(Optional.of(event));
        assertThatThrownBy(() -> service.patchEvent(admin, 1L, 2L, new PatchEventRequest("Changed", -3)))
                .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(400));
        assertThat(event.getName()).isEqualTo("Original");
        assertThat(event.getJudgeCount()).isEqualTo(3);
        verify(events, never()).saveAndFlush(any());
    }
    @Test void foreignEventCannotBeRenamed() {
        when(events.findForUpdate(2L, 1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.patchEvent(admin, 1L, 2L, new PatchEventRequest("New", 5)))
                .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(404));
        verify(events, never()).saveAndFlush(any());
    }
    @Test void databaseFailureHasAnEventSpecificError() {
        when(events.saveAndFlush(any())).thenThrow(new DataAccessResourceFailureException("offline"));
        assertThatThrownBy(() -> service.create(1L, new CreateEventRequest("Name", 5)))
                .isInstanceOfSatisfying(EventApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(500);
                    assertThat(ex.getCode()).isEqualTo("EVENT_SAVE_FAILED");
                });
    }
    @Test void unknownTournamentIsNotAnEmptyList() {
        assertThatThrownBy(() -> service.list(admin, 99L)).isInstanceOf(TournamentNotFoundException.class);
        verifyNoInteractions(events);
    }

    @Test void assignsReplacesAndClearsScorekeeper() {
        Event event = new Event(tournament, "Original", 3);
        when(events.findForUpdate(2L, 1L)).thenReturn(Optional.of(event));
        when(events.saveAndFlush(event)).thenReturn(event);
        for (long id : new long[]{7L, 8L}) {
            User user = User.builder().accountRole(AccountRole.SCOREKEEPER).build();
            user.setId(id);
            when(users.findForUpdate(id)).thenReturn(Optional.of(user));
            assertThat(service.assignScorekeeper(1L, new AssignScorekeeperRequest(2L, id)).scorekeeperId())
                    .isEqualTo(id);
            assertThat(event.getScorekeeper()).isSameAs(user);
        }
        when(users.findForUpdate(9L)).thenReturn(Optional.of(User.builder().accountRole(AccountRole.ADMIN).build()));
        assertThatThrownBy(() -> service.assignScorekeeper(1L, new AssignScorekeeperRequest(2L, 9L)))
                .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(400));
        assertThatThrownBy(() -> service.assignScorekeeper(1L, new AssignScorekeeperRequest(2L, 10L)))
                .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(404));
        assertThat(event.getScorekeeper().getId()).isEqualTo(8L);
        assertThat(service.assignScorekeeper(1L, new AssignScorekeeperRequest(2L, null)).scorekeeperId()).isNull();
        verify(events, times(3)).saveAndFlush(event);
    }

    @Test void filtersListAndRejectsEditsOutsideAssignment() {
        var account = new AccountPrincipal(7L, "Score", "Keeper", "score@example.com", AccountRole.SCOREKEEPER);
        Event event = new Event(tournament, "Original", 3);
        User other = User.builder().accountRole(AccountRole.SCOREKEEPER).build();
        other.setId(8L);
        when(events.findAllByTournamentIdAndScorekeeperIdOrderByIdAsc(1L, 7L)).thenReturn(List.of());
        when(events.findForUpdate(2L, 1L)).thenReturn(Optional.of(event));
        when(events.findByIdAndTournamentId(2L, 1L)).thenReturn(Optional.of(event));
        assertThat(service.list(account, 1L)).isEmpty();
        verify(events).findAllByTournamentIdAndScorekeeperIdOrderByIdAsc(1L, 7L);
        for (User assignee : new User[]{null, other}) {
            event.setScorekeeper(assignee);
            assertThatThrownBy(() -> service.get(account, 1L, 2L))
                    .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(403));
            assertThatThrownBy(() -> service.patchEvent(account, 1L, 2L, new PatchEventRequest("Changed", 5)))
                    .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(403));
        }
        assertThat(event.getName()).isEqualTo("Original");
        assertThat(event.getJudgeCount()).isEqualTo(3);
        verify(events, never()).saveAndFlush(any());
    }
}
