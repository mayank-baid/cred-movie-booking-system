package com.moviebooking.statemachine;

import java.util.Map;
import java.util.Set;

/**
 * Central definition of all legal booking state transitions.
 * Without this, any code could set any status — leading to bugs like
 * EXPIRED → CONFIRMED (zombie booking) or LOCKED → EXPIRED → CONFIRMED.
 *
 * States:
 *   INITIATED → LOCKED → CONFIRMED | EXPIRED | CANCELLED
 *
 * INITIATED: Booking record created, seat locking in progress.
 * LOCKED:    Seats locked in Redis + DB, awaiting payment via webhook.
 * CONFIRMED: Payment received, tickets created, seats RESERVED.
 * EXPIRED:   Lock timer ran out without payment.
 * CANCELLED: User explicitly cancelled (before or after payment).
 */
public enum BookingStatus {

    INITIATED,
    LOCKED,
    CONFIRMED,
    EXPIRED,
    CANCELLED;

    private static final Map<BookingStatus, Set<BookingStatus>> TRANSITIONS = Map.of(
            INITIATED, Set.of(LOCKED, CANCELLED),
            LOCKED,    Set.of(CONFIRMED, EXPIRED, CANCELLED),
            CONFIRMED, Set.of(CANCELLED),
            EXPIRED,   Set.of(),
            CANCELLED, Set.of()
    );

    private static final Set<BookingStatus> ACTIVE_STATES = Set.of(INITIATED, LOCKED);

    /** A booking is active if it's still in progress (not yet paid, expired, or cancelled). */
    public boolean isActive() {
        return ACTIVE_STATES.contains(this);
    }

    /**
     * Validate that a transition from {@code from} to {@code to} is legal.
     *
     * @throws IllegalStateException if the transition is not allowed
     */
    public static void validateTransition(BookingStatus from, BookingStatus to) {
        Set<BookingStatus> allowed = TRANSITIONS.getOrDefault(from, Set.of());
        if (!allowed.contains(to)) {
            throw new IllegalStateException(
                    "Invalid booking transition: " + from + " → " + to
                    + ". Allowed from " + from + ": " + allowed
            );
        }
    }
}
