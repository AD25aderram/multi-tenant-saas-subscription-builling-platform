package com.example.JEE.dto;

public record TenantPaymentAccountStatus(
        String stripeAccountId,
        String onboardingStatus,
        boolean chargesEnabled,
        boolean payoutsEnabled,
        boolean detailsSubmitted,
        String requirementsStatus) {}
