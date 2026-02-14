package com.moviebooking.strategy;

import java.math.BigDecimal;

/** No refund — cancellation less than 24 hours before the event. */
public class NoRefundStrategy implements CancellationStrategy {

    @Override
    public BigDecimal calculateRefund(BigDecimal bookingAmount) {
        return BigDecimal.ZERO;
    }

    @Override
    public String getPolicyDescription() {
        return "No refund (cancelled less than 24 hours before event)";
    }
}
