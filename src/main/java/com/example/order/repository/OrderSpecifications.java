package com.example.order.repository;

import com.example.order.dto.OrderSearchCriteria;
import com.example.order.entity.Order;
import com.example.order.enums.OrderStatus;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

public final class OrderSpecifications {

    private OrderSpecifications() {
    }

    /**
     * Builds a query from the criteria. Null criteria are ignored, so an empty criteria matches all orders.
     */
    public static Specification<Order> matching(OrderSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (criteria.customerId() != null) {
                predicates.add(cb.equal(root.get("customerId"), criteria.customerId()));
            }
            if (criteria.status() != null) {
                predicates.add(cb.equal(root.<OrderStatus>get("orderStatus"), criteria.status()));
            }
            if (criteria.createdFrom() != null) {
                Instant start = criteria.createdFrom().atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), start));
            }
            if (criteria.createdTo() != null) {
                Instant endExclusive = criteria.createdTo().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.lessThan(root.<Instant>get("createdAt"), endExclusive));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
