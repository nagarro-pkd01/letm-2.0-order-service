package com.example.order.dto;

import com.example.order.enums.PaymentStatus;

/**
 * Kafka event consumed from the payment response topic. {@code status} is either
 * {@link PaymentStatus#SUCCEEDED} or {@link PaymentStatus#FAILED}.
 */
public record PaymentResultEvent(
        Long orderId,
        PaymentStatus status,
        String paymentReference,
        String failureReason) {
}
