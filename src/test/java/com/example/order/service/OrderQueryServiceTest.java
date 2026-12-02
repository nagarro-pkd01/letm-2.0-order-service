package com.example.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.order.dto.AddressDto;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.OrderSearchCriteria;
import com.example.order.dto.OrderSummaryResponse;
import com.example.order.entity.Order;
import com.example.order.enums.OrderStatus;
import com.example.order.exception.InvalidOrderQueryException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class OrderQueryServiceTest {

    private static final AddressDto ADDRESS = new AddressDto("1 Main St", "Springfield", "IL", "62701", "US");

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private OrderQueryService orderQueryService;

    @Test
    void getOrder_returnsOrderWithItems() {
        when(orderRepository.findWithItemsById(10L)).thenReturn(Optional.of(existingOrder("chk-1")));

        OrderResponse response = orderQueryService.getOrder(10L);

        assertThat(response.checkoutId()).isEqualTo("chk-1");
        assertThat(response.items()).hasSize(2);
    }

    @Test
    void getOrder_unknownId_throwsNotFound() {
        when(orderRepository.findWithItemsById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderQueryService.getOrder(99L))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void getOrderByCheckoutId_returnsOrderWithItems() {
        when(orderRepository.findWithItemsByCheckoutId("chk-1")).thenReturn(Optional.of(existingOrder("chk-1")));

        OrderResponse response = orderQueryService.getOrderByCheckoutId("chk-1");

        assertThat(response.checkoutId()).isEqualTo("chk-1");
        assertThat(response.items()).hasSize(2);
    }

    @Test
    void getOrderByCheckoutId_unknownCheckout_throwsNotFound() {
        when(orderRepository.findWithItemsByCheckoutId("chk-9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderQueryService.getOrderByCheckoutId("chk-9"))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void searchOrders_mapsEveryOrderOnThePageToSummary() {
        when(orderRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(existingOrder("chk-1"))));

        Page<OrderSummaryResponse> page = orderQueryService.searchOrders(emptyCriteria(), PageRequest.of(0, 20));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).checkoutId()).isEqualTo("chk-1");
        assertThat(page.getContent().get(0).status()).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    @Test
    void searchOrders_mapsStatusSortToOrderStatusAndAddsIdTieBreaker() {
        when(orderRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        orderQueryService.searchOrders(emptyCriteria(), PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "status")));

        verify(orderRepository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getSort())
                .isEqualTo(Sort.by(Sort.Order.asc("orderStatus"), Sort.Order.desc("id")));
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void searchOrders_rejectsUnknownSortProperty_withoutQuerying() {
        Pageable pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "customerEmail"));

        assertThatThrownBy(() -> orderQueryService.searchOrders(emptyCriteria(), pageable))
                .isInstanceOf(InvalidOrderQueryException.class)
                .hasMessageContaining("customerEmail");

        verifyNoInteractions(orderRepository);
    }

    @Test
    void searchOrders_createdFromAfterCreatedTo_isRejectedWithoutQuerying() {
        OrderSearchCriteria criteria = new OrderSearchCriteria(
                null, null, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 31));

        assertThatThrownBy(() -> orderQueryService.searchOrders(criteria, PageRequest.of(0, 20)))
                .isInstanceOf(InvalidOrderQueryException.class);

        verifyNoInteractions(orderRepository);
    }

    @Test
    void searchOrders_sameDayRange_isAccepted() {
        when(orderRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        OrderSearchCriteria criteria = new OrderSearchCriteria(
                null, null, LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 15));

        orderQueryService.searchOrders(criteria, PageRequest.of(0, 20));

        verify(orderRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    private OrderSearchCriteria emptyCriteria() {
        return new OrderSearchCriteria(null, null, null, null);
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
