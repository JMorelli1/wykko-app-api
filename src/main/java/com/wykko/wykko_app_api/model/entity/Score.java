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
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "scores")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Score {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false, updatable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_entry_id", nullable = false, updatable = false)
    private EventEntry entry;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scorekeeper_id")
    private User scorekeeper;

    @Column(nullable = false, updatable = false)
    private int judgeChairNumber;

    @Column(name = "score", nullable = false, precision = 5, scale = 3)
    private BigDecimal value;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public Score(EventEntry entry, int judgeChairNumber, BigDecimal value, User scorekeeper) {
        this.event = entry.getEvent();
        this.entry = entry;
        this.judgeChairNumber = judgeChairNumber;
        correct(value, scorekeeper);
    }

    public void correct(BigDecimal value, User scorekeeper) {
        this.value = value;
        this.scorekeeper = scorekeeper;
    }
}
