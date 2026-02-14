package com.moviebooking.repository;

import com.moviebooking.model.Seat;
import com.moviebooking.model.enums.SeatStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeatRepository extends JpaRepository<Seat, String> {

    List<Seat> findByEventId(String eventId);

    List<Seat> findByEventIdAndStatus(String eventId, SeatStatus status);

    List<Seat> findByIdInAndEventId(List<String> seatIds, String eventId);

    /**
     * Atomically lock seats: only updates rows that are currently AVAILABLE.
     * Returns the count of rows updated — if less than expected, some seats
     * were already locked/reserved (race condition).
     */
    @Modifying
    @Query("UPDATE Seat s SET s.status = :newStatus, s.bookingId = :bookingId, s.lockedAt = CURRENT_TIMESTAMP " +
           "WHERE s.id IN :seatIds AND s.status = 'AVAILABLE'")
    int lockSeats(@Param("seatIds") List<String> seatIds,
                  @Param("newStatus") SeatStatus newStatus,
                  @Param("bookingId") String bookingId);

    @Modifying
    @Query("UPDATE Seat s SET s.status = 'AVAILABLE', s.bookingId = NULL, s.lockedAt = NULL " +
           "WHERE s.bookingId = :bookingId AND s.status = 'LOCKED'")
    int releaseLockedSeats(@Param("bookingId") String bookingId);

    @Modifying
    @Query("UPDATE Seat s SET s.status = 'RESERVED' " +
           "WHERE s.bookingId = :bookingId AND s.status = 'LOCKED'")
    int confirmSeats(@Param("bookingId") String bookingId);

    @Modifying
    @Query("UPDATE Seat s SET s.status = 'AVAILABLE', s.bookingId = NULL, s.lockedAt = NULL " +
           "WHERE s.bookingId = :bookingId AND s.status = 'RESERVED'")
    int releaseReservedSeats(@Param("bookingId") String bookingId);

    List<Seat> findByBookingId(String bookingId);

    List<Seat> findByIdIn(List<String> ids);
}
