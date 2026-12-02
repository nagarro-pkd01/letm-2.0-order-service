package com.example.order.entity;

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
import jakarta.persistence.Index;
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
@Table(
        name = "orders",
        indexes = @Index(name = "idx_orders_user_id", columnList = "user_id")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "checkout_id", nullable = false, unique = true, length = 100)
    private String checkoutId;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "customer_name", nullable = false, length = 255)
    private String customerName;

    @Column(name = "customer_email", nullable = false, length = 255)
    private String customerEmail;

    @Column(name = "customer_phone", length = 30)
    private String customerPhone;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "street", column = @Column(name = "shipping_street", nullable = false, length = 255)),
            @AttributeOverride(name = "city", column = @Column(name = "shipping_city", nullable = false, length = 100)),
            @AttributeOverride(name = "state", column = @Column(name = "shipping_state", length = 100)),
            @AttributeOverride(name = "postalCode", column = @Column(name = "shipping_postal_code", nullable = false, length = 20)),
            @AttributeOverride(name = "country", column = @Column(name = "shipping_country", nullable = false, length = 2))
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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    @Builder
    private Order(String checkoutId, String userId, String customerName, String customerEmail,
                  String customerPhone, Address shippingAddress, String inventoryReservationId) {
        this.checkoutId = checkoutId;
        this.userId = userId;
        this.customerName = customerName;
        this.customerEmail = customerEmail;
        this.customerPhone = customerPhone;
        this.shippingAddress = shippingAddress;
        this.inventoryReservationId = inventoryReservationId;
        this.orderStatus = OrderStatus.PENDING_PAYMENT;
        this.paymentStatus = PaymentStatus.PENDING;
        this.totalAmount = BigDecimal.ZERO;
    }

    public void addItem(String productId, String productName, int quantity, BigDecimal unitPrice) {
        OrderItem item = new OrderItem(productId, productName, quantity, unitPrice);
        item.attachTo(this);
        items.add(item);
        totalAmount = totalAmount.add(item.getSubtotal());
    }

    public void markPaymentSucceeded() {
        requirePendingPayment("confirm");
        paymentStatus = PaymentStatus.SUCCEEDED;
        orderStatus = OrderStatus.CONFIRMED;
    }

    public void markPaymentFailed() {
        requirePendingPayment("cancel");
        paymentStatus = PaymentStatus.FAILED;
        orderStatus = OrderStatus.CANCELLED;
    }

    public boolean isAwaitingPayment() {
        return paymentStatus == PaymentStatus.PENDING && orderStatus == OrderStatus.PENDING_PAYMENT;
    }

    private void requirePendingPayment(String action) {
        if (!isAwaitingPayment()) {
            throw new IllegalOrderStateTransitionException(
                    "Cannot %s order %s: orderStatus=%s, paymentStatus=%s"
                            .formatted(action, id, orderStatus, paymentStatus));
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
