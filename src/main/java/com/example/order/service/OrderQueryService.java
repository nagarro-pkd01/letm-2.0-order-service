package com.example.order.service;

import com.example.order.dto.OrderResponse;
import com.example.order.dto.OrderSearchCriteria;
import com.example.order.dto.OrderSummaryResponse;
import com.example.order.exception.InvalidOrderQueryException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.repository.OrderRepository;
import com.example.order.repository.OrderSpecifications;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderQueryService {

    /** Public sort name mapped to the entity property. Anything else is rejected. */
    private static final Map<String, String> SORT_PROPERTIES = Map.of(
            "createdAt", "createdAt",
            "updatedAt", "updatedAt",
            "totalAmount", "totalAmount",
            "status", "orderStatus");

    private final OrderRepository orderRepository;

    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long orderId) {
        return orderRepository.findWithItemsById(orderId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + orderId));
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderByCheckoutId(String checkoutId) {
        return orderRepository.findWithItemsByCheckoutId(checkoutId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new OrderNotFoundException("Order not found for checkoutId: " + checkoutId));
    }

    @Transactional(readOnly = true)
    public Page<OrderSummaryResponse> searchOrders(OrderSearchCriteria criteria, Pageable pageable) {
        if (criteria.createdFrom() != null && criteria.createdTo() != null
                && criteria.createdFrom().isAfter(criteria.createdTo())) {
            throw new InvalidOrderQueryException("createdFrom must not be after createdTo");
        }

        Pageable safePageable = PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), toSafeSort(pageable.getSort()));

        return orderRepository.findAll(OrderSpecifications.matching(criteria), safePageable)
                .map(OrderSummaryResponse::from);
    }

    /**
     * Maps public sort names to entity properties and adds {@code id DESC} as a tie-breaker,
     * so pages are stable when several orders share the same sort value.
     */
    private Sort toSafeSort(Sort requested) {
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : requested) {
            String property = SORT_PROPERTIES.get(order.getProperty());
            if (property == null) {
                throw new InvalidOrderQueryException(
                        "Unsupported sort property: " + order.getProperty()
                                + ". Allowed: createdAt, updatedAt, totalAmount, status");
            }
            orders.add(new Sort.Order(order.getDirection(), property));
        }
        orders.add(Sort.Order.desc("id"));
        return Sort.by(orders);
    }
}
