package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.EventEntry;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventEntryRepository extends JpaRepository<EventEntry, Long> {

    @EntityGraph(attributePaths = "registration")
    List<EventEntry> findByEventIdOrderByCreatedAtAsc(Long eventId);

    Optional<EventEntry> findByIdAndEventId(Long id, Long eventId);

    boolean existsByEventIdAndRegistrationId(Long eventId, Long registrationId);
}
