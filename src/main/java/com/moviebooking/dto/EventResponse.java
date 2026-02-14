package com.moviebooking.dto;

import com.moviebooking.model.enums.EventType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventResponse {

    private String id;
    private String name;
    private String description;
    private String venueId;
    private String venueName;
    private String venueAddress;
    private int totalSeats;
    private int availableSeats;
    private LocalDateTime dateTime;
    private EventType type;
    private BigDecimal pricePerSeat;
    private String language;
    private String genre;
    private Integer durationMinutes;
}
