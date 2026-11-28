package com.example.JEE.dto;

import java.time.Instant;
import java.util.UUID;

public record PaymentAttemptResponse(
        UUID paymentId,
        UUID invoiceId,
        int attemptNumber,
        String status,
        String checkoutUrl,
        Instant expiresAt) {}
