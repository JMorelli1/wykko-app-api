package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.Tournament;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
 
@Repository
public interface TournamentRepository extends JpaRepository<Tournament, Long> {
    // Latest start first; id breaks ties so the order is always stable.
    @EntityGraph(attributePaths = "rings")
    List<Tournament> findAllByOrderByStartTimestampDescIdDesc();
}
