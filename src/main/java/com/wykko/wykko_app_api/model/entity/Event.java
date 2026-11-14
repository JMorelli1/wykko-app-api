package com.wykko.wykko_app_api.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.AccessLevel;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Event {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tournament_id", nullable = false, updatable = false)
    private Tournament tournament;
    @Column(nullable = false, length = 255)
    private String name;
    @Column(nullable = false, updatable = false)
    private String status = "SETUP";
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scorekeeper_id", updatable = false)
    private User scorekeeper;
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public Event(Tournament tournament, String name) {
        this.tournament = tournament;
        this.name = name;
    }
    public void rename(String name) { this.name = name; }
}
