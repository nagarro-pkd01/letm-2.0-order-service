package com.example.order.kafka;

import com.example.order.dto.PaymentResultEvent;
import com.example.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Thin listener for payment outcomes; state changes happen in {@link OrderService}. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentConsumer {

    private final KafkaEventReader eventReader;
    private final OrderService orderService;

    @KafkaListener(topics = "${app.kafka.topics.payment-response}")
    public void onPaymentResult(String payload) {
        PaymentResultEvent event = eventReader.read(payload, PaymentResultEvent.class);
        log.info("Received PaymentResult orderId={} status={} reference={}",
                event.orderId(), event.status(), event.paymentReference());
        if (event.failureReason() != null) {
            log.warn("Payment failed for orderId={}: {}", event.orderId(), event.failureReason());
        }
        orderService.applyPaymentResult(event.orderId(), event.status());
    }
}
