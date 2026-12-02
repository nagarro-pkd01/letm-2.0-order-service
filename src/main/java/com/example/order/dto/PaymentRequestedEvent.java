package com.example.order.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Kafka event published to the payment request topic after the order is persisted.
 * Payment Service must treat {@code orderId} as its idempotency key.
 */
public record PaymentRequestedEvent(
        Long orderId,
        String checkoutId,
        String userId,
        BigDecimal amount,
        String customerEmail,
        Instant requestedAt) {
}
