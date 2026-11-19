package com.wykko.wykko_app_api.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "competitors")
@Data
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Competitor {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;
    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tournament_id", nullable = false)
    @EqualsAndHashCode.Exclude
    private Tournament tournament;

    @Builder
    public Competitor(String firstName, String lastName, Tournament tournament) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.tournament = tournament;
    }
}
