package com.example.order.dto;

import com.example.order.entity.Order;
import com.example.order.enums.CancellationReason;
import com.example.order.enums.OrderStatus;
import com.example.order.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Order representation for list results. Line items are omitted; fetch an order by id for its items.
 */
public record OrderSummaryResponse(
        Long orderId,
        String checkoutId,
        String customerId,
        OrderStatus status,
        PaymentStatus paymentStatus,
        CancellationReason cancellationReason,
        BigDecimal totalAmount,
        Instant createdAt,
        Instant updatedAt) {

    public static OrderSummaryResponse from(Order order) {
        return new OrderSummaryResponse(
                order.getId(),
                order.getCheckoutId(),
                order.getCustomerId(),
                order.getOrderStatus(),
                order.getPaymentStatus(),
                order.getCancellationReason(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }
}
