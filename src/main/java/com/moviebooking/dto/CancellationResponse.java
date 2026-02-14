package com.moviebooking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CancellationResponse {
    private String bookingId;
    private String bookingNumber;
    private String status;
    private BigDecimal refundAmount;
    private String refundPolicyDescription;
}
