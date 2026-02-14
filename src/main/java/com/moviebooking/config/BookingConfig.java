package com.moviebooking.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Data
@Configuration
@ConfigurationProperties(prefix = "booking")
public class BookingConfig {

    /**
     * System clock — injected into services for testability.
     * Tests can replace with Clock.fixed() to control time.
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }

    /** Default lock duration for seats in seconds. */
    private int defaultLockDurationSec = 10;

    /** Grace period after lock expiry to account for in-flight payments (in seconds). */
    private int paymentGracePeriodSec = 0;

    /** Interval in ms for the expiry scheduler. */
    private long expiryCheckIntervalMs = 10000;

    /** Prefix for human-readable booking numbers. */
    private String bookingNumberPrefix = "BKG";

    /** Prefix for human-readable ticket numbers. */
    private String ticketNumberPrefix = "TKT";
}
