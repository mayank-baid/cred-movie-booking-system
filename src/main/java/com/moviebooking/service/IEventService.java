package com.moviebooking.service;

import com.moviebooking.dto.EventResponse;
import com.moviebooking.dto.SeatResponse;

import java.util.List;

/**
 * Contract for event (movie) related operations.
 */
public interface IEventService {

    List<EventResponse> getUpcomingEvents();

    EventResponse getEventById(String eventId);

    List<SeatResponse> getAvailableSeats(String eventId);

    List<SeatResponse> getAllSeats(String eventId);
}
