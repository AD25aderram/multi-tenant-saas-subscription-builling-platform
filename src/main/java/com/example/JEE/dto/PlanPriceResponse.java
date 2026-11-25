package com.example.JEE.dto;

import java.time.Instant;
import java.util.UUID;

public record PlanPriceResponse(
        UUID id,
        long amountMinor,
        String currency,
        Instant effectiveFrom,
        Instant effectiveUntil) {}
