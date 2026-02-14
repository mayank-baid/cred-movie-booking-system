package com.moviebooking.scheduler;

import com.moviebooking.service.IBookingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled task that runs periodically to expire LOCKED bookings
 * whose lock duration + grace period has exceeded, and clean up orphaned INITIATED bookings.
 *
 * Uses ShedLock to ensure only one instance runs this task at a time in a multi-instance deployment.
 * Uses the IBookingService interface for loose coupling.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingExpiryScheduler {

    private final IBookingService bookingService;

    @Scheduled(fixedRateString = "${booking.expiry-check-interval-ms:60000}")
    @SchedulerLock(name = "expireBookings", lockAtLeastFor = "30s", lockAtMostFor = "5m")
    public void checkExpiredBookings() {
        log.debug("Running booking expiry check...");
        bookingService.expireBookings();
    }
}
