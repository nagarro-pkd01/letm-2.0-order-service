package com.example.order.dto;

import com.example.order.enums.OrderStatus;
import java.time.LocalDate;

/**
 * Optional filters for searching orders. {@code createdFrom} and {@code createdTo} are UTC dates and both ends are inclusive.
 */
public record OrderSearchCriteria(
        String customerId,
        OrderStatus status,
        LocalDate createdFrom,
        LocalDate createdTo) {
}
