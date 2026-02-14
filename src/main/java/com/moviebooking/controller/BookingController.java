package com.moviebooking.controller;

import com.moviebooking.dto.*;
import com.moviebooking.service.IBookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final IBookingService bookingService;

    /**
     * POST /api/bookings
     *
     * Initiate a booking: validates seats, locks them in Redis + DB,
     * creates payment order, returns booking details with payment URL.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<BookingResponse>> initiateBooking(
            @Valid @RequestBody BookingRequest request) {
        BookingResponse response = bookingService.initiateBooking(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Booking initiated. Complete payment before expiry.", response));
    }

    /**
     * POST /api/bookings/{bookingId}/cancel?userId=...
     *
     * Cancel a booking (LOCKED or CONFIRMED).
     * Uses cancellation strategy for refund calculation.
     */
    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<ApiResponse<CancellationResponse>> cancelBooking(
            @PathVariable String bookingId,
            @RequestParam String userId) {
        CancellationResponse response = bookingService.cancelBooking(bookingId, userId);
        return ResponseEntity.ok(ApiResponse.ok("Booking cancelled successfully.", response));
    }

    /**
     * GET /api/bookings/{bookingId}
     */
    @GetMapping("/{bookingId}")
    public ResponseEntity<ApiResponse<BookingResponse>> getBooking(
            @PathVariable String bookingId) {
        BookingResponse response = bookingService.getBookingById(bookingId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * GET /api/bookings/user/{userId}
     */
    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> getUserBookings(
            @PathVariable String userId) {
        List<BookingResponse> bookings = bookingService.getUserBookings(userId);
        return ResponseEntity.ok(ApiResponse.ok(bookings));
    }
}
