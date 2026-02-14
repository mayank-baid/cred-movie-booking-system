package com.moviebooking.service;

import com.moviebooking.config.BookingConfig;
import com.moviebooking.dto.BookingResponse;
import com.moviebooking.mapper.BookingMapper;
import com.moviebooking.model.Booking;
import com.moviebooking.model.Event;
import com.moviebooking.model.Seat;
import com.moviebooking.model.Ticket;
import com.moviebooking.repository.SeatRepository;
import com.moviebooking.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * Utility methods extracted from BookingService to reduce its size and responsibilities.
 * Handles:
 *   - Building booking responses (fetching related entities)
 *   - Generating unique booking/ticket numbers
 */
@Component
@RequiredArgsConstructor
public class BookingHelper {

    private final SeatRepository seatRepository;
    private final TicketRepository ticketRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final BookingMapper bookingMapper;
    private final BookingConfig bookingConfig;
    private final Clock clock;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /**
     * Build a full BookingResponse from a Booking entity.
     * Fetches related seats, tickets, and payment URL.
     */
    public BookingResponse buildResponse(Booking booking) {
        Event event = booking.getEvent();
        List<String> seatIds = booking.getSeatIds();
        List<Seat> seats = seatRepository.findByIdIn(seatIds);
        List<Ticket> tickets = ticketRepository.findByBookingId(booking.getId());
        String paymentUrl = booking.getPaymentOrderId() != null
                ? paymentGatewayClient.getPaymentUrl(booking.getPaymentOrderId())
                : null;
        return bookingMapper.toResponse(booking, event, seats, tickets, paymentUrl);
    }

    /**
     * Generate a unique booking number using UUID (safe across restarts and multiple instances).
     * Format: BKG-20260214-a1b2c3d4
     */
    public String generateBookingNumber() {
        String datePart = LocalDateTime.now(clock).format(DATE_FMT);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        return bookingConfig.getBookingNumberPrefix() + "-" + datePart + "-" + uuid;
    }

    /**
     * Generate a unique ticket number using UUID (safe across restarts and multiple instances).
     * Format: TKT-20260214-a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4
     */
    public String generateTicketNumber() {
        String datePart = LocalDateTime.now(clock).format(DATE_FMT);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        return bookingConfig.getTicketNumberPrefix() + "-" + datePart + "-" + uuid;
    }
}
