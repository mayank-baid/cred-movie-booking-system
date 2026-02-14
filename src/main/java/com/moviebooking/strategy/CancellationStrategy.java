package com.moviebooking.strategy;

import java.math.BigDecimal;

/**
 * Strategy interface for calculating cancellation refunds.
 * Each implementation encapsulates a different refund policy.
 */
public interface CancellationStrategy {

    /**
     * Calculate refund amount given the total booking amount.
     */
    BigDecimal calculateRefund(BigDecimal bookingAmount);

    /**
     * Human-readable description of the refund policy.
     */
    String getPolicyDescription();
}
