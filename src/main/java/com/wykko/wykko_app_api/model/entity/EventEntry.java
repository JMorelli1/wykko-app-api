package com.wykko.wykko_app_api.model.entity;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(
    name = "event_entries",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_event_entries_event_registration",
            columnNames = {"event_id", "registration_id"}
        )
    }
)
public class EventEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false, updatable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registration_id", nullable = false, updatable = false)
    private CompetitorRegistration registration;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EventEntry() {}

    public EventEntry(Event event, CompetitorRegistration registration) {
        this.event = event;
        this.registration = registration;
    }

    public Long getId() {
        return id;
    }

    public Event getEvent() {
        return event;
    }

    public CompetitorRegistration getRegistration() {
        return registration;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}