package com.moviebooking.controller;

import com.moviebooking.dto.ApiResponse;
import com.moviebooking.dto.BookingResponse;
import com.moviebooking.service.IBookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * DEV/TEST endpoint to simulate payment gateway callbacks.
 *
 * In production, payments are processed by the real gateway which calls
 * our webhook at POST /webhooks/payment (with HMAC signature verification).
 *
 * This endpoint lets you test the full booking flow without needing to
 * compute HMAC signatures or integrate a real payment provider.
 *
 * It exercises the exact same code path as the real webhook.
 */
@RestController
@RequestMapping("/api/test")
@RequiredArgsConstructor
public class PaymentSimulationController {

    private final IBookingService bookingService;

    /**
     * POST /api/test/payment/simulate
     *
     * Body: { "bookingId": "...", "success": true/false }
     *
     * - success=true  → same as payment.captured webhook → CONFIRMED
     * - success=false → same as payment.failed webhook   → CANCELLED
     */
    @PostMapping("/payment/simulate")
    public ResponseEntity<ApiResponse<BookingResponse>> simulatePayment(
            @RequestBody Map<String, Object> body) {

        String bookingId = (String) body.get("bookingId");
        boolean success = Boolean.TRUE.equals(body.get("success"));

        BookingResponse response = bookingService.simulatePayment(bookingId, success);

        String message = success
                ? "Payment simulated as SUCCESS. Booking confirmed."
                : "Payment simulated as FAILURE. Booking cancelled.";

        return ResponseEntity.ok(ApiResponse.ok(message, response));
    }
}
