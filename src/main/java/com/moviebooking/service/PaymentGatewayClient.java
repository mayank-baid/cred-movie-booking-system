package com.moviebooking.service;

import java.math.BigDecimal;

/**
 * Abstracts the 3rd party payment gateway.
 * Allows swapping Razorpay/Stripe/PayU without changing booking logic.
 */
public interface PaymentGatewayClient {

    /**
     * Create a payment order with the gateway.
     *
     * @param amount        the amount to charge
     * @param bookingNumber our booking reference (e.g. "BKG-20260216-00042")
     * @return the gateway's order ID (e.g. "order_xyz123")
     */
    String createOrder(BigDecimal amount, String bookingNumber);

    /**
     * Get the payment URL for the user to complete payment.
     *
     * @param paymentOrderId the gateway order ID
     * @return the URL to redirect the user to
     */
    String getPaymentUrl(String paymentOrderId);

    /**
     * Initiate a refund for a captured payment.
     *
     * @param transactionId the gateway's transaction ID
     * @param amount        the refund amount (can be partial)
     */
    void initiateRefund(String transactionId, BigDecimal amount);
}
