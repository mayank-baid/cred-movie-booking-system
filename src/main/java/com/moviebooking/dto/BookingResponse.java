package com.moviebooking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingResponse {

    private String bookingId;
    private String bookingNumber;
    private String userId;
    private String eventId;
    private String eventName;
    private String venueName;
    private LocalDateTime eventDateTime;
    private List<SeatResponse> seats;
    private BigDecimal totalAmount;
    private String status;
    private LocalDateTime bookingExpiry;
    private String paymentUrl;
    private LocalDateTime createdAt;
    private List<String> ticketIds;
}
