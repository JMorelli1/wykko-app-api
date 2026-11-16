package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.Competitor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CompetitorRepository extends JpaRepository<Competitor, Long> {
    List<Competitor> findAllByTournamentIdOrderByLastNameAscFirstNameAscIdAsc(Long tournamentId);
    Optional<Competitor> findByIdAndTournamentId(Long id, Long tournamentId);
}
