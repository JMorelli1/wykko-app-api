package com.wykko.wykko_app_api.model.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity 
@Table(name = "rings")
@Data
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ring {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
 
    @Column(nullable = false, length = 255)
    private String name;
 
    @Column(nullable = true, length = 255)
    private String location;

    // Set by the server when the row is first saved; never accepted from a client.
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tournament_id", nullable = false)
    @EqualsAndHashCode.Exclude
    private Tournament tournament;

    @Builder
    public Ring(String name, String location, Tournament tournament) {
        this.name = name;
        this.location = location;
        this.tournament = tournament;
    }
}
