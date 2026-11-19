package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.RingSaveException;
import com.wykko.wykko_app_api.exception.RingDeleteException;
import com.wykko.wykko_app_api.exception.RingNotFoundException;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.PatchRingRequest;
import com.wykko.wykko_app_api.model.entity.Ring;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import com.wykko.wykko_app_api.model.dto.CreateRingRequest;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.repository.RingRepository;
import com.wykko.wykko_app_api.repository.TournamentRepository;
import org.hibernate.collection.spi.PersistentBag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RingServiceTests {
    @Mock private RingRepository rings;
    @Mock private TournamentRepository tournaments;
    @InjectMocks private RingService service;

    @Test
    void saveFailurePreservesItsCauseWithoutLoadingTournamentCollectionsForLogging() {
        Tournament tournament = Tournament.builder().name("Open").venue("Hall")
                .startTimestamp(Instant.parse("2026-12-01T10:00:00Z")).build();
        tournament.setId(1L);
        // Reading these collections would fail because they have no Hibernate session.
        tournament.setRings(new PersistentBag<>());
        tournament.setCompetitors(new PersistentBag<>());
        when(tournaments.findById(1L)).thenReturn(Optional.of(tournament));
        var cause = new DataIntegrityViolationException("database constraint failure");
        when(rings.save(any())).thenThrow(cause);

        var failure = assertThrows(RingSaveException.class,
                () -> service.createRing(1L, new CreateRingRequest("Ring A", null)));

        assertThat(failure.getCause()).isSameAs(cause);
    }

    private Ring existingRing() {
        Tournament tournament = Tournament.builder().name("Open").build();
        tournament.setId(1L);
        Ring ring = Ring.builder().name("Original").location("Hall").tournament(tournament).build();
        ring.setId(7L);
        ring.setCreatedAt(Instant.parse("2026-11-14T15:00:00Z"));
        when(tournaments.existsById(1L)).thenReturn(true);
        when(rings.findByTournamentIdAndId(1L, 7L)).thenReturn(Optional.of(ring));
        return ring;
    }

    @ParameterizedTest
    @CsvSource(value = {"New,North,New,North", "New,NULL,New,Hall", "NULL,North,Original,North",
            "NULL,NULL,Original,Hall", "NULL,'',Original,''", "' New ','  ',' New ','  '"}, nullValues = "NULL")
    void patchUpdatesOnlyNonNullFields(String name, String location, String expectedName, String expectedLocation) {
        Ring ring = existingRing();
        Tournament tournament = ring.getTournament();
        Instant createdAt = ring.getCreatedAt();
        when(rings.saveAndFlush(ring)).thenReturn(ring);

        Ring result = service.patchRing(1L, 7L, new PatchRingRequest(name, location));

        assertThat(result).isSameAs(ring);
        assertThat(result.getName()).isEqualTo(expectedName);
        assertThat(result.getLocation()).isEqualTo(expectedLocation);
        assertThat(result.getId()).isEqualTo(7L);
        assertThat(result.getTournament()).isSameAs(tournament);
        assertThat(result.getCreatedAt()).isEqualTo(createdAt);
        verify(rings).saveAndFlush(ring);
    }

    @Test
    void deleteRemovesTheScopedRingAndFlushes() {
        Ring ring = existingRing();
        service.deleteRing(1L, 7L);
        var ordered = inOrder(rings);
        ordered.verify(rings).findByTournamentIdAndId(1L, 7L);
        ordered.verify(rings).delete(ring);
        ordered.verify(rings).flush();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void mutationsRejectUnknownTournamentBeforeLookingUpRing(boolean patch) {
        assertThrows(TournamentNotFoundException.class, () -> mutate(patch));
        verifyNoInteractions(rings);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void mutationsRejectMissingOrForeignRing(boolean patch) {
        when(tournaments.existsById(1L)).thenReturn(true);
        when(rings.findByTournamentIdAndId(1L, 7L)).thenReturn(Optional.empty());
        assertThrows(RingNotFoundException.class, () -> mutate(patch));
        verify(rings, never()).saveAndFlush(any());
        verify(rings, never()).delete(any(Ring.class));
        verify(rings, never()).flush();
    }

    private void mutate(boolean patch) {
        if (patch) service.patchRing(1L, 7L, new PatchRingRequest("New", null));
        else service.deleteRing(1L, 7L);
    }

    @Test
    void patchDatabaseFailurePreservesCause() {
        Ring ring = existingRing();
        var cause = new DataAccessResourceFailureException("sensitive database diagnostic");
        when(rings.saveAndFlush(ring)).thenThrow(cause);
        assertThat(assertThrows(RingSaveException.class, () -> mutate(true)).getCause()).isSameAs(cause);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void deleteDatabaseFailurePreservesCause(boolean failOnFlush) {
        Ring ring = existingRing();
        var cause = new DataIntegrityViolationException("sensitive database diagnostic");
        if (failOnFlush) doThrow(cause).when(rings).flush();
        else doThrow(cause).when(rings).delete(ring);
        assertThat(assertThrows(RingDeleteException.class, () -> mutate(false)).getCause()).isSameAs(cause);
    }
}
