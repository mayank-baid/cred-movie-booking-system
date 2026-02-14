package com.moviebooking.strategy;

import java.math.BigDecimal;

/** Full refund — cancellation 48+ hours before the event. */
public class FullRefundStrategy implements CancellationStrategy {

    @Override
    public BigDecimal calculateRefund(BigDecimal bookingAmount) {
        return bookingAmount;
    }

    @Override
    public String getPolicyDescription() {
        return "Full refund (cancelled 48+ hours before event)";
    }
}
