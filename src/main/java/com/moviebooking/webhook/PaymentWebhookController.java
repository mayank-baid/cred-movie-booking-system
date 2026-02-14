package com.moviebooking.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moviebooking.dto.PaymentWebhookPayload;
import com.moviebooking.service.IBookingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Receives async payment webhooks from the 3rd party payment provider.
 * Verifies HMAC signature, then delegates to BookingService for confirmation or failure.
 */
@RestController
@RequestMapping("/webhooks")
@RequiredArgsConstructor
@Slf4j
public class PaymentWebhookController {

    private final IBookingService bookingService;
    private final ObjectMapper objectMapper;

    @Value("${payment.webhook.secret:default-webhook-secret}")
    private String webhookSecret;

    @PostMapping("/payment")
    public ResponseEntity<Void> handlePaymentWebhook(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Payment-Signature", required = false) String signature) {

        // Verify HMAC signature — reject if missing or invalid
        if (signature == null || !verifyHmac(rawBody, signature, webhookSecret)) {
            log.warn("Missing or invalid webhook signature. Rejecting.");
            return ResponseEntity.status(401).build();
        }

        PaymentWebhookPayload payload;
        try {
            payload = objectMapper.readValue(rawBody, PaymentWebhookPayload.class);
        } catch (Exception e) {
            log.error("Failed to parse webhook payload", e);
            return ResponseEntity.ok().build(); // Acknowledge to avoid retries
        }

        log.info("Received payment webhook: event={}, orderId={}", payload.getEvent(), payload.getOrderId());

        switch (payload.getEvent()) {
            case "payment.captured" -> {
                try {
                    bookingService.confirmBooking(payload.getOrderId(), payload.getTransactionId());
                    log.info("Booking confirmed for order {}", payload.getOrderId());
                } catch (Exception e) {
                    log.error("Error confirming booking for order {}: {}",
                            payload.getOrderId(), e.getMessage());
                }
            }
            case "payment.failed" -> {
                try {
                    bookingService.handlePaymentFailure(payload.getOrderId());
                    log.info("Payment failure handled for order {}", payload.getOrderId());
                } catch (Exception e) {
                    log.error("Error handling payment failure for order {}: {}",
                            payload.getOrderId(), e.getMessage());
                }
            }
            default -> log.info("Ignoring webhook event: {}", payload.getEvent());
        }

        // Always return 200 to acknowledge receipt
        return ResponseEntity.ok().build();
    }

    private boolean verifyHmac(String body, String signature, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
            String computed = HexFormat.of().formatHex(hash);
            // Constant-time comparison to prevent timing attacks
            return MessageDigest.isEqual(
                    computed.getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.error("HMAC verification failed", e);
            return false;
        }
    }
}
