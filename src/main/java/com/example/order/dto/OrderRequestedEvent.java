package com.example.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

/**
 * Kafka event published by Checkout Service on topic {@code app.kafka.topics.order-requested}.
 * Kafka-only contract; do not reuse the HTTP DTOs for this message.
 */
public record OrderRequestedEvent(
        @NotBlank String checkoutId,
        @NotBlank String userId,
        @NotBlank String customerName,
        @NotBlank @Email String customerEmail,
        String customerPhone,
        @NotNull @Valid AddressDto shippingAddress,
        @NotEmpty List<@Valid Item> items,
        @NotNull @DecimalMin("0.00") BigDecimal totalAmount) {

    public record Item(
            @NotBlank String productId,
            @NotBlank String productName,
            @NotNull @Positive Integer quantity,
            @NotNull @DecimalMin("0.00") BigDecimal price) {
    }
}
