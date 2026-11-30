package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.EventEntry;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventEntryRepository extends JpaRepository<EventEntry, Long> {

    List<EventEntry> findByEventIdOrderByCreatedAtAsc(Long eventId);

    boolean existsByEventIdAndRegistrationId(Long eventId, Long registrationId);

    Optional<EventEntry> findByIdAndEventId(Long id, Long eventId);

    /** Bulk delete scoped to the event, so an entry id from another event can never be removed. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM EventEntry e WHERE e.id = :entryId AND e.event.id = :eventId")
    int deleteEntry(@Param("entryId") Long entryId, @Param("eventId") Long eventId);

    /** Raw scores reference the entry with a restrictive foreign key, so they are removed first. */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query(value = "DELETE FROM event_entry_scores WHERE event_entry_id = :entryId", nativeQuery = true)
    int deleteScoresByEntryId(@Param("entryId") Long entryId);
}
