package com.moviebooking.model;

import com.moviebooking.model.enums.EventType;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "events",
       uniqueConstraints = @UniqueConstraint(columnNames = {"name", "dateTime", "venue_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @EqualsAndHashCode.Include
    private String id;

    @Column(nullable = false)
    private String name;

    private String description;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @Column(nullable = false)
    private int totalSeats;

    @Column(nullable = false)
    private int availableSeats;

    @Column(nullable = false)
    private LocalDateTime dateTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventType type;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerSeat;

    // ── Metadata fields ──

    private String language;

    private String genre;

    private String posterUrl;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    private LocalDateTime createdAt;

    /** Optimistic locking to prevent lost updates on availableSeats under concurrency. */
    @Version
    private int version;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
