package com.example.order.dto;

import com.example.order.entity.Order;
import com.example.order.entity.OrderItem;
import com.example.order.enums.CancellationReason;
import com.example.order.enums.OrderStatus;
import com.example.order.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long orderId,
        String checkoutId,
        String customerId,
        String customerName,
        String customerEmail,
        String customerPhone,
        AddressDto shippingAddress,
        BigDecimal totalAmount,
        OrderStatus status,
        PaymentStatus paymentStatus,
        CancellationReason cancellationReason,
        List<ItemResponse> items,
        Instant createdAt,
        Instant updatedAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getCheckoutId(),
                order.getCustomerId(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getCustomerPhone(),
                order.getShippingAddress() == null ? null : AddressDto.from(order.getShippingAddress()),
                order.getTotalAmount(),
                order.getOrderStatus(),
                order.getPaymentStatus(),
                order.getCancellationReason(),
                order.getItems().stream().map(ItemResponse::from).toList(),
                order.getCreatedAt(),
                order.getUpdatedAt());
    }

    public record ItemResponse(
            String productId,
            String productName,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal subtotal) {

        static ItemResponse from(OrderItem item) {
            return new ItemResponse(
                    item.getProductId(),
                    item.getProductName(),
                    item.getQuantity(),
                    item.getUnitPrice(),
                    item.getSubtotal());
        }
    }
}
