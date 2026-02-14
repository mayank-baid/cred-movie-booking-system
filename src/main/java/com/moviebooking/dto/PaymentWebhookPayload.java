package com.moviebooking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Payload received from the 3rd party payment gateway webhook.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentWebhookPayload {

    /** Event type, e.g. "payment.captured", "payment.failed" */
    private String event;

    /** The payment order ID (our reference from createOrder) */
    private String orderId;

    /** The gateway's transaction reference */
    private String transactionId;

    /** Payment amount */
    private BigDecimal amount;
}
