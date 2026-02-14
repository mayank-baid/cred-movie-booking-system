package com.moviebooking.service;

import com.moviebooking.model.Booking;
import com.moviebooking.repository.BookingRepository;
import com.moviebooking.repository.EventRepository;
import com.moviebooking.statemachine.BookingStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Handles expiration of a single booking in its own transaction.
 *
 * Extracted into a separate bean so that each booking expiration runs in
 * an independent transaction (REQUIRES_NEW). This prevents:
 *   1. One failed expiry from rolling back the entire batch.
 *   2. A dirty persistence context from corrupting subsequent saves.
 *
 * IMPORTANT: Methods accept booking IDs (not entities) because the caller
 * (BookingService.expireBookings) is non-transactional. Entities loaded there
 * are detached, and their lazy associations (Event, seatIds) would throw
 * LazyInitializationException if accessed in a new transaction. Re-fetching
 * by ID inside the new transaction ensures a fully managed entity.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingExpiryHelper {

    private final ISeatLockService seatLockService;
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;

    /**
     * Expire a single LOCKED booking: release seats, restore available count, transition to EXPIRED.
     * Runs in its own transaction so failures are isolated.
     *
     * @param bookingId the ID of the booking to expire (re-fetched inside this transaction)
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void expireSingleBooking(String bookingId) {
        Optional<Booking> bookingOpt = bookingRepository.findByIdForUpdate(bookingId);
        if (bookingOpt.isEmpty()) {
            log.warn("Booking {} not found during expiry. Skipping.", bookingId);
            return;
        }

        Booking booking = bookingOpt.get();

        if (booking.getStatus() != BookingStatus.LOCKED) {
            log.info("Booking {} is {} (not LOCKED). Skipping expiry.", bookingId, booking.getStatus());
            return;
        }

        String eventId = booking.getEvent().getId();
        List<String> seatIds = booking.getSeatIds();

        int released = seatLockService.releaseLocks(eventId, seatIds, bookingId);

        eventRepository.incrementAvailableSeats(eventId, released);

        booking.transitionTo(BookingStatus.EXPIRED);
        bookingRepository.save(booking);

        log.info("Booking {} EXPIRED. Released {} seats.", bookingId, released);
    }

    /**
     * Cancel orphaned INITIATED bookings — these represent bookings where the process crashed
     * between creating the record and completing lock acquisition.
     *
     * @param bookingId the ID of the orphaned booking (re-fetched inside this transaction)
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cancelOrphanedBooking(String bookingId) {
        Optional<Booking> bookingOpt = bookingRepository.findByIdForUpdate(bookingId);
        if (bookingOpt.isEmpty()) {
            return;
        }

        Booking booking = bookingOpt.get();
        if (booking.getStatus() != BookingStatus.INITIATED) {
            log.info("Booking {} is {} (not INITIATED). Skipping orphan cleanup.", bookingId, booking.getStatus());
            return;
        }

        booking.transitionTo(BookingStatus.CANCELLED);
        bookingRepository.save(booking);
        log.info("Orphaned INITIATED booking {} cancelled.", bookingId);
    }
}
