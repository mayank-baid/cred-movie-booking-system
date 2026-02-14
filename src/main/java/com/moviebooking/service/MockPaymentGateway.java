package com.moviebooking.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Mock implementation of PaymentGatewayClient for MVP/testing.
 * In production, replace with RazorpayPaymentGateway, StripePaymentGateway, etc.
 */
@Service
@Slf4j
public class MockPaymentGateway implements PaymentGatewayClient {

    @Override
    public String createOrder(BigDecimal amount, String bookingNumber) {
        String orderId = "order_" + UUID.randomUUID().toString().substring(0, 12);
        log.info("[MockPayment] Created order {} for booking {} amount {}",
                orderId, bookingNumber, amount);
        return orderId;
    }

    @Override
    public String getPaymentUrl(String paymentOrderId) {
        return "https://mock-payment.example.com/pay/" + paymentOrderId;
    }

    @Override
    public void initiateRefund(String transactionId, BigDecimal amount) {
        log.info("[MockPayment] Initiated refund of {} for transaction {}", amount, transactionId);
    }
}
