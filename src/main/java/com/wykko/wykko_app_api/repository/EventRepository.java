package com.wykko.wykko_app_api.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.wykko.wykko_app_api.model.entity.Event;
import com.wykko.wykko_app_api.model.enums.ResultState;

@Repository 
public interface EventRepository extends JpaRepository<Event, Long> {
    @Query("""
            select count(e) from Event e
            where e.tournament.id = :tournamentId
            and (e.resultState is null or e.resultState <> :published)
            """)
    long countUnpublished(@Param("tournamentId") Long tournamentId, @Param("published") ResultState published);

    @Modifying
    @Query("delete from Event e where e.id = :eventId and e.tournament.id = :tournamentId")
    int deleteInTournament(@Param("tournamentId") Long tournamentId, @Param("eventId") Long eventId);

    List<Event> findAllByTournamentIdOrderByIdAsc(Long tournamentId);

    @EntityGraph(attributePaths = "ring")
    List<Event> findAllWithRingByTournamentIdOrderByIdAsc(Long tournamentId);
    List<Event> findAllByTournamentIdAndScorekeeperIdOrderByIdAsc(Long tournamentId, Long scorekeeperId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :eventId and e.tournament.id = :tournamentId")
    Optional<Event> findForUpdate(@Param("eventId") Long eventId, @Param("tournamentId") Long tournamentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select e from Event e
            where e.id in (select entry.event.id from EventEntry entry where entry.registration.id = :registrationId)
            order by e.id
            """)
    List<Event> findAllForRegistrationForUpdate(@Param("registrationId") Long registrationId);

    Optional<Event> findByIdAndTournamentId(Long id, Long tournamentId);
}
