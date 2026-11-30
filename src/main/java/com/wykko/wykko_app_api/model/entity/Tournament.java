package com.wykko.wykko_app_api.model.entity;

import com.wykko.wykko_app_api.model.enums.TournamentStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.BatchSize;
 
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
 
@Entity
@Table(name = "tournaments")
@Data
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tournament {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
 
    @Column(nullable = false, length = 255)
    private String name;
 
    @Column(nullable = false, length = 255)
    private String venue;
 
    // An absolute instant (stored as a timestamp with time zone), so the selected start never shifts.
    @Column(nullable = false)
    private Instant startTimestamp;
 
    // Set by the server when the row is first saved; never accepted from a client.
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Setter(AccessLevel.NONE)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TournamentStatus status = TournamentStatus.SETUP;

    @OneToMany (mappedBy = "tournament")
    private List<Ring> rings = new ArrayList<>();

    @OneToMany(mappedBy = "tournament")
    @BatchSize(size = 50)
    private List<Competitor> competitors = new ArrayList<>();

    @OneToMany(mappedBy = "tournament")
    @BatchSize(size = 50)
    private List<Event> events = new ArrayList<>();
 
    @Builder
    public Tournament(String name, String venue, Instant startTimestamp) {
        this.name = name;
        this.venue = venue;
        this.startTimestamp = startTimestamp;
    }

    public void activate() {
        status = TournamentStatus.ACTIVE;
    }

    public void close() {
        status = TournamentStatus.CLOSED;
    }
}
