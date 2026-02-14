package com.moviebooking.repository;

import com.moviebooking.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface EventRepository extends JpaRepository<Event, String> {

    /**
     * Find upcoming events (events with dateTime after now).
     */
    List<Event> findByDateTimeAfterOrderByDateTimeAsc(LocalDateTime dateTime);

    /**
     * Find events by venue and date.
     */
    @Query("SELECT e FROM Event e WHERE e.venue.id = :venueId AND e.dateTime > :now ORDER BY e.dateTime ASC")
    List<Event> findByVenueAndUpcoming(@Param("venueId") String venueId, @Param("now") LocalDateTime now);

    /**
     * Atomically decrement available seats. Prevents lost-update race conditions
     * that occur with read-modify-write patterns under concurrent bookings.
     */
    @Modifying
    @Query("UPDATE Event e SET e.availableSeats = e.availableSeats - :count WHERE e.id = :eventId AND e.availableSeats >= :count")
    int decrementAvailableSeats(@Param("eventId") String eventId, @Param("count") int count);

    /**
     * Atomically increment available seats (used on cancellation, expiry, payment failure).
     */
    @Modifying
    @Query("UPDATE Event e SET e.availableSeats = e.availableSeats + :count WHERE e.id = :eventId")
    int incrementAvailableSeats(@Param("eventId") String eventId, @Param("count") int count);
}
