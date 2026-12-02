package com.example.order.exception;

public class InvalidOrderQueryException extends RuntimeException {

    public InvalidOrderQueryException(String message) {
        super(message);
    }
}
