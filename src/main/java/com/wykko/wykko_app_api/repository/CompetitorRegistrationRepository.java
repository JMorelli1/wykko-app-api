package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.CompetitorRegistration;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompetitorRegistrationRepository extends JpaRepository<CompetitorRegistration, Long> {
    List<CompetitorRegistration> findAllByTournamentIdOrderByLastNameAscFirstNameAscIdAsc(Long tournamentId);
    Optional<CompetitorRegistration> findByIdAndTournamentId(Long id, Long tournamentId);
}
