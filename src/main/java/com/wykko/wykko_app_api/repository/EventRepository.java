package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {
    List<Event> findAllByTournamentIdOrderByIdAsc(Long tournamentId);
    Optional<Event> findByIdAndTournamentId(Long id, Long tournamentId);
}
