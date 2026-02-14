package com.moviebooking.exception;

public class BookingExpiredException extends BookingException {

    public BookingExpiredException(String message) {
        super(ErrorCode.BOOKING_EXPIRED, message);
    }
}
