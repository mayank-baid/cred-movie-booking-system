package com.moviebooking.repository;

import com.moviebooking.model.Booking;
import com.moviebooking.statemachine.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, String> {

    /**
     * Fetch user bookings with Event + Venue eagerly loaded (avoids N+1 queries).
     * Seats and tickets are fetched separately in BookingHelper.buildResponse().
     */
    @Query("SELECT b FROM Booking b JOIN FETCH b.event e JOIN FETCH e.venue WHERE b.user.id = :userId ORDER BY b.createdAt DESC")
    List<Booking> findByUserIdOrderByCreatedAtDesc(@Param("userId") String userId);

    List<Booking> findByStatusAndBookingExpiryBefore(BookingStatus status, LocalDateTime now);

    List<Booking> findByUserIdAndEventId(String userId, String eventId);

    /** Lookup by payment gateway's order ID (used by webhook). */
    Optional<Booking> findByPaymentOrderId(String paymentOrderId);

    /**
     * Find INITIATED bookings older than cutoff — these represent bookings where the process
     * crashed between creating the booking record and acquiring locks (Redis locked, DB not locked).
     * Redis TTL self-heals the lock, but the orphaned INITIATED booking record needs cleanup.
     */
    List<Booking> findByStatusAndCreatedAtBefore(BookingStatus status, LocalDateTime cutoff);

    /**
     * Fetch booking with pessimistic lock (SELECT ... FOR UPDATE).
     * Prevents race conditions between scheduler and webhook threads
     * that could both read LOCKED and double-release seats.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") String id);

}
