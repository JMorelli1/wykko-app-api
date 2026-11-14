package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.Ring;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository 
public interface RingRepository extends JpaRepository<Ring, Long>{
  List<Ring> findAllByTournamentId(Long tournamentId);
  Optional<Ring> findByTournamentIdAndId(Long tournamentId, Long id);
}
