package com.example.JEE.dto;

import java.util.UUID;

public record CreateSubscriptionRequest(UUID customerId, UUID planId, UUID planPriceId) {}
