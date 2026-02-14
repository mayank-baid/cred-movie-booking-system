package com.moviebooking.controller;

import com.moviebooking.dto.ApiResponse;
import com.moviebooking.dto.EventResponse;
import com.moviebooking.dto.SeatResponse;
import com.moviebooking.service.IEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
public class EventController {

    private final IEventService eventService;

    /** GET /api/events — List all upcoming events. */
    @GetMapping
    public ResponseEntity<ApiResponse<List<EventResponse>>> getUpcomingEvents() {
        List<EventResponse> events = eventService.getUpcomingEvents();
        return ResponseEntity.ok(ApiResponse.ok(events));
    }

    /** GET /api/events/{eventId} — Get event details. */
    @GetMapping("/{eventId}")
    public ResponseEntity<ApiResponse<EventResponse>> getEvent(@PathVariable String eventId) {
        EventResponse event = eventService.getEventById(eventId);
        return ResponseEntity.ok(ApiResponse.ok(event));
    }

    /** GET /api/events/{eventId}/seats — Get all seats with status. */
    @GetMapping("/{eventId}/seats")
    public ResponseEntity<ApiResponse<List<SeatResponse>>> getSeats(@PathVariable String eventId) {
        List<SeatResponse> seats = eventService.getAllSeats(eventId);
        return ResponseEntity.ok(ApiResponse.ok(seats));
    }

    /** GET /api/events/{eventId}/seats/available — Get only available seats. */
    @GetMapping("/{eventId}/seats/available")
    public ResponseEntity<ApiResponse<List<SeatResponse>>> getAvailableSeats(
            @PathVariable String eventId) {
        List<SeatResponse> seats = eventService.getAvailableSeats(eventId);
        return ResponseEntity.ok(ApiResponse.ok(seats));
    }
}
