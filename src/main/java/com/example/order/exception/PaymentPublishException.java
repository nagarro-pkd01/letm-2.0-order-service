package com.example.order.exception;

public class PaymentPublishException extends RuntimeException {

    public PaymentPublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
