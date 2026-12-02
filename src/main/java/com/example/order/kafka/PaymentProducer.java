package com.example.order.kafka;

import com.example.order.dto.PaymentRequestedEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.order.exception.PaymentPublishException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class PaymentProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String paymentRequestTopic;
    private final Duration sendTimeout;

    public PaymentProducer(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.kafka.topics.payment-request}") String paymentRequestTopic,
            @Value("${app.kafka.send-timeout}") Duration sendTimeout) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.paymentRequestTopic = paymentRequestTopic;
        this.sendTimeout = sendTimeout;
    }

    /**
     * Blocks until the broker acknowledges the record, so a failed publish is reported to the caller
     * (and the consumer retries or sends the record to the DLT) instead of being silently lost.
     */
    public void publishPaymentRequested(PaymentRequestedEvent event) {
        String payload = toJson(event);
        try {
            kafkaTemplate.send(paymentRequestTopic, String.valueOf(event.orderId()), payload)
                    .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
            log.info("Published PaymentRequested orderId={} amount={}", event.orderId(), event.amount());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new PaymentPublishException("Interrupted while publishing PaymentRequested orderId=" + event.orderId(), ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new PaymentPublishException("Failed to publish PaymentRequested orderId=" + event.orderId(), ex);
        }
    }

    private String toJson(PaymentRequestedEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new PaymentPublishException("Failed to serialize PaymentRequested orderId=" + event.orderId(), ex);
        }
    }
}
