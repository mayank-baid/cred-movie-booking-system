package com.moviebooking.strategy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Factory that selects the cancellation refund strategy based on time until the event.
 *
 * Policy:
 *   - 48+ hours before event → Full refund (100%)
 *   - 24-48 hours before event → Partial refund (50%)
 *   - Less than 24 hours → No refund
 */
@Component
@RequiredArgsConstructor
public class CancellationStrategyFactory {

    private final Clock clock;

    public CancellationStrategy getStrategy(LocalDateTime eventDateTime) {
        long hoursUntilEvent = ChronoUnit.HOURS.between(LocalDateTime.now(clock), eventDateTime);

        if (hoursUntilEvent >= 48) {
            return new FullRefundStrategy();
        } else if (hoursUntilEvent >= 24) {
            return new PartialRefundStrategy(50);
        } else {
            return new NoRefundStrategy();
        }
    }
}
