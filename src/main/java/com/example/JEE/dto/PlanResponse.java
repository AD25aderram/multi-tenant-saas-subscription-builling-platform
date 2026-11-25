package com.example.JEE.dto;

import java.util.List;
import java.util.UUID;

public record PlanResponse(
        UUID id,
        String name,
        String description,
        String billingInterval,
        int intervalCount,
        boolean active,
        List<PlanPriceResponse> prices,
        PlanPriceResponse currentPrice) {}
