package com.example.order.config;

import com.example.order.exception.IllegalOrderStateTransitionException;
import com.example.order.exception.InsufficientStockException;
import com.example.order.exception.InvalidOrderEventException;
import com.example.order.exception.OrderNotFoundException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    /**
     * Retries transient failures 3 times, then publishes the record to {@code <topic>.DLT}.
     * Invalid, unknown-order, and state-conflict events go straight to the DLT.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaOperations<Object, Object> kafkaOperations) {
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                new DeadLetterPublishingRecoverer(kafkaOperations),
                new FixedBackOff(2_000L, 3L));
        errorHandler.addNotRetryableExceptions(
                InvalidOrderEventException.class,
                OrderNotFoundException.class,
                IllegalOrderStateTransitionException.class,
                InsufficientStockException.class);
        return errorHandler;
    }
}
