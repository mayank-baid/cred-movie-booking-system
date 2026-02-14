package com.moviebooking.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.moviebooking.model.enums.SeatStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "seats",
       uniqueConstraints = @UniqueConstraint(columnNames = {"seatNumber", "event_id"}),
       indexes = {
               @Index(name = "idx_seat_event_status", columnList = "event_id, status"),
               @Index(name = "idx_seat_booking", columnList = "bookingId")
       })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @EqualsAndHashCode.Include
    private String id;

    @Column(nullable = false)
    private String seatNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    @JsonIgnore
    private Event event;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatStatus status;

    /** Per-seat price (supports premium/regular pricing). */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /**
     * The booking that currently holds/reserved this seat. Null when AVAILABLE.
     * Deliberately kept as String (not @ManyToOne) because bulk SQL updates in
     * SeatRepository bypass JPA relations and reference bookingId as a plain column.
     */
    private String bookingId;

    private LocalDateTime lockedAt;

    private LocalDateTime updatedAt;

    /** Optimistic locking for concurrent seat updates. */
    @Version
    private int version;

    @PrePersist
    protected void onCreate() {
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // ── Domain behavior (encapsulates status + bookingId transitions) ──

    /** Lock this seat for a booking. */
    public void lock(String bookingId) {
        this.status = SeatStatus.LOCKED;
        this.bookingId = bookingId;
        this.lockedAt = LocalDateTime.now();
    }

    /** Release this seat back to available. */
    public void release() {
        this.status = SeatStatus.AVAILABLE;
        this.bookingId = null;
        this.lockedAt = null;
    }

    /** Reserve this seat (payment completed). */
    public void reserve() {
        this.status = SeatStatus.RESERVED;
    }
}
