package com.moviebooking.mapper;

import com.moviebooking.dto.EventResponse;
import com.moviebooking.model.Event;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class EventMapper {

    public EventResponse toResponse(Event event) {
        return EventResponse.builder()
                .id(event.getId())
                .name(event.getName())
                .description(event.getDescription())
                .venueId(event.getVenue().getId())
                .venueName(event.getVenue().getName())
                .venueAddress(event.getVenue().getAddress())
                .totalSeats(event.getTotalSeats())
                .availableSeats(event.getAvailableSeats())
                .dateTime(event.getDateTime())
                .type(event.getType())
                .pricePerSeat(event.getPricePerSeat())
                .language(event.getLanguage())
                .genre(event.getGenre())
                .durationMinutes(event.getDurationMinutes())
                .build();
    }

    public List<EventResponse> toResponseList(List<Event> events) {
        return events.stream().map(this::toResponse).toList();
    }
}
