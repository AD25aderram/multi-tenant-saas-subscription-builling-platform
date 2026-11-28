package com.example.JEE.integration.stripe;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class StripeWebhookPayloadException extends RuntimeException {
    public StripeWebhookPayloadException(String message) {
        super(message);
    }
}
