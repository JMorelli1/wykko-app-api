package com.wykko.wykko_app_api.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "event_results")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long eventId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_entry_id", nullable = false, updatable = false)
    private EventEntry entry;

    @Column(name = "competitor_first_name")
    private String firstName;

    @Column(name = "competitor_last_name")
    private String lastName;

    @Column(name = "judge_count_at_calculation")
    private int judgeCount;

    @Column(name = "total_placement_points")
    private long placementTotal;

    @Column(name = "final_rank")
    private Integer place;

    public EventResult(EventEntry entry, long placementTotal, Integer place) {
        Event event = entry.getEvent();
        Competitor registration = entry.getRegistration();
        this.eventId = event.getId();
        this.entry = entry;
        // Save the name and judge count as they were when these standings were calculated.
        this.firstName = registration.getFirstName();
        this.lastName = registration.getLastName();
        this.judgeCount = event.getJudgeCount();
        this.placementTotal = placementTotal;
        this.place = place;
    }
}
