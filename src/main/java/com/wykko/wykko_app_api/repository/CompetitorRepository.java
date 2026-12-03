package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.Competitor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface CompetitorRepository extends JpaRepository<Competitor, Long> {
    List<Competitor> findAllByTournamentIdOrderByLastNameAscFirstNameAscIdAsc(Long tournamentId);
    @Query("""
        select c
        from Competitor c
        where c.tournament.id = :tournamentId 
        and not exists (select e.id
            from EventEntry e
            where e.event.id = :eventId
            and e.registration = c) 
        order by c.lastName, c.firstName, c.id
        """)
    List<Competitor> findEligible(Long tournamentId, Long eventId);

    Optional<Competitor> findByIdAndTournamentId(Long id, Long tournamentId);
}
