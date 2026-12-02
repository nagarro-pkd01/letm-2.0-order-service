package com.example.order.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.order.dto.CreateOrderRequest;
import com.example.order.dto.OrderResponse;
import com.example.order.dto.OrderSearchCriteria;
import com.example.order.dto.OrderSummaryResponse;
import com.example.order.enums.CancellationReason;
import com.example.order.enums.OrderStatus;
import com.example.order.enums.PaymentStatus;
import com.example.order.exception.GlobalExceptionHandler;
import com.example.order.exception.IllegalOrderStateTransitionException;
import com.example.order.exception.InvalidOrderQueryException;
import com.example.order.exception.InventoryServiceException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.service.OrderQueryService;
import com.example.order.service.OrderService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    @Mock
    private OrderQueryService orderQueryService;

    @Mock
    private OrderService orderService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new OrderController(orderQueryService, orderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();
    }

    @Test
    void searchWithoutParameters_usesNoFiltersAndNewestFirstPaging() throws Exception {
        when(orderQueryService.searchOrders(any(), any())).thenReturn(new PageImpl<OrderSummaryResponse>(List.of()));

        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isOk());

        ArgumentCaptor<OrderSearchCriteria> criteria = ArgumentCaptor.forClass(OrderSearchCriteria.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(orderQueryService).searchOrders(criteria.capture(), pageable.capture());

        assertThat(criteria.getValue()).isEqualTo(new OrderSearchCriteria(null, null, null, null));
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    @Test
    void searchWithAllParameters_passesFiltersAndPagingThrough() throws Exception {
        when(orderQueryService.searchOrders(any(), any())).thenReturn(new PageImpl<OrderSummaryResponse>(List.of()));

        mockMvc.perform(get("/api/v1/orders")
                        .param("customerId", "cust-1")
                        .param("status", "CONFIRMED")
                        .param("createdFrom", "2026-01-01")
                        .param("createdTo", "2026-01-31")
                        .param("page", "1")
                        .param("size", "5")
                        .param("sort", "totalAmount,asc"))
                .andExpect(status().isOk());

        ArgumentCaptor<OrderSearchCriteria> criteria = ArgumentCaptor.forClass(OrderSearchCriteria.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(orderQueryService).searchOrders(criteria.capture(), pageable.capture());

        assertThat(criteria.getValue()).isEqualTo(new OrderSearchCriteria(
                "cust-1", OrderStatus.CONFIRMED, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)));
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "totalAmount"));
    }

    @Test
    void searchWithUnknownStatus_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/orders").param("status", "SHIPPED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'status'"));

        verifyNoInteractions(orderQueryService);
    }

    @Test
    void searchWithMalformedDate_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/orders").param("createdFrom", "2026-13-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid value for parameter 'createdFrom'"));

        verifyNoInteractions(orderQueryService);
    }

    @Test
    void searchWithUnsupportedSort_returnsBadRequest() throws Exception {
        when(orderQueryService.searchOrders(any(), any()))
                .thenThrow(new InvalidOrderQueryException("Unsupported sort property: customerEmail"));

        mockMvc.perform(get("/api/v1/orders").param("sort", "customerEmail,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unsupported sort property: customerEmail"));
    }

    @Test
    void getOrder_unknownId_returnsNotFound() throws Exception {
        when(orderQueryService.getOrder(99L)).thenThrow(new OrderNotFoundException("Order not found: 99"));

        mockMvc.perform(get("/api/v1/orders/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Order not found: 99"));
    }

    @Test
    void getOrderByCheckoutId_unknownCheckout_returnsNotFound() throws Exception {
        when(orderQueryService.getOrderByCheckoutId("chk-9"))
                .thenThrow(new OrderNotFoundException("Order not found for checkoutId: chk-9"));

        mockMvc.perform(get("/api/v1/orders/checkout/chk-9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void legacyRoutes_areRemoved() throws Exception {
        mockMvc.perform(get("/api/orders")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/orders/user/user-1")).andExpect(status().isNotFound());

        verifyNoInteractions(orderQueryService);
    }

    @Test
    void createOrder_validRequest_returns201WithLocation() throws Exception {
        when(orderService.createOrder(any())).thenReturn(response(42L, OrderStatus.PENDING, null));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/orders/42"))
                .andExpect(jsonPath("$.orderId").value(42))
                .andExpect(jsonPath("$.status").value("PENDING"));

        ArgumentCaptor<CreateOrderRequest> captor = ArgumentCaptor.forClass(CreateOrderRequest.class);
        verify(orderService).createOrder(captor.capture());
        assertThat(captor.getValue().customerId()).isEqualTo("cust-1");
        assertThat(captor.getValue().items()).hasSize(1);
    }

    @Test
    void createOrder_missingCustomerAndEmptyItems_returnsValidationErrors() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.customerId").exists())
                .andExpect(jsonPath("$.errors.items").exists());

        verifyNoInteractions(orderService);
    }

    @Test
    void createOrder_zeroQuantityAndNegativePrice_returnsBadRequest() throws Exception {
        String body = "{\"customerId\":\"cust-1\",\"items\":[{\"productId\":\"p-1\",\"quantity\":0,\"unitPrice\":-1}]}";

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isMap());

        verifyNoInteractions(orderService);
    }

    @Test
    void cancelOrder_pendingOrder_returnsCancelledOrder() throws Exception {
        when(orderService.cancelOrder(42L))
                .thenReturn(response(42L, OrderStatus.CANCELLED, CancellationReason.CUSTOMER_CANCELLED));

        mockMvc.perform(post("/api/v1/orders/42/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("CUSTOMER_CANCELLED"));
    }

    @Test
    void cancelOrder_alreadyCancelled_returnsConflict() throws Exception {
        when(orderService.cancelOrder(42L))
                .thenThrow(new IllegalOrderStateTransitionException("Order 42 is already cancelled"));

        mockMvc.perform(post("/api/v1/orders/42/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Order 42 is already cancelled"));
    }

    @Test
    void cancelOrder_inventoryReleaseFails_returnsServiceUnavailable() throws Exception {
        when(orderService.cancelOrder(42L))
                .thenThrow(new InventoryServiceException("Inventory release failed for reservationId=res-1", null));

        mockMvc.perform(post("/api/v1/orders/42/cancel"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(
                        "Inventory service unavailable; order state is unchanged, retry the request"));
    }

    @Test
    void cancelOrder_unknownOrder_returnsNotFound() throws Exception {
        when(orderService.cancelOrder(99L)).thenThrow(new OrderNotFoundException("Order not found: 99"));

        mockMvc.perform(post("/api/v1/orders/99/cancel"))
                .andExpect(status().isNotFound());
    }

    private static final String VALID_CREATE_BODY =
            "{\"customerId\":\"cust-1\",\"items\":[{\"productId\":\"p-1\",\"quantity\":2,\"unitPrice\":50.00}]}";

    private static OrderResponse response(Long orderId, OrderStatus status, CancellationReason reason) {
        return new OrderResponse(orderId, "chk-" + orderId, "cust-1", null, null, null, null,
                new BigDecimal("100.00"), status, PaymentStatus.PENDING, reason, List.of(), null, null);
    }
}
