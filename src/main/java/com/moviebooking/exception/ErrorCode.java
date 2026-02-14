package com.moviebooking.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Centralized error codes following the Team Service pattern.
 * Every error has a unique machine-readable code, human message, and HTTP status.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // ── 400 Bad Request ──
    VALIDATION_ERROR("BOOKING-VALIDATION-ERROR", "Validation failed", 400),
    INVALID_PARAMS("BOOKING-INVALID-PARAMS", "Invalid request parameters", 400),
    EVENT_SALE_NOT_OPEN("BOOKING-SALE-NOT-OPEN", "Event is in the past or not open for booking", 400),
    MAX_TICKETS_EXCEEDED("BOOKING-MAX-TICKETS", "Maximum ticket limit exceeded for this event", 400),
    INVALID_STATE_TRANSITION("BOOKING-INVALID-STATE", "Invalid booking state transition", 400),

    // ── 401 Unauthorized ──
    WEBHOOK_SIGNATURE_INVALID("PAYMENT-WEBHOOK-UNAUTHORIZED", "Invalid webhook signature", 401),

    // ── 403 Forbidden ──
    BOOKING_OWNERSHIP_MISMATCH("BOOKING-OWNERSHIP-MISMATCH", "Booking does not belong to the specified user", 403),

    // ── 404 Not Found ──
    EVENT_NOT_FOUND("BOOKING-EVENT-NOT-FOUND", "Event not found", 404),
    USER_NOT_FOUND("BOOKING-USER-NOT-FOUND", "User not found", 404),
    BOOKING_NOT_FOUND("BOOKING-NOT-FOUND", "Booking not found", 404),
    SEAT_NOT_FOUND("BOOKING-SEAT-NOT-FOUND", "One or more seats not found for the given event", 404),

    // ── 409 Conflict ──
    USER_ALREADY_EXISTS("BOOKING-USER-EXISTS", "User with this email already exists", 409),
    SEAT_UNAVAILABLE("BOOKING-SEAT-UNAVAILABLE", "One or more seats are not available", 409),
    SEAT_ALREADY_RESERVED("BOOKING-SEAT-RESERVED", "Seat is already reserved (payment completed)", 409),
    SEAT_HELD_BY_OTHER_USER("BOOKING-SEAT-HELD", "Seat is currently held by another user", 409),
    SEAT_LOCK_PARTIAL("BOOKING-SEAT-LOCK-PARTIAL", "Some seats became unavailable during locking", 409),

    // ── 410 Gone ──
    BOOKING_EXPIRED("BOOKING-EXPIRED", "Booking has expired", 410),

    // ── 500 Internal Server Error ──
    INTERNAL_ERROR("BOOKING-INTERNAL-ERROR", "An unexpected error occurred", 500),
    SEAT_LOCK_FAILED("BOOKING-LOCK-FAILED", "Failed to lock seats. Please try again", 500),
    PAYMENT_ORDER_FAILED("BOOKING-PAYMENT-ORDER-FAILED", "Failed to create payment order", 500);

    private final String code;
    private final String message;
    private final int httpStatus;
}
