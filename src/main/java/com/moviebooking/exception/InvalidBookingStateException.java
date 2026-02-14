package com.moviebooking.exception;

public class InvalidBookingStateException extends BookingException {

    public InvalidBookingStateException(String message) {
        super(ErrorCode.INVALID_STATE_TRANSITION, message);
    }
}
