package com.example.JEE.services;

import com.example.JEE.services.exception.BusinessRuleViolationException;

public class StripeAccountNotReadyException extends BusinessRuleViolationException {
    public StripeAccountNotReadyException(String message) {
        super(message);
    }
}
