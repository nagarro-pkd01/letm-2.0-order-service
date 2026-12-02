package com.example.order.entity;

import com.example.order.enums.CancellationReason;
import com.example.order.enums.OrderStatus;
import com.example.order.enums.PaymentStatus;
import com.example.order.exception.IllegalOrderStateTransitionException;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "checkout_id", nullable = false, unique = true, length = 100)
    private String checkoutId;

    @Column(name = "customer_id", nullable = false, length = 100)
    private String customerId;

    @Column(name = "customer_name", length = 255)
    private String customerName;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Column(name = "customer_phone", length = 30)
    private String customerPhone;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "street", column = @Column(name = "shipping_street", length = 255)),
            @AttributeOverride(name = "city", column = @Column(name = "shipping_city", length = 100)),
            @AttributeOverride(name = "state", column = @Column(name = "shipping_state", length = 100)),
            @AttributeOverride(name = "postalCode", column = @Column(name = "shipping_postal_code", length = 20)),
            @AttributeOverride(name = "country", column = @Column(name = "shipping_country", length = 2))
    })
    private Address shippingAddress;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_status", nullable = false, length = 32)
    private OrderStatus orderStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 32)
    private PaymentStatus paymentStatus;

    @Column(name = "inventory_reservation_id", length = 100)
    private String inventoryReservationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_reason", length = 32)
    private CancellationReason cancellationReason;

    @Column(name = "inventory_first_attempt_at")
    private Instant inventoryFirstAttemptAt;

    @Column(name = "payment_requested_at")
    private Instant paymentRequestedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    @Builder
    private Order(String checkoutId, String customerId, String customerName, String customerEmail,
                  String customerPhone, Address shippingAddress) {
        this.checkoutId = checkoutId;
        this.customerId = customerId;
        this.customerName = customerName;
        this.customerEmail = customerEmail;
        this.customerPhone = customerPhone;
        this.shippingAddress = shippingAddress;
        this.orderStatus = OrderStatus.PENDING;
        this.paymentStatus = PaymentStatus.PENDING;
        this.totalAmount = BigDecimal.ZERO;
    }

    public void addItem(String productId, String productName, int quantity, BigDecimal unitPrice) {
        OrderItem item = new OrderItem(productId, productName, quantity, unitPrice);
        item.attachTo(this);
        items.add(item);
        totalAmount = totalAmount.add(item.getSubtotal());
    }

    public void markInventoryReserved(String reservationId) {
        requireStatus(OrderStatus.PENDING, "reserve inventory for");
        inventoryReservationId = reservationId;
        orderStatus = OrderStatus.PAYMENT_PENDING;
    }

    public void markPaymentSucceeded() {
        requireAwaitingPayment("confirm");
        paymentStatus = PaymentStatus.SUCCEEDED;
        orderStatus = OrderStatus.CONFIRMED;
    }

    public void markPaymentFailed() {
        requireAwaitingPayment("cancel");
        paymentStatus = PaymentStatus.FAILED;
        orderStatus = OrderStatus.CANCELLED;
        cancellationReason = CancellationReason.PAYMENT_FAILED;
    }

    /**
     * Customer-initiated cancellation. Allowed while the order is PENDING, or PAYMENT_PENDING with no
     * payment result yet. The caller must release any inventory reservation before calling this.
     */
    public void cancelByCustomer() {
        boolean cancellable = orderStatus == OrderStatus.PENDING
                || (orderStatus == OrderStatus.PAYMENT_PENDING && paymentStatus == PaymentStatus.PENDING);
        if (!cancellable) {
            throw new IllegalOrderStateTransitionException(
                    "Cannot cancel order %s: orderStatus=%s, paymentStatus=%s"
                            .formatted(id, orderStatus, paymentStatus));
        }
        orderStatus = OrderStatus.CANCELLED;
        cancellationReason = CancellationReason.CUSTOMER_CANCELLED;
    }

    public boolean isAwaitingPayment() {
        return paymentStatus == PaymentStatus.PENDING && orderStatus == OrderStatus.PAYMENT_PENDING;
    }

    private void requireAwaitingPayment(String action) {
        if (!isAwaitingPayment()) {
            throw new IllegalOrderStateTransitionException(
                    "Cannot %s order %s: orderStatus=%s, paymentStatus=%s"
                            .formatted(action, id, orderStatus, paymentStatus));
        }
    }

    private void requireStatus(OrderStatus expected, String action) {
        if (orderStatus != expected) {
            throw new IllegalOrderStateTransitionException(
                    "Cannot %s order %s: orderStatus=%s".formatted(action, id, orderStatus));
        }
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
