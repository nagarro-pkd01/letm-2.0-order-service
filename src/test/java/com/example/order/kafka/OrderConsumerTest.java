package com.example.order.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.order.dto.OrderRequest;
import com.example.order.exception.InvalidOrderEventException;
import com.example.order.service.OrderService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderConsumerTest {

    private static final String VALID_EVENT = """
            {"checkoutId":"chk-9","userId":"user-9","customerName":"Jane",
             "customerEmail":"jane@example.com",
             "shippingAddress":{"street":"1 Main St","city":"Springfield","state":"IL",
                                "postalCode":"62701","country":"US"},
             "items":[{"productId":"p-1","productName":"Keyboard","quantity":2,"price":50.00}],
             "totalAmount":100.00}
            """;

    @Mock
    private OrderService orderService;

    private OrderConsumer consumer;

    @BeforeEach
    void setUp() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        KafkaEventReader reader = new KafkaEventReader(new ObjectMapper(), validator);
        consumer = new OrderConsumer(reader, orderService);
    }

    @Test
    void validEvent_isMappedToCommandAndDelegated() {
        consumer.onOrderRequested(VALID_EVENT);

        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(orderService).processOrderRequest(captor.capture());
        OrderRequest command = captor.getValue();
        assertThat(command.checkoutId()).isEqualTo("chk-9");
        assertThat(command.items()).hasSize(1);
        assertThat(command.items().get(0).quantity()).isEqualTo(2);
    }

    @Test
    void malformedJson_isRejectedWithoutCallingService() {
        assertThatThrownBy(() -> consumer.onOrderRequested("{not-json"))
                .isInstanceOf(InvalidOrderEventException.class);

        verifyNoInteractions(orderService);
    }

    @Test
    void eventFailingValidation_isRejectedWithoutCallingService() {
        String missingCheckoutAndItems = """
                {"userId":"user-9","customerName":"Jane","customerEmail":"not-an-email",
                 "shippingAddress":{"street":"1 Main St","city":"Springfield","postalCode":"62701","country":"US"},
                 "items":[],"totalAmount":100.00}
                """;

        assertThatThrownBy(() -> consumer.onOrderRequested(missingCheckoutAndItems))
                .isInstanceOf(InvalidOrderEventException.class);

        verifyNoInteractions(orderService);
    }

    @Test
    void nullPayload_isRejected() {
        assertThatThrownBy(() -> consumer.onOrderRequested(null))
                .isInstanceOf(InvalidOrderEventException.class);

        verifyNoInteractions(orderService);
    }
}
