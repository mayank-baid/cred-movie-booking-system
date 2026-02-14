package com.moviebooking.service;

import com.moviebooking.dto.BookingRequest;
import com.moviebooking.dto.BookingResponse;
import com.moviebooking.dto.CancellationResponse;

import java.util.List;

/**
 * Contract for the booking lifecycle:
 *   initiateBooking → confirmBooking (webhook) → cancelBooking
 */
public interface IBookingService {

    /** Lock seats, create booking, create payment order. */
    BookingResponse initiateBooking(BookingRequest request);

    /** Called by payment webhook on success. Confirms booking, creates tickets. */
    BookingResponse confirmBooking(String paymentOrderId, String paymentTxnId);

    /** Called by payment webhook on failure. Releases seats, cancels booking. */
    BookingResponse handlePaymentFailure(String paymentOrderId);

    /** User-initiated cancellation. Uses cancellation strategy for refund. */
    CancellationResponse cancelBooking(String bookingId, String userId);

    /** Expire LOCKED bookings whose lock timer has run out. Called by scheduler. */
    void expireBookings();

    /**
     * Simulate a payment gateway callback for testing.
     * Looks up the booking, extracts the paymentOrderId, and delegates to
     * confirmBooking (success) or handlePaymentFailure (failure).
     * Exercises the exact same code path as the real webhook.
     */
    BookingResponse simulatePayment(String bookingId, boolean success);

    BookingResponse getBookingById(String bookingId);

    List<BookingResponse> getUserBookings(String userId);
}
