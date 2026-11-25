package com.example.JEE.dto;

public record PlanRequest(
        String name,
        String description,
        String billingInterval,
        int intervalCount) {}
