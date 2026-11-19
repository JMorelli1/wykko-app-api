package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.TestcontainersConfiguration;
import com.wykko.wykko_app_api.exception.TournamentNotFoundException;
import com.wykko.wykko_app_api.model.dto.CreateTournamentRequest;
import com.wykko.wykko_app_api.model.dto.TournamentResponse;
import com.wykko.wykko_app_api.model.entity.Tournament;
import com.wykko.wykko_app_api.service.TournamentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
 
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
 
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
 
/**
 * Runs on the existing PostgreSQL Testcontainers setup (postgres/01-schema.sql). With ddl-auto=validate this
 * also proves the Tournament entity matches the real table. Not @Transactional on purpose: each service call
 * commits and reads back in a new persistence context, so values come from the database.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TournamentPersistenceTests {
 
    @Autowired
    private TournamentService tournamentService;
    @Autowired
    private TournamentRepository tournamentRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
 
    @BeforeEach
    void cleanTournaments() {
        tournamentRepository.deleteAll();
    }
 
    private Tournament create(String name, String venue, String start) {
        return tournamentService.createTournament(new CreateTournamentRequest(name, venue, start));
    }
 
    @Test
    void aCreatedTournamentCanBeListedAndRetrievedWithItsSavedValues() {
        Tournament created = create("  Sunshine Classic ", "Jinks Middle School", "2026-09-12T10:00:00-05:00");
 
        assertThat(created.getId()).isNotNull();
        assertThat(created.getCreatedAt()).isNotNull();
 
        assertThat(tournamentService.getTournaments()).singleElement().satisfies(listed -> {
            assertThat(listed.tournamentId()).isEqualTo(created.getId());
            assertThat(listed.name()).isEqualTo("Sunshine Classic");
            assertThat(listed.venue()).isEqualTo("Jinks Middle School");
            assertThat(listed.startTimestamp().toInstant()).isEqualTo(Instant.parse("2026-09-12T15:00:00Z"));
            assertThat(listed.rings()).isEmpty();
            assertThat(listed.competitors()).isEmpty();
        });
 
        TournamentResponse retrieved = tournamentService.getTournament(created.getId());
        assertThat(retrieved.name()).isEqualTo("Sunshine Classic");
        assertThat(retrieved.venue()).isEqualTo("Jinks Middle School");
        assertThat(retrieved.startTimestamp().toInstant()).isEqualTo(Instant.parse("2026-09-12T15:00:00Z"));
        assertThat(retrieved.startTimestamp())
                .isEqualTo(OffsetDateTime.of(2026, 9, 12, 15, 0, 0, 0, ZoneOffset.UTC));
    }
 
    @Test
    void theStoredStartIsTheSameInstantTheAdminSelected() {
        Tournament created = create("Name", "Venue", "2026-11-01T01:30:00-04:00");
 
        OffsetDateTime stored = jdbcTemplate.queryForObject(
                "SELECT start_timestamp FROM tournaments WHERE id = ?", OffsetDateTime.class, created.getId());
 
        assertThat(stored).isNotNull();
        assertThat(stored.toInstant()).isEqualTo(Instant.parse("2026-11-01T05:30:00Z"));
    }
 
    @Test
    void listingIsEmptyWhenNoTournamentsAreSaved() {
        assertThat(tournamentService.getTournaments()).isEmpty();
    }
 
    @Test
    void tournamentsAreListedLatestStartFirst() {
        create("Earlier", "Venue", "2026-09-12T10:00:00-05:00");
        create("Later", "Venue", "2026-11-14T09:00:00-06:00");
 
        assertThat(tournamentService.getTournaments()).extracting(TournamentResponse::name)
                .containsExactly("Later", "Earlier");
    }
 
    @Test
    void retrievingAnUnknownTournamentIsNotFound() {
        assertThrows(TournamentNotFoundException.class, () -> tournamentService.getTournament(Long.MAX_VALUE));
    }
 
    @Test
    void theDatabaseRejectsABlankNameEvenIfApiValidationIsBypassed() {
        Tournament blank = Tournament.builder().name("   ").venue("Venue").startTimestamp(Instant.now()).build();
 
        assertThrows(DataIntegrityViolationException.class, () -> tournamentRepository.saveAndFlush(blank));
        assertThat(tournamentRepository.count()).isZero();
    }
}