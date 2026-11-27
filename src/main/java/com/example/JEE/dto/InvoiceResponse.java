package com.example.JEE.dto;

import java.time.Instant;
import java.util.UUID;

public record InvoiceResponse(
        UUID id,
        String invoiceNumber,
        String customerName,
        Instant issuedAt,
        Instant dueDate,
        long totalMinor,
        String currency,
        String status,
        Instant periodStart,
        Instant periodEnd) {}
