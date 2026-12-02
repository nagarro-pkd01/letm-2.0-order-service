package com.example.order.kafka;

import com.example.order.dto.AddressDto;
import com.example.order.dto.OrderRequest;
import com.example.order.dto.OrderRequestedEvent;
import com.example.order.service.OrderService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Thin listener: deserializes, validates, maps to the internal command, and delegates to the service. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderConsumer {

    private final KafkaEventReader eventReader;
    private final OrderService orderService;

    @KafkaListener(topics = "${app.kafka.topics.order-requested}")
    public void onOrderRequested(String payload) {
        OrderRequestedEvent event = eventReader.read(payload, OrderRequestedEvent.class);
        log.info("Received OrderRequested checkoutId={} userId={}", event.checkoutId(), event.userId());
        orderService.processOrderRequest(toCommand(event));
    }

    private OrderRequest toCommand(OrderRequestedEvent event) {
        List<OrderRequest.Item> items = event.items().stream()
                .map(item -> new OrderRequest.Item(
                        item.productId(),
                        item.productName(),
                        item.quantity(),
                        item.price()))
                .toList();
        AddressDto address = event.shippingAddress();
        return new OrderRequest(
                event.checkoutId(),
                event.userId(),
                event.customerName(),
                event.customerEmail(),
                event.customerPhone(),
                address,
                items,
                event.totalAmount());
    }
}
