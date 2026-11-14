package com.wykko.wykko_app_api.service;

import com.wykko.wykko_app_api.exception.RingSaveException;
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
import static org.mockito.Mockito.when;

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
}
