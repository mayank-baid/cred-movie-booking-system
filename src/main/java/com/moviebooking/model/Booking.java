package com.moviebooking.model;

import com.moviebooking.statemachine.BookingStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "bookings", indexes = {
        @Index(name = "idx_booking_status_expiry", columnList = "status, bookingExpiry"),
        @Index(name = "idx_booking_payment_order", columnList = "payment_order_id"),
        @Index(name = "idx_booking_user_created", columnList = "user_id, createdAt"),
        @Index(name = "idx_booking_status_created", columnList = "status, createdAt")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @EqualsAndHashCode.Include
    private String id;

    /** Human-readable booking number, e.g. BKG-20260216-00042 */
    @Column(name = "booking_number", unique = true)
    private String bookingNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false)
    private int numberOfSeats;

    /** Seat IDs associated with this booking, stored in a separate join table. */
    @ElementCollection
    @CollectionTable(name = "booking_seats", joinColumns = @JoinColumn(name = "booking_id"))
    @Column(name = "seat_id")
    @Builder.Default
    private List<String> seatIds = new ArrayList<>();

    /** Payment order ID returned by the payment gateway. */
    @Column(name = "payment_order_id", length = 100)
    private String paymentOrderId;

    /** Payment transaction ID from the gateway webhook. */
    @Column(name = "payment_txn_id", length = 100)
    private String paymentTxnId;

    private LocalDateTime bookingExpiry;

    private LocalDateTime lockedAt;

    private LocalDateTime confirmedAt;

    private LocalDateTime cancelledAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** Optimistic locking to prevent lost updates under concurrency. */
    @Version
    private int version;

    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<Ticket> tickets = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    /**
     * Transition the booking to a new status.
     * Validates the transition is legal via the state machine, then updates
     * the status and any associated timestamps.
     *
     * @param newStatus the target status
     * @throws IllegalStateException if the transition is invalid
     */
    public void transitionTo(BookingStatus newStatus) {
        BookingStatus.validateTransition(this.status, newStatus);
        this.status = newStatus;

        switch (newStatus) {
            case LOCKED -> this.lockedAt = LocalDateTime.now();
            case CONFIRMED -> this.confirmedAt = LocalDateTime.now();
            case CANCELLED -> this.cancelledAt = LocalDateTime.now();
            default -> { /* EXPIRED — no special timestamp */ }
        }
    }
}
