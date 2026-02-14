package com.moviebooking.validation;

import com.moviebooking.exception.BookingException;
import com.moviebooking.exception.ErrorCode;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.model.Event;
import com.moviebooking.model.Seat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Pure validation utility — no side effects, no DB writes, no Redis calls.
 * Validates preconditions and throws on violations.
 *
 * Seat availability is determined by Redis (source of truth) in BookingService,
 * not by DB status here.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingValidationUtil {

    private final Clock clock;

    public void validateEventBookable(Event event) {
        if (event.getDateTime().isBefore(LocalDateTime.now(clock))) {
            throw new BookingException(ErrorCode.EVENT_SALE_NOT_OPEN,
                    "Cannot book seats for a past event: " + event.getName());
        }
    }

    public void validateSeatsExist(List<Seat> foundSeats, List<String> requestedIds) {
        if (foundSeats.size() != requestedIds.size()) {
            throw new ResourceNotFoundException(ErrorCode.SEAT_NOT_FOUND,
                    "Some seats not found. Requested: " + requestedIds.size()
                    + ", found: " + foundSeats.size());
        }
    }
}
