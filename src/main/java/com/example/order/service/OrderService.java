package com.example.order.service;

import com.example.order.client.InventoryClient;
import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.OrderRequest;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.PaymentRequestedEvent;
import com.example.order.entity.Order;
import com.example.order.enums.OrderStatus;
import com.example.order.enums.PaymentStatus;
import com.example.order.exception.IllegalOrderStateTransitionException;
import com.example.order.exception.InvalidOrderEventException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.kafka.PaymentProducer;
import com.example.order.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final InventoryClient inventoryClient;
    private final PaymentProducer paymentProducer;
    private final TransactionTemplate transactionTemplate;

    /**
     * Not transactional on purpose: the inventory call must not run inside a database transaction,
     * and the order is committed before the payment request is published.
     */
    public void processOrderRequest(OrderRequest request) {
        validateTotalAmount(request);

        Optional<Order> existingOrder = orderRepository.findByCheckoutId(request.checkoutId());
        if (existingOrder.isPresent()) {
            handleDuplicateCheckout(existingOrder.get());
            return;
        }

        String reservationId = inventoryClient.reserveStock(request.checkoutId(), toStockLines(request));

        Order order = toNewOrder(request, reservationId);
        try {
            order = orderRepository.save(order);
        } catch (DataIntegrityViolationException ex) {
            // A concurrent delivery of the same checkout won the unique constraint on checkout_id.
            log.warn("checkoutId={} was persisted by a concurrent delivery; skipping", request.checkoutId());
            return;
        }

        log.info("Created orderId={} for checkoutId={} totalAmount={}",
                order.getId(), order.getCheckoutId(), order.getTotalAmount());
        publishPaymentRequest(order);
    }

    @Transactional
    public void applyPaymentResult(Long orderId, PaymentStatus paymentResult) {
        if (paymentResult == PaymentStatus.PENDING) {
            throw new InvalidOrderEventException("Payment result must be SUCCEEDED or FAILED, got PENDING");
        }

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + orderId));

        if (order.getPaymentStatus() == paymentResult) {
            log.info("Duplicate payment result {} for orderId={} ignored", paymentResult, orderId);
            return;
        }

        if (paymentResult == PaymentStatus.SUCCEEDED) {
            order.markPaymentSucceeded();
        } else {
            order.markPaymentFailed();
        }
        log.info("Order orderId={} updated: orderStatus={} paymentStatus={}",
                orderId, order.getOrderStatus(), order.getPaymentStatus());
    }

    /**
     * Creates an order from the REST API in PENDING status. No inventory reservation is made here.
     */
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        Order order = Order.builder()
                .checkoutId(UUID.randomUUID().toString())
                .customerId(request.customerId())
                .build();
        request.items().forEach(item ->
                order.addItem(item.productId(), null, item.quantity(), item.unitPrice()));

        Order saved = orderRepository.save(order);
        log.info("Created PENDING orderId={} for customerId={} totalAmount={}",
                saved.getId(), saved.getCustomerId(), saved.getTotalAmount());
        return OrderResponse.from(saved);
    }

    /**
     * Customer cancellation. The inventory reservation is released outside any database transaction, and the
     * order is cancelled only after that succeeds. If the release fails, the order stays PAYMENT_PENDING.
     */
    public OrderResponse cancelOrder(Long orderId) {
        Order snapshot = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + orderId));

        if (snapshot.getOrderStatus() == OrderStatus.CANCELLED) {
            throw new IllegalOrderStateTransitionException("Order " + orderId + " is already cancelled");
        }
        if (snapshot.getOrderStatus() == OrderStatus.PAYMENT_PENDING) {
            inventoryClient.releaseReservation(snapshot.getInventoryReservationId());
        }

        // Re-read and re-check inside the transaction so a concurrent state change is rejected, not overwritten.
        return transactionTemplate.execute(status -> {
            Order order = orderRepository.findWithItemsById(orderId)
                    .orElseThrow(() -> new OrderNotFoundException("Order not found: " + orderId));
            order.cancelByCustomer();
            log.info("Order orderId={} cancelled by customer", orderId);
            return OrderResponse.from(order);
        });
    }

    private void handleDuplicateCheckout(Order existingOrder) {
        if (existingOrder.isAwaitingPayment()) {
            // The earlier delivery persisted the order but may have failed to publish the payment request.
            log.warn("Duplicate OrderRequested for checkoutId={}; republishing payment request for orderId={}",
                    existingOrder.getCheckoutId(), existingOrder.getId());
            publishPaymentRequest(existingOrder);
        } else {
            log.info("Duplicate OrderRequested for checkoutId={} ignored; orderId={} is already {}",
                    existingOrder.getCheckoutId(), existingOrder.getId(), existingOrder.getOrderStatus());
        }
    }

    private void publishPaymentRequest(Order order) {
        paymentProducer.publishPaymentRequested(new PaymentRequestedEvent(
                order.getId(),
                order.getCheckoutId(),
                order.getCustomerId(),
                order.getTotalAmount(),
                order.getCustomerEmail(),
                Instant.now()));
    }

    private void validateTotalAmount(OrderRequest request) {
        BigDecimal itemsTotal = request.items().stream()
                .map(item -> item.unitPrice().multiply(BigDecimal.valueOf(item.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (itemsTotal.compareTo(request.totalAmount()) != 0) {
            throw new InvalidOrderEventException(
                    "totalAmount %s does not match item total %s for checkoutId=%s"
                            .formatted(request.totalAmount(), itemsTotal, request.checkoutId()));
        }
    }

    private List<InventoryClient.StockLine> toStockLines(OrderRequest request) {
        return request.items().stream()
                .map(item -> new InventoryClient.StockLine(item.productId(), item.quantity()))
                .toList();
    }

    private Order toNewOrder(OrderRequest request, String reservationId) {
        Order order = Order.builder()
                .checkoutId(request.checkoutId())
                .customerId(request.userId())
                .customerName(request.customerName())
                .customerEmail(request.customerEmail())
                .customerPhone(request.customerPhone())
                .shippingAddress(request.shippingAddress().toEntity())
                .build();
        request.items().forEach(item ->
                order.addItem(item.productId(), item.productName(), item.quantity(), item.unitPrice()));
        order.markInventoryReserved(reservationId);
        return order;
    }
}
