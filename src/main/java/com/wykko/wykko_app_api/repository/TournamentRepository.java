package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.Tournament;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
 
@Repository
public interface TournamentRepository extends JpaRepository<Tournament, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tournament t where t.id = :id")
    Optional<Tournament> findForUpdate(@Param("id") Long id);

    @Query("select t from Tournament t where exists (select e.id from Event e where e.tournament = t and e.scorekeeper.id = :id) order by t.startTimestamp desc, t.id desc")
    List<Tournament> findAssigned(@Param("id") Long id);

    // Latest start first; id breaks ties so the order is always stable.
    @EntityGraph(attributePaths = "rings")
    List<Tournament> findAllByOrderByStartTimestampDescIdDesc();
}
