package com.moviebooking.mapper;

import com.moviebooking.dto.BookingResponse;
import com.moviebooking.dto.SeatResponse;
import com.moviebooking.model.Booking;
import com.moviebooking.model.Event;
import com.moviebooking.model.Seat;
import com.moviebooking.model.Ticket;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class BookingMapper {

    private final SeatMapper seatMapper;

    public BookingResponse toResponse(Booking booking, Event event,
                                      List<Seat> seats, List<Ticket> tickets,
                                      String paymentUrl) {
        List<SeatResponse> seatResponses = seatMapper.toResponseList(seats);

        List<String> ticketIds = (tickets != null && !tickets.isEmpty())
                ? tickets.stream().map(Ticket::getId).toList()
                : null;

        return BookingResponse.builder()
                .bookingId(booking.getId())
                .bookingNumber(booking.getBookingNumber())
                .userId(booking.getUser().getId())
                .eventId(event.getId())
                .eventName(event.getName())
                .venueName(event.getVenue().getName())
                .eventDateTime(event.getDateTime())
                .seats(seatResponses)
                .totalAmount(booking.getTotalAmount())
                .status(booking.getStatus().name())
                .bookingExpiry(booking.getBookingExpiry())
                .paymentUrl(paymentUrl)
                .createdAt(booking.getCreatedAt())
                .ticketIds(ticketIds)
                .build();
    }
}
