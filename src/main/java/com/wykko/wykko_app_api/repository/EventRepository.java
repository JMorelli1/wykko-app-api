package com.wykko.wykko_app_api.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.wykko.wykko_app_api.model.entity.Event;

@Repository 
public interface EventRepository extends JpaRepository<Event, Long> {
    @EntityGraph(attributePaths = "entries.registration")
    List<Event> findAllByTournamentIdOrderByIdAsc(Long tournamentId);
    Optional<Event> findByIdAndTournamentId(Long id, Long tournamentId);
}
