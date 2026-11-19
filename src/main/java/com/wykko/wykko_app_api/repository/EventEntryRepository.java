package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.EventEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventEntryRepository extends JpaRepository<EventEntry, Long> {

    List<EventEntry> findByEventIdOrderByCreatedAtAsc(Long eventId);

    boolean existsByEventIdAndRegistrationId(Long eventId, Long registrationId);
}