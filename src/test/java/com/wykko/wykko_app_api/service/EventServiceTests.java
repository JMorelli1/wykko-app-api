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
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class EventServiceTests {
    EventRepository events = mock(EventRepository.class);
    TournamentRepository tournaments = mock(TournamentRepository.class);
    RingRepository ringRepository = mock(RingRepository.class);
    EventService service = new EventService(events, tournaments, ringRepository);
    Tournament tournament = Tournament.builder().name("T").build();
    @BeforeEach void setup() { when(tournaments.findById(1L)).thenReturn(Optional.of(tournament)); }
    @Test void invalidRenameDoesNotMutateOrSave() {
        Event event = Event.builder().tournament(tournament).judgeCount(3).name("Original").build();
        when(events.findByIdAndTournamentId(2L, 1L)).thenReturn(Optional.of(event));
        assertThatThrownBy(() -> service.patchEvent(1L, 2L, new PatchEventRequest(" ", 5))).isInstanceOf(EventApiException.class);
        assertThat(event.getName()).isEqualTo("Original");
        verify(events, never()).saveAndFlush(any());
    }
    @Test void invalidJudgeCountDoesNotMutateEitherFieldOrSave() {
        Event event = Event.builder().tournament(tournament).judgeCount(3).name("Original").build();
        when(events.findByIdAndTournamentId(2L, 1L)).thenReturn(Optional.of(event));
        assertThatThrownBy(() -> service.patchEvent(1L, 2L, new PatchEventRequest("Changed", -3)))
                .isInstanceOfSatisfying(EventApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(400));
        assertThat(event.getName()).isEqualTo("Original");
        assertThat(event.getJudgeCount()).isEqualTo(3);
        verify(events, never()).saveAndFlush(any());
    }
    @Test void foreignEventCannotBeRenamed() {
        when(events.findByIdAndTournamentId(2L, 1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.patchEvent(1L, 2L, new PatchEventRequest("New", 5)))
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
        assertThatThrownBy(() -> service.list(99L)).isInstanceOf(TournamentNotFoundException.class);
        verifyNoInteractions(events);
    }
}
