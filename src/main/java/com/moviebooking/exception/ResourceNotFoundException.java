package com.moviebooking.exception;

public class ResourceNotFoundException extends BookingException {

    public ResourceNotFoundException(ErrorCode errorCode) {
        super(errorCode);
    }

    public ResourceNotFoundException(ErrorCode errorCode, String detailMessage) {
        super(errorCode, detailMessage);
    }

    public ResourceNotFoundException(String resource, String id) {
        super(ErrorCode.BOOKING_NOT_FOUND, resource + " not found with ID: " + id);
    }
}
