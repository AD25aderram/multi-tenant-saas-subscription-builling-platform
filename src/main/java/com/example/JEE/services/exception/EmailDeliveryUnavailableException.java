package com.example.JEE.services.exception;

public class EmailDeliveryUnavailableException extends RuntimeException {
    public EmailDeliveryUnavailableException(String message) {
        super(message);
    }
}
