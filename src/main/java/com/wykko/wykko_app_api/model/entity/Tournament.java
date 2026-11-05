package com.wykko.wykko_app_api.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
 
import java.time.Instant;
 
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
 
    @Builder
    public Tournament(String name, String venue, Instant startTimestamp) {
        this.name = name;
        this.venue = venue;
        this.startTimestamp = startTimestamp;
    }
}
