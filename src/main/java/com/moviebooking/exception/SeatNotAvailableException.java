package com.moviebooking.exception;

public class SeatNotAvailableException extends BookingException {

    public SeatNotAvailableException(ErrorCode errorCode) {
        super(errorCode, errorCode.getMessage());
    }

    public SeatNotAvailableException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
