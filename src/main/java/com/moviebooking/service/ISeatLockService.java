package com.moviebooking.service;

import java.util.List;
import java.util.Optional;

/**
 * Contract for seat locking across Redis (distributed fast guard) and DB (durable ACID guard).
 *
 * Callers don't need to know the dual-layer implementation — they just acquire/release/check locks.
 * All Redis operations are atomic (Lua scripts) to prevent TOCTOU races.
 */
public interface ISeatLockService {

    /**
     * Acquire locks for all seats: Redis first, then DB. All-or-nothing semantics.
     *
     * - If a seat is already locked by the same userId in Redis, the lock is overwritten.
     * - If Redis succeeds but DB fails, Redis locks are rolled back.
     *
     * @return number of seats locked
     * @throws com.moviebooking.exception.SeatNotAvailableException if any seat couldn't be locked
     */
    int acquireLocks(String eventId, List<String> seatIds, String bookingId,
                     String userId, int lockDurationSec);

    /**
     * Release locks for all seats of a booking (Redis + DB).
     * Only releases if the lock is still owned by the given bookingId.
     *
     * @return number of DB seats released
     */
    int releaseLocks(String eventId, List<String> seatIds, String bookingId);

    /**
     * Release only DB locks for seats that are RESERVED (used for cancellation after payment).
     *
     * @return number of DB seats released
     */
    int releaseReservedLocks(String eventId, List<String> seatIds, String bookingId);

    /** Check if a specific seat is currently locked in Redis. */
    boolean isSeatLocked(String eventId, String seatId);

    /** Get structured lock info for a seat, or empty if not locked. */
    Optional<SeatLockInfo> getLockInfo(String eventId, String seatId);

    // ─── Result types ───

    /**
     * Immutable record representing who holds a seat lock.
     * Keeps the internal lock value format encapsulated within the service.
     */
    record SeatLockInfo(String userId, String bookingId) {}

}
