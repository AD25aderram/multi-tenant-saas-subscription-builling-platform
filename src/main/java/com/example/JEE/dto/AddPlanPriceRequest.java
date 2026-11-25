package com.example.JEE.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AddPlanPriceRequest(
        BigDecimal amount,
        String currency,
        Instant effectiveFrom,
        Instant effectiveUntil) {}
