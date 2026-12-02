package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.EventResult;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EventResultRepository extends JpaRepository<EventResult, Long> {
    @Modifying
    @Query("delete from EventResult r where r.eventId = :eventId")
    void deleteForEvent(Long eventId);

    @EntityGraph(attributePaths = "entry")
    @Query("""
            select r from EventResult r
            where r.eventId = :eventId
              and exists (select 1 from Event e where e.id = r.eventId and e.resultState = PUBLISHED)
            """)
    List<EventResult> findPublished(Long eventId);

    @EntityGraph(attributePaths = {"entry", "entry.registration"})
    @Query("""
            select r from EventResult r
            join r.entry.event e
            where e.tournament.id = :tournamentId and e.resultState = PUBLISHED
            """)
    List<EventResult> findPublishedByTournamentId(Long tournamentId);
}
