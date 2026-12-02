package com.example.order.kafka;

import com.example.order.exception.InvalidOrderEventException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Deserializes and validates inbound Kafka JSON payloads. Failures are non-retryable. */
@Component
@RequiredArgsConstructor
public class KafkaEventReader {

    private final ObjectMapper objectMapper;
    private final Validator validator;

    public <T> T read(String payload, Class<T> eventType) {
        String eventName = eventType.getSimpleName();
        if (payload == null) {
            throw new InvalidOrderEventException("Empty " + eventName + " payload");
        }

        T event;
        try {
            event = objectMapper.readValue(payload, eventType);
        } catch (JsonProcessingException ex) {
            throw new InvalidOrderEventException("Malformed " + eventName + " payload", ex);
        }
        if (event == null) {
            throw new InvalidOrderEventException("Empty " + eventName + " payload");
        }

        Set<ConstraintViolation<T>> violations = validator.validate(event);
        if (!violations.isEmpty()) {
            String details = violations.stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining(", "));
            throw new InvalidOrderEventException(eventName + " failed validation: " + details);
        }
        return event;
    }
}
