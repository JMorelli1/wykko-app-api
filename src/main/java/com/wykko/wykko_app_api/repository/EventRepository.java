package com.wykko.wykko_app_api.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.wykko.wykko_app_api.model.entity.Event;

@Repository 
public interface EventRepository extends JpaRepository<Event, Long> {
    @Modifying
    @Query("delete from Event e where e.id = :eventId and e.tournament.id = :tournamentId")
    int deleteInTournament(@Param("tournamentId") Long tournamentId, @Param("eventId") Long eventId);

    List<Event> findAllByTournamentIdOrderByIdAsc(Long tournamentId);
    Optional<Event> findByIdAndTournamentId(Long id, Long tournamentId);
}
