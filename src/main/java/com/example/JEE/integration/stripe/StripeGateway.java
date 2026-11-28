package com.example.JEE.integration.stripe;

import java.time.Instant;

public interface StripeGateway {
    ConnectedAccount createConnectedAccount(
            String country, String email, String idempotencyKey);

    ConnectedAccount retrieveConnectedAccount(String accountId);

    OnboardingLink createOnboardingLink(
            String accountId, String refreshUrl, String returnUrl, String idempotencyKey);

    CheckoutSession createCheckoutSession(
            String connectedAccountId, CheckoutRequest request, String idempotencyKey);

    record ConnectedAccount(
            String id,
            boolean chargesEnabled,
            boolean payoutsEnabled,
            boolean detailsSubmitted,
            int outstandingRequirementsCount) {}

    record OnboardingLink(String url) {}

    record CheckoutRequest(
            String invoiceId,
            String invoiceNumber,
            String paymentId,
            String customerEmail,
            long amountMinor,
            String currency,
            String successUrl,
            String cancelUrl) {}

    record CheckoutSession(String id, String url, Instant expiresAt) {}
}
