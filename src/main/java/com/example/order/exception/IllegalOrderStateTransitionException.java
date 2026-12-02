package com.example.order.exception;

public class IllegalOrderStateTransitionException extends RuntimeException {

    public IllegalOrderStateTransitionException(String message) {
        super(message);
    }
}
