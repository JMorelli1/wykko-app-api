package com.wykko.wykko_app_api.model.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.CreationTimestamp;

import com.wykko.wykko_app_api.model.enums.EventStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "events")
@Data
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Event {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(nullable = false)
    private Integer judgeCount = 3;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventStatus status = EventStatus.SETUP;

    /** True when the roster changed after draft calculations were last produced. */
    @Column(name = "calculations_outdated", nullable = false)
    private boolean calculationsOutdated = false;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tournament_id", nullable = false, updatable = false)
    private Tournament tournament;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scorekeeper_id")
    private User scorekeeper;

    @OneToMany(mappedBy = "event")
    private List<EventEntry> entries = new ArrayList<>();

    @OneToOne
    @JoinColumn(name = "ring_id", unique = true)
    private Ring ring;

    @Builder
    public Event(Tournament tournament, String name, int judgeCount) {
        this.tournament = tournament;
        this.name = name;
        this.judgeCount = judgeCount;
    }

    public void setName(String name) {
        this.name = name.trim();
    }
}
