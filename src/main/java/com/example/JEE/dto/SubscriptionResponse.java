package com.example.JEE.dto;

import java.time.Instant;
import java.util.UUID;

public record SubscriptionResponse(
        UUID id,
        UUID customerId,
        String customerName,
        String customerEmail,
        UUID planId,
        String planName,
        String status,
        String billingInterval,
        int intervalCount,
        PlanPriceResponse currentPrice,
        PlanPriceResponse scheduledPrice,
        Instant startDate,
        Instant currentPeriodStart,
        Instant currentPeriodEnd,
        Instant nextBillingDate,
        boolean cancelAtPeriodEnd) {}
