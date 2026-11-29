package com.wykko.wykko_app_api.repository;

import com.wykko.wykko_app_api.model.entity.EventResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EventResultRepository extends JpaRepository<EventResult, Long> {
    @Modifying
    @Query("delete from EventResult r where r.eventId = :eventId")
    void deleteForEvent(Long eventId);
}
