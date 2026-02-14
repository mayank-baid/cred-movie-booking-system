package com.moviebooking.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Partial refund — cancellation 24-48 hours before the event. */
public class PartialRefundStrategy implements CancellationStrategy {

    private final int refundPercentage;

    public PartialRefundStrategy(int refundPercentage) {
        this.refundPercentage = refundPercentage;
    }

    @Override
    public BigDecimal calculateRefund(BigDecimal bookingAmount) {
        return bookingAmount
                .multiply(BigDecimal.valueOf(refundPercentage))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    @Override
    public String getPolicyDescription() {
        return refundPercentage + "% refund (cancelled 24-48 hours before event)";
    }
}
