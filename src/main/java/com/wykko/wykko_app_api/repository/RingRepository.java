package com.wykko.wykko_app_api.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.wykko.wykko_app_api.model.entity.Ring;

@Repository 
public interface RingRepository extends JpaRepository<Ring, Long>{
  List<Ring> findAllByTournamentId(Long tournamentId);

  @Query("""
      select ring from Ring ring
      where ring.tournament.id = :tournamentId
      and not exists (
          select event.id from Event event
          where event.ring = ring
          and event.status <> 'FINISHED')
      order by ring.id
      """)
  List<Ring> findAvailableInTournament(@Param("tournamentId") Long tournamentId);
  Optional<Ring> findByTournamentIdAndId(Long tournamentId, Long id);
}
