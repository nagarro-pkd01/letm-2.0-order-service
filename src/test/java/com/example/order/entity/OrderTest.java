package com.example.order.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.order.enums.OrderStatus;
import com.example.order.enums.PaymentStatus;
import com.example.order.exception.IllegalOrderStateTransitionException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OrderTest {

    @Test
    void newOrderIsAwaitingPaymentAndTotalsItems() {
        Order order = newOrder();

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(order.isAwaitingPayment()).isTrue();
        assertThat(order.getTotalAmount()).isEqualByComparingTo("125.00");
    }

    @Test
    void itemSubtotalIsUnitPriceTimesQuantity() {
        Order order = newOrder();

        assertThat(order.getItems().get(0).getSubtotal()).isEqualByComparingTo("100.00");
    }

    @Test
    void paymentSuccessConfirmsOrder() {
        Order order = newOrder();

        order.markPaymentSucceeded();

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void paymentFailureCancelsOrder() {
        Order order = newOrder();

        order.markPaymentFailed();

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void cannotCancelAfterConfirmation() {
        Order order = newOrder();
        order.markPaymentSucceeded();

        assertThatThrownBy(order::markPaymentFailed)
                .isInstanceOf(IllegalOrderStateTransitionException.class);
    }

    @Test
    void cannotConfirmAfterCancellation() {
        Order order = newOrder();
        order.markPaymentFailed();

        assertThatThrownBy(order::markPaymentSucceeded)
                .isInstanceOf(IllegalOrderStateTransitionException.class);
    }

    private Order newOrder() {
        Order order = Order.builder()
                .checkoutId("chk-1")
                .userId("user-1")
                .customerName("Jane")
                .customerEmail("jane@example.com")
                .shippingAddress(new Address("1 Main St", "Springfield", "IL", "62701", "US"))
                .build();
        order.addItem("p-1", "Keyboard", 2, new BigDecimal("50.00"));
        order.addItem("p-2", "Mouse", 1, new BigDecimal("25.00"));
        return order;
    }
}
