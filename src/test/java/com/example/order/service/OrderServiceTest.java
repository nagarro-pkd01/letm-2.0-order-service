package com.example.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.order.client.InventoryClient;
import com.example.order.dto.AddressDto;
import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.OrderRequest;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.PaymentRequestedEvent;
import com.example.order.entity.Order;
import com.example.order.enums.CancellationReason;
import com.example.order.enums.OrderStatus;
import com.example.order.enums.PaymentStatus;
import com.example.order.exception.IllegalOrderStateTransitionException;
import com.example.order.exception.InsufficientStockException;
import com.example.order.exception.InvalidOrderEventException;
import com.example.order.exception.InventoryServiceException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.exception.PaymentPublishException;
import com.example.order.kafka.PaymentProducer;
import com.example.order.repository.OrderRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final AddressDto ADDRESS = new AddressDto("1 Main St", "Springfield", "IL", "62701", "US");

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private InventoryClient inventoryClient;

    @Mock
    private PaymentProducer paymentProducer;

    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private OrderService orderService;

    @Test
    void processOrderRequest_reservesStockPersistsThenPublishesPaymentRequest() {
        when(orderRepository.findByCheckoutId("chk-1")).thenReturn(Optional.empty());
        when(inventoryClient.reserveStock(eq("chk-1"), anyList())).thenReturn("res-1");
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        orderService.processOrderRequest(request("chk-1", "125.00"));

        InOrder inOrder = inOrder(inventoryClient, orderRepository, paymentProducer);
        inOrder.verify(inventoryClient).reserveStock(eq("chk-1"), anyList());
        inOrder.verify(orderRepository).save(any(Order.class));
        inOrder.verify(paymentProducer).publishPaymentRequested(any(PaymentRequestedEvent.class));

        ArgumentCaptor<Order> savedOrder = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(savedOrder.capture());
        assertThat(savedOrder.getValue().getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(savedOrder.getValue().getInventoryReservationId()).isEqualTo("res-1");
    }

    @Test
    void processOrderRequest_duplicateAlreadyConfirmed_isIgnored() {
        Order confirmed = existingOrder("chk-1");
        confirmed.markPaymentSucceeded();
        when(orderRepository.findByCheckoutId("chk-1")).thenReturn(Optional.of(confirmed));

        orderService.processOrderRequest(request("chk-1", "125.00"));

        verifyNoInteractions(inventoryClient, paymentProducer);
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void processOrderRequest_duplicateStillAwaitingPayment_republishesPaymentRequestOnly() {
        when(orderRepository.findByCheckoutId("chk-1")).thenReturn(Optional.of(existingOrder("chk-1")));

        orderService.processOrderRequest(request("chk-1", "125.00"));

        verify(paymentProducer).publishPaymentRequested(any(PaymentRequestedEvent.class));
        verifyNoInteractions(inventoryClient);
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void processOrderRequest_concurrentDuplicateWinsUniqueConstraint_doesNotPublishAgain() {
        when(orderRepository.findByCheckoutId("chk-1")).thenReturn(Optional.empty());
        when(inventoryClient.reserveStock(eq("chk-1"), anyList())).thenReturn("res-1");
        when(orderRepository.save(any(Order.class)))
                .thenThrow(new DataIntegrityViolationException("uk_orders_checkout_id"));

        assertThatCode(() -> orderService.processOrderRequest(request("chk-1", "125.00")))
                .doesNotThrowAnyException();
        verifyNoInteractions(paymentProducer);
    }

    @Test
    void processOrderRequest_insufficientStock_persistsNothingAndPublishesNothing() {
        when(orderRepository.findByCheckoutId("chk-2")).thenReturn(Optional.empty());
        when(inventoryClient.reserveStock(eq("chk-2"), anyList()))
                .thenThrow(new InsufficientStockException("Insufficient stock"));

        assertThatThrownBy(() -> orderService.processOrderRequest(request("chk-2", "125.00")))
                .isInstanceOf(InsufficientStockException.class);

        verify(orderRepository, never()).save(any(Order.class));
        verifyNoInteractions(paymentProducer);
    }

    @Test
    void processOrderRequest_inventoryUnavailable_persistsNothingAndPublishesNothing() {
        when(orderRepository.findByCheckoutId("chk-2")).thenReturn(Optional.empty());
        when(inventoryClient.reserveStock(eq("chk-2"), anyList()))
                .thenThrow(new InventoryServiceException("Inventory down", null));

        assertThatThrownBy(() -> orderService.processOrderRequest(request("chk-2", "125.00")))
                .isInstanceOf(InventoryServiceException.class);

        verify(orderRepository, never()).save(any(Order.class));
        verifyNoInteractions(paymentProducer);
    }

    @Test
    void processOrderRequest_paymentPublishFails_orderStaysPersistedForRetry() {
        when(orderRepository.findByCheckoutId("chk-1")).thenReturn(Optional.empty());
        when(inventoryClient.reserveStock(eq("chk-1"), anyList())).thenReturn("res-1");
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new PaymentPublishException("Kafka unavailable", null))
                .when(paymentProducer).publishPaymentRequested(any(PaymentRequestedEvent.class));

        assertThatThrownBy(() -> orderService.processOrderRequest(request("chk-1", "125.00")))
                .isInstanceOf(PaymentPublishException.class);

        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void processOrderRequest_totalMismatch_isRejectedBeforeAnySideEffect() {
        assertThatThrownBy(() -> orderService.processOrderRequest(request("chk-3", "999.00")))
                .isInstanceOf(InvalidOrderEventException.class);

        verifyNoInteractions(orderRepository, inventoryClient, paymentProducer);
    }

    @Test
    void applyPaymentResult_succeeded_confirmsOrder() {
        Order order = existingOrder("chk-1");
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        orderService.applyPaymentResult(10L, PaymentStatus.SUCCEEDED);

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void applyPaymentResult_failed_cancelsOrder() {
        Order order = existingOrder("chk-1");
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        orderService.applyPaymentResult(10L, PaymentStatus.FAILED);

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void applyPaymentResult_duplicateSameResult_isIgnored() {
        Order order = existingOrder("chk-1");
        order.markPaymentSucceeded();
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        assertThatCode(() -> orderService.applyPaymentResult(10L, PaymentStatus.SUCCEEDED))
                .doesNotThrowAnyException();

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void applyPaymentResult_conflictingResult_isRejected() {
        Order order = existingOrder("chk-1");
        order.markPaymentSucceeded();
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.applyPaymentResult(10L, PaymentStatus.FAILED))
                .isInstanceOf(IllegalOrderStateTransitionException.class);
    }

    @Test
    void applyPaymentResult_unknownOrder_throwsNotFound() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.applyPaymentResult(99L, PaymentStatus.SUCCEEDED))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void applyPaymentResult_pendingIsNotAValidOutcome() {
        assertThatThrownBy(() -> orderService.applyPaymentResult(10L, PaymentStatus.PENDING))
                .isInstanceOf(InvalidOrderEventException.class);

        verifyNoInteractions(orderRepository);
    }

    @Test
    void createOrder_persistsPendingOrderWithoutReservingInventory() {
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CreateOrderRequest request = new CreateOrderRequest("cust-1", List.of(
                new CreateOrderRequest.Item("p-1", 2, new BigDecimal("50.00")),
                new CreateOrderRequest.Item("p-2", 1, new BigDecimal("25.00"))));

        OrderResponse response = orderService.createOrder(request);

        ArgumentCaptor<Order> saved = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(saved.capture());
        assertThat(saved.getValue().getOrderStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(saved.getValue().getCustomerId()).isEqualTo("cust-1");
        assertThat(saved.getValue().getCheckoutId()).isNotBlank();
        assertThat(saved.getValue().getItems()).hasSize(2);
        assertThat(saved.getValue().getTotalAmount()).isEqualByComparingTo("125.00");
        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.totalAmount()).isEqualByComparingTo("125.00");
        assertThat(response.shippingAddress()).isNull();
        verifyNoInteractions(inventoryClient, paymentProducer);
    }

    @Test
    void cancelOrder_pendingOrder_cancelsWithoutTouchingInventory() {
        Order order = pendingOrder();
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(orderRepository.findWithItemsById(10L)).thenReturn(Optional.of(order));
        runTransactionsInline();

        OrderResponse response = orderService.cancelOrder(10L);

        assertThat(response.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(response.cancellationReason()).isEqualTo(CancellationReason.CUSTOMER_CANCELLED);
        verifyNoInteractions(inventoryClient);
    }

    @Test
    void cancelOrder_paymentPending_releasesReservationThenCancels() {
        Order order = existingOrder("chk-cancel");
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(orderRepository.findWithItemsById(10L)).thenReturn(Optional.of(order));
        runTransactionsInline();

        OrderResponse response = orderService.cancelOrder(10L);

        verify(inventoryClient).releaseReservation("res-existing");
        assertThat(response.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(response.cancellationReason()).isEqualTo(CancellationReason.CUSTOMER_CANCELLED);
    }

    @Test
    void cancelOrder_releaseFails_orderStaysPaymentPending() {
        Order order = existingOrder("chk-cancel");
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        doThrow(new InventoryServiceException("Inventory release failed", null))
                .when(inventoryClient).releaseReservation("res-existing");

        assertThatThrownBy(() -> orderService.cancelOrder(10L))
                .isInstanceOf(InventoryServiceException.class);

        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        verify(transactionTemplate, never()).execute(any());
    }

    @Test
    void cancelOrder_alreadyCancelled_isRejectedWithoutInventoryCall() {
        Order order = existingOrder("chk-cancel");
        order.markPaymentFailed();
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.cancelOrder(10L))
                .isInstanceOf(IllegalOrderStateTransitionException.class)
                .hasMessageContaining("already cancelled");
        verifyNoInteractions(inventoryClient);
    }

    @Test
    void cancelOrder_confirmedOrder_isRejectedWithoutInventoryCall() {
        Order order = existingOrder("chk-cancel");
        order.markPaymentSucceeded();
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(orderRepository.findWithItemsById(10L)).thenReturn(Optional.of(order));
        runTransactionsInline();

        assertThatThrownBy(() -> orderService.cancelOrder(10L))
                .isInstanceOf(IllegalOrderStateTransitionException.class);
        verifyNoInteractions(inventoryClient);
        assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    void cancelOrder_unknownOrder_throwsNotFound() {
        when(orderRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.cancelOrder(99L))
                .isInstanceOf(OrderNotFoundException.class);
        verifyNoInteractions(inventoryClient);
    }

    private void runTransactionsInline() {
        when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> ((TransactionCallback<?>) invocation.getArgument(0)).doInTransaction(null));
    }

    private Order pendingOrder() {
        Order order = Order.builder()
                .checkoutId("chk-pending")
                .customerId("user-1")
                .build();
        order.addItem("p-1", null, 1, new BigDecimal("10.00"));
        return order;
    }

    private OrderRequest request(String checkoutId, String totalAmount) {
        return new OrderRequest(
                checkoutId,
                "user-1",
                "Jane",
                "jane@example.com",
                null,
                ADDRESS,
                List.of(
                        new OrderRequest.Item("p-1", "Keyboard", 2, new BigDecimal("50.00")),
                        new OrderRequest.Item("p-2", "Mouse", 1, new BigDecimal("25.00"))),
                new BigDecimal(totalAmount));
    }

    private Order existingOrder(String checkoutId) {
        Order order = Order.builder()
                .checkoutId(checkoutId)
                .customerId("user-1")
                .customerName("Jane")
                .customerEmail("jane@example.com")
                .shippingAddress(ADDRESS.toEntity())
                .build();
        order.addItem("p-1", "Keyboard", 2, new BigDecimal("50.00"));
        order.addItem("p-2", "Mouse", 1, new BigDecimal("25.00"));
        order.markInventoryReserved("res-existing");
        return order;
    }
}
