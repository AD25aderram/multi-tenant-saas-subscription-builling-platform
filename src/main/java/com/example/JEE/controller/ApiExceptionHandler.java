package com.example.JEE.controller;

import com.example.JEE.services.exception.BusinessConflictException;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import com.example.JEE.services.exception.EmailDeliveryUnavailableException;
import com.example.JEE.services.exception.InvalidCredentialsException;
import com.example.JEE.integration.stripe.StripeIntegrationException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(
            InvalidCredentialsException exception) {
        return response(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    @ExceptionHandler(BusinessRuleViolationException.class)
    public ResponseEntity<Map<String, String>> handleBusinessRuleViolation(
            BusinessRuleViolationException exception) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(BusinessConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict(
            BusinessConflictException exception) {
        return response(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(BusinessResourceNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(
            BusinessResourceNotFoundException exception) {
        return response(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(EmailDeliveryUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleEmailDeliveryUnavailable(
            EmailDeliveryUnavailableException exception) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }

    @ExceptionHandler(StripeIntegrationException.class)
    public ResponseEntity<Map<String, String>> handleStripeIntegrationFailure(
            StripeIntegrationException exception) {
        return response(HttpStatus.BAD_GATEWAY, exception.getMessage());
    }

    private ResponseEntity<Map<String, String>> response(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
