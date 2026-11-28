package com.example.JEE.integration.stripe;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class StripeWebhookSignatureException extends RuntimeException {
    public StripeWebhookSignatureException() {
        super("Invalid Stripe webhook signature");
    }
}
