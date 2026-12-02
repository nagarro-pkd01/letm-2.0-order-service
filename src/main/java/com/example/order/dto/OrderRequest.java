package com.example.order.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Internal command used by the order processing flow. It is built from {@link OrderRequestedEvent}
 * by the Kafka listener, so business logic never depends on the Kafka message type.
 */
public record OrderRequest(
        String checkoutId,
        String userId,
        String customerName,
        String customerEmail,
        String customerPhone,
        AddressDto shippingAddress,
        List<Item> items,
        BigDecimal totalAmount) {

    public record Item(String productId, String productName, int quantity, BigDecimal unitPrice) {
    }
}
